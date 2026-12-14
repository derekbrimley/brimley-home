package home.brimley.data

import home.brimley.model.FridgeNote
import home.brimley.model.MusicDevice
import home.brimley.model.MusicShelf
import home.brimley.model.Playing
import home.brimley.model.ShowEpisodes
import home.brimley.model.Stories
import home.brimley.model.StoryTrack
import home.brimley.model.Today
import home.brimley.model.ChoresWeek
import home.brimley.model.TodayJob
import home.brimley.model.toFridgeNote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

data class HomeState(
    val today: Today? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val celebrateKid: String? = null,   // set for ~3s when a kid's last job is ticked
    val crate: MusicShelf? = null,      // the one crate the Music card shows
    val crateError: String? = null,
)

// One source of truth for the screen. Polls /api/today every minute (and
// /api/playing every 15 s while the server reports something playing), keeps the
// last good payload on disk so a reboot never shows a blank dashboard, and
// applies job ticks optimistically so the checkbox never lags the finger.
class TodayRepository(
    private val api: HomeApi,
    cacheDir: File,
    private val waker: SpotifyWaker? = null,
    private val crateChoice: CrateChoiceStore? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val cacheFile = File(cacheDir, "today.json")
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private var poller: Job? = null
    private var playingPoller: Job? = null

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state

    init {
        readCache()?.let { _state.update { s -> s.copy(today = it, loading = false) } }
        if (!api.isConfigured) {
            _state.update { it.copy(today = it.today ?: SampleToday.today(), crate = SampleToday.shelves().first(), loading = false, error = "Not connected: set home.apiBase and home.apiToken") }
        }
    }

    fun start(intervalMs: Long = 60_000, playingIntervalMs: Long = 15_000) {
        if (poller?.isActive == true || !api.isConfigured) return
        poller = scope.launch {
            while (isActive) {
                refresh()
                refreshCrateIfStale()
                // Keep the tablet's Spotify on Spotify's device list while the
                // dashboard is up. A no-op while the app is still connected.
                waker?.wake()
                delay(intervalMs)
            }
        }
        // A pause at the Yoto's button or in the Spotify app shows within ~15 s
        // instead of a minute. Idle when nothing plays, so it costs nothing then.
        playingPoller = scope.launch {
            while (isActive) {
                delay(playingIntervalMs)
                if (_state.value.today?.playing?.isNotEmpty() == true) refreshPlaying()
            }
        }
    }

    fun stop() { poller?.cancel(); poller = null; playingPoller?.cancel(); playingPoller = null }

    private suspend fun refreshPlaying() {
        runCatching { api.playing() }.onSuccess { playing ->
            _state.update { s -> s.today?.let { s.copy(today = it.copy(playing = playing)) } ?: s }
        }
    }

    // The crate's order is Crate's weighted shuffle, so it is fetched once an
    // hour, not every minute: the albums shouldn't jump around under a finger.
    private var crateLoadedAt = 0L

    private suspend fun refreshCrateIfStale() {
        val now = System.currentTimeMillis()
        if (_state.value.crate != null && now - crateLoadedAt < 60 * 60_000L) return
        val chosen = crateChoice?.crateId
        runCatching { api.homeCrate(chosen) }
            .onSuccess { c ->
                if (crateChoice?.crateId != chosen) return@onSuccess   // picked another meanwhile
                crateLoadedAt = now
                _state.update { it.copy(crate = c ?: MusicShelf("none", "Music", emptyList()), crateError = null) }
            }
            .onFailure { e -> _state.update { it.copy(crateError = e.message ?: "Couldn't reach Crate") } }
    }

    // Someone picked a crate from the Music card's title. Its preview (from
    // /api/music) shows at once; the full crate replaces it a moment later.
    fun chooseCrate(shelf: MusicShelf) {
        crateChoice?.crateId = shelf.id
        crateLoadedAt = 0L
        _state.update { it.copy(crate = shelf, crateError = null) }
        if (api.isConfigured) scope.launch { refreshCrateIfStale() }
    }

    suspend fun refresh() {
        if (!api.isConfigured) return
        runCatching { api.today() }
            .onSuccess { t ->
                _state.update { it.copy(today = t, loading = false, error = null) }
                writeCache(t)
            }
            .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Couldn't reach home") } }
    }

    // The Watch page's Refresh: re-read the family sheet now. The answer carries the
    // updated payload, so the shelf changes as soon as it comes back.
    suspend fun refreshWatch(): Result<WatchRefresh> {
        if (!api.isConfigured) return Result.failure(ApiException("Not connected"))
        return runCatching { api.refreshWatch() }.onSuccess { r ->
            _state.update { it.copy(today = r.today, loading = false, error = null) }
            writeCache(r.today)
        }
    }

    fun toggleJob(job: TodayJob) {
        val today = _state.value.today ?: return
        val nowDone = !job.done
        val updated = today.copy(jobs = today.jobs.map { block ->
            if (block.kid != job.kid) block else {
                val jobs = block.jobs.map { if (it.id == job.id) it.copy(done = nowDone) else it }
                val done = jobs.count { it.done }
                val allDone = jobs.isNotEmpty() && done == jobs.size
                val starDelta = when { allDone && !block.allDone -> 1; !allDone && block.allDone -> -1; else -> 0 }
                block.copy(jobs = jobs, doneCount = done, allDone = allDone, starsThisWeek = (block.starsThisWeek + starDelta).coerceAtLeast(0))
            }
        })
        val justFinished = updated.jobs.firstOrNull { it.kid == job.kid }?.allDone == true && nowDone
        _state.update { it.copy(today = updated, celebrateKid = if (justFinished) job.kid else it.celebrateKid) }
        scope.launch {
            runCatching { api.setJobDone(job.id, nowDone, today.date) }
                .onFailure { refresh() }   // server disagreed or was unreachable: fall back to truth
            if (justFinished) {
                delay(3_500)
                _state.update { it.copy(celebrateKid = null) }
            }
        }
    }

    // Chores: the whole week, for the chores screen. Each call returns the updated week.
    suspend fun chores(): Result<ChoresWeek> = runCatching { api.chores() }
    suspend fun setChoreDone(id: String, done: Boolean): Result<ChoresWeek> = runCatching { api.setChoreDone(id, done) }
    suspend fun approveKidWeek(kid: String, code: String): Result<ChoresWeek> = runCatching { api.approveKidWeek(kid, code) }
    suspend fun claimChoreBounty(row: Int): Result<ChoresWeek> = runCatching { api.claimChoreBounty(row) }
    suspend fun approveBounty(row: Int, code: String): Result<ChoresWeek> = runCatching { api.approveBounty(row, code) }
    fun refreshSoon() { scope.launch { refresh() } }

    fun claimBounty(row: Int) {
        val today = _state.value.today ?: return
        _state.update { s ->
            s.copy(today = today.copy(jobs = today.jobs.map { b ->
                if (b.bounty?.row == row) b.copy(bounty = b.bounty.copy(status = "waiting")) else b
            }))
        }
        scope.launch { runCatching { api.claimBounty(row) }.onFailure { refresh() } }
    }

    // A show's episodes, fetched when its page opens. No seasons means "open the show's page".
    suspend fun episodes(catalogId: String): Result<ShowEpisodes> =
        if (!api.isConfigured) Result.success(ShowEpisodes(note = "Not connected")) else runCatching { api.episodes(catalogId) }

    suspend fun musicShelves(): Result<List<MusicShelf>> =
        if (!api.isConfigured) Result.success(SampleToday.shelves()) else runCatching { api.musicShelves() }

    // Start an album on Spotify on the tablet. Wakes the Spotify app first (it
    // drops off the device list when idle) and retries while it reappears.
    suspend fun playMusic(uri: String): Result<Unit> = runCatching {
        waker?.wake()
        retryWhileSpeakerOff { api.playMusic(uri) }
        refresh()
    }

    // Every place Spotify can play right now, for the "playing on" picker.
    // Wakes the tablet's Spotify first, and looks again for a few seconds if
    // it hasn't shown up yet, so "here" is almost always on the list.
    suspend fun musicDevices(): Result<List<MusicDevice>> = runCatching {
        if (!api.isConfigured) return@runCatching emptyList()
        waker?.wake()
        var devices = api.musicDevices()
        repeat(3) {
            if (waker == null || devices.any { it.here }) return@runCatching devices
            delay(1_500)
            devices = api.musicDevices()
        }
        devices
    }

    // Move what's playing to another device, same song, same spot. The label
    // switches at once; the next refresh confirms it.
    suspend fun moveMusic(device: MusicDevice): Result<Unit> = runCatching {
        if (device.here) waker?.wake()
        retryWhileSpeakerOff { api.moveMusic(device.id) }
        _state.update { s ->
            val today = s.today ?: return@update s
            s.copy(today = today.copy(playing = today.playing.map { p ->
                if (p.target == "kitchen") p.copy(device = device.name, here = device.here, isPlaying = true) else p
            }))
        }
        scope.launch { delay(1_800); refresh() }
    }

    fun controlMusic(action: String) {
        val today = _state.value.today ?: return
        // Optimistic pause/resume so the button flips under the finger.
        val flipped = today.playing.map { p ->
            if (p.target != "kitchen") p else when (action) {
                "pause" -> p.copy(isPlaying = false)
                "resume" -> p.copy(isPlaying = true)
                else -> p
            }
        }
        _state.update { it.copy(today = today.copy(playing = flipped)) }
        scope.launch {
            runCatching { api.controlMusic(action) }
            delay(1_500)
            refresh()
        }
    }

    suspend fun stories(): Result<Stories> =
        if (!api.isConfigured) Result.success(SampleToday.stories()) else runCatching { api.stories() }

    suspend fun storyTracks(cardId: String): Result<List<StoryTrack>> = runCatching { api.storyTracks(cardId) }

    // The backend records the command, so the refresh shows the Yoto at once.
    suspend fun playOnYoto(cardId: String): Result<Unit> = runCatching { api.playOnYoto(cardId); refresh() }

    fun controlYoto(action: String) {
        val today = _state.value.today ?: return
        // Optimistic, like the kitchen: the button flips (or the entry goes) under the finger.
        val updated = when (action) {
            "stop" -> today.playing.filter { it.target != "yoto" }
            else -> today.playing.map { if (it.target == "yoto") it.copy(isPlaying = action == "resume") else it }
        }
        _state.update { it.copy(today = today.copy(playing = updated)) }
        scope.launch {
            runCatching { api.controlYoto(action) }
            refresh()
        }
    }

    suspend fun postNote(base64Png: String): Boolean =
        runCatching { api.postNotePng(base64Png); refresh(); true }.getOrDefault(false)

    // The Fridge's notes. Fetched when it opens, never polled or cached: drawings are PNGs.
    suspend fun fridgeNotes(): Result<List<FridgeNote>> =
        if (!api.isConfigured) Result.success(_state.value.today?.cards.orEmpty().mapNotNull { it.toFridgeNote() })
        else runCatching { api.notes() }

    private fun readCache(): Today? = runCatching {
        if (!cacheFile.exists()) null else json.decodeFromString(Today.serializer(), cacheFile.readText())
    }.getOrNull()

    private suspend fun writeCache(t: Today) = withContext(Dispatchers.IO) {
        runCatching { cacheFile.writeText(json.encodeToString(Today.serializer(), t)) }
    }
}
