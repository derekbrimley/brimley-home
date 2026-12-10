package home.brimley

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import home.brimley.ui.BrimleyApp
import home.brimley.ui.theme.BrimleyTheme
import java.lang.ref.WeakReference

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Kiosk basics: always on, no system bars. Lock task mode is attempted
        // below; it only sticks once the app is set as device owner
        // (adb shell dpm set-device-owner home.brimley/.DeviceAdmin) or the
        // user confirms screen pinning the first time.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val app = application as BrimleyApplication
        setContent {
            BrimleyTheme {
                BrimleyApp(repository = app.repository, tv = app.tv, podcasts = app.podcasts, feeds = app.feeds, lastEpisodes = app.lastEpisodes, updater = app.updater)
            }
        }

        // Without device owner, Android asks before installing an update. Its screen
        // can't open while the dashboard is pinned, so unpin for it; onResume pins again.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.updater.userAction.collect { confirm ->
                    if (confirm == null) return@collect
                    runCatching { stopLockTask() }
                    runCatching { startActivity(confirm.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    app.updater.userActionShown()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val spotify = (application as BrimleyApplication).spotify
        spotify.activity = WeakReference(this)
        // Coming back to the dashboard wakes the tablet's Spotify, so it's on
        // the device list before anyone taps an album or the picker.
        lifecycleScope.launch { spotify.wake() }
        allowSpotifyInLockTask()
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        if (am.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE) {
            runCatching { startLockTask() }
        }
    }

    // As device owner, let Spotify run (and show its one-time consent) while
    // the dashboard is pinned. Without device owner this is skipped.
    private fun allowSpotifyInLockTask() {
        val dpm = getSystemService(DevicePolicyManager::class.java)
        if (dpm.isDeviceOwnerApp(packageName)) {
            dpm.setLockTaskPackages(ComponentName(this, DeviceAdmin::class.java), arrayOf(packageName, "com.spotify.music"))
        }
    }
}
