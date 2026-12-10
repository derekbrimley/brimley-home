package home.brimley.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

// What the Update button in the top band shows.
sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val versionName: String) : UpdateState
    data class Downloading(val versionName: String, val percent: Int?) : UpdateState
    data class Installing(val versionName: String) : UpdateState
    data class Failed(val versionName: String, val message: String) : UpdateState
}

// Newer builds come from CI (GitHub Actions on main) by way of GET /api/app. The
// tablet checks shortly after starting and then hourly; a tap downloads the APK
// straight into a PackageInstaller session. As device owner the install is silent;
// otherwise Android shows its own "Update this app?" screen (see [userAction]).
class AppUpdater(
    context: Context,
    private val api: HomeApi,
    private val installedVersion: Int,
    private val scope: CoroutineScope,
) {
    private val app = context.applicationContext
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state

    // Android's install confirmation, for the activity to show (it has to leave
    // lock task mode to do so). Null once shown.
    private val _userAction = MutableStateFlow<Intent?>(null)
    val userAction: StateFlow<Intent?> = _userAction

    fun start() {
        if (!api.isConfigured) return
        scope.launch {
            delay(20_000)
            while (true) {
                check()
                delay(60 * 60_000L)
            }
        }
    }

    private suspend fun check() {
        when (_state.value) { is UpdateState.Downloading, is UpdateState.Installing -> return; else -> {} }
        val latest = runCatching { api.latestApp() }.getOrNull() ?: return
        _state.value = if (isNewer(latest.versionCode, installedVersion)) UpdateState.Available(latest.versionName) else UpdateState.None
    }

    fun install() {
        when (_state.value) { is UpdateState.Downloading, is UpdateState.Installing, UpdateState.None -> return; else -> {} }
        scope.launch {
            // Ask again: the download link is only good for a few minutes.
            val latest = runCatching { api.latestApp() }.getOrElse {
                _state.value = UpdateState.Failed(versionName(), "Couldn't reach home"); return@launch
            }
            if (latest == null || !isNewer(latest.versionCode, installedVersion)) { _state.value = UpdateState.None; return@launch }
            _state.value = UpdateState.Downloading(latest.versionName, 0)
            runCatching { downloadAndCommit(latest) }.onFailure {
                _state.value = UpdateState.Failed(latest.versionName, it.message ?: "Update failed")
            }
        }
    }

    private suspend fun downloadAndCommit(latest: AppRelease) = withContext(Dispatchers.IO) {
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
            http.newCall(Request.Builder().url(latest.url).build()).execute().use { res ->
                if (!res.isSuccessful) throw ApiException("Download failed (${res.code})")
                val body = res.body ?: throw ApiException("Download was empty")
                val total = body.contentLength()
                val digest = MessageDigest.getInstance("SHA-256")
                session.openWrite("brimley-home.apk", 0, if (total > 0) total else -1).use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var shown = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            done += n
                            val pct = if (total > 0) (done * 100 / total).toInt() else null
                            if (pct != shown) { shown = pct ?: -1; _state.value = UpdateState.Downloading(latest.versionName, pct) }
                        }
                    }
                    session.fsync(out)
                }
                val got = digest.digest().joinToString("") { "%02x".format(it) }
                if (latest.sha256 != null && !latest.sha256.equals(got, ignoreCase = true)) throw ApiException("Download was damaged")
            }
            _state.value = UpdateState.Installing(latest.versionName)
            val callback = PendingIntent.getBroadcast(
                app, sessionId, Intent(app, InstallReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(callback.intentSender)
            session.close()
        } catch (e: Throwable) {
            session.abandon()
            throw e
        }
    }

    // From InstallReceiver. On success Android restarts the app, so there's
    // usually nothing left to do.
    fun onStatus(intent: Intent) {
        val name = versionName()
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                _userAction.value = intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            PackageInstaller.STATUS_SUCCESS -> _state.value = UpdateState.None
            PackageInstaller.STATUS_FAILURE_ABORTED -> _state.value = UpdateState.Available(name)
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                _state.value = UpdateState.Failed(name, "Signed with a different key")
            else -> _state.value = UpdateState.Failed(
                name, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Android said no",
            )
        }
    }

    fun userActionShown() { _userAction.value = null }

    private fun versionName(): String = when (val s = _state.value) {
        is UpdateState.Available -> s.versionName
        is UpdateState.Downloading -> s.versionName
        is UpdateState.Installing -> s.versionName
        is UpdateState.Failed -> s.versionName
        UpdateState.None -> ""
    }

    companion object {
        fun isNewer(latest: Int, installed: Int): Boolean = latest > installed
    }
}
