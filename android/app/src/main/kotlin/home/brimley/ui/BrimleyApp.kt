package home.brimley.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import home.brimley.BuildConfig
import home.brimley.data.AppUpdater
import home.brimley.data.TodayRepository
import home.brimley.model.MusicDevice
import home.brimley.model.MusicShelf
import home.brimley.ui.cards.CratePicker
import home.brimley.ui.cards.DevicePicker
import home.brimley.audio.PodcastFeeds
import home.brimley.audio.PodcastPlayer
import home.brimley.tv.LastEpisodeStore
import home.brimley.tv.TvController
import home.brimley.tv.TvState
import kotlinx.coroutines.launch
import home.brimley.ui.theme.Paper
import java.time.LocalTime

sealed interface Screen {
    data object Home : Screen
    data class Play(val tab: PlayTab) : Screen
    data class Show(val item: home.brimley.model.CatalogItem) : Screen
    data class Note(val back: Screen = Home) : Screen
    data object Fridge : Screen
    data class OpenMake(val make: home.brimley.model.Make) : Screen
    data object TvPair : Screen
    data object TvDebug : Screen
    data class Chores(val person: String?) : Screen
}

@Composable
fun BrimleyApp(repository: TodayRepository, tv: TvController, podcasts: PodcastPlayer, feeds: PodcastFeeds, lastEpisodes: LastEpisodeStore, updater: AppUpdater) {
    val state by repository.state.collectAsState()
    val update by updater.state.collectAsState()
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    val tvState by tv.state.collectAsState()
    val podcast by podcasts.state.collectAsState()
    val scope = rememberCoroutineScope()
    var musicStatus by remember { mutableStateOf<String?>(null) }
    // The crate picker: open, and the crates once they've loaded (fetched each time it opens).
    var pickingCrate by remember { mutableStateOf(false) }
    var crates by remember { mutableStateOf<List<MusicShelf>?>(null) }
    var cratesError by remember { mutableStateOf<String?>(null) }
    // The "playing on" picker: open, the devices once listed, and the one being moved to.
    var pickingDevice by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf<List<MusicDevice>?>(null) }
    var devicesError by remember { mutableStateOf<String?>(null) }
    var movingTo by remember { mutableStateOf<String?>(null) }
    val onControl: (String, String) -> Unit = { target, action ->
        when (target) {
            "kitchen" -> repository.controlMusic(action)
            "yoto" -> repository.controlYoto(action)
            "podcast" -> when (action) { "back" -> podcasts.seekBy(-30_000); "forward" -> podcasts.seekBy(30_000); else -> podcasts.toggle() }
            "tv" -> scope.launch {
                when (action) { "ok" -> tv.ok(); "playpause" -> tv.playPause(); "next" -> tv.next(); "previous" -> tv.previous() }
            }
        }
    }

    DisposableEffect(repository) {
        repository.start()
        onDispose { repository.stop() }
    }

    Box(Modifier.fillMaxSize().background(Paper)) {
        when (val s = screen) {
            Screen.Home -> {
                val today = state.today
                if (today == null) {
                    EmptyState(message = state.error ?: "Waking up…")
                } else if (isNight()) {
                    NightClock(today = today)
                } else {
                    HomeScreen(
                        today = today,
                        celebrateKid = state.celebrateKid,
                        error = state.error,
                        onToggleJob = repository::toggleJob,
                        onClaimBounty = repository::claimBounty,
                        crate = state.crate,
                        crateError = state.crateError,
                        musicStatus = musicStatus,
                        onPlayAlbum = { item ->
                            musicStatus = "Starting ${item.title}…"
                            scope.launch {
                                repository.playMusic(item.uri)
                                    .onSuccess { musicStatus = null }
                                    .onFailure { musicStatus = it.message ?: "Couldn't start it" }
                            }
                        },
                        onPickCrate = {
                            pickingCrate = true
                            crates = null
                            cratesError = null
                            scope.launch {
                                repository.musicShelves()
                                    .onSuccess { crates = it }
                                    .onFailure { cratesError = it.message ?: "Couldn't reach Crate" }
                            }
                        },
                        onPickDevice = {
                            pickingDevice = true
                            devices = null
                            devicesError = null
                            movingTo = null
                            scope.launch {
                                repository.musicDevices()
                                    .onSuccess { devices = it }
                                    .onFailure { devicesError = it.message ?: "Couldn't reach Spotify" }
                            }
                        },
                        onPickWatch = { screen = Screen.Play(PlayTab.Watch) },
                        onPickStory = { screen = Screen.Play(PlayTab.Stories) },
                        playing = mergePlaying(today.playing, tvState, podcast),
                        tvSetUp = tvState != TvState.NotPaired,
                        onControl = onControl,
                        onSetUpTv = { screen = Screen.TvPair },
                        onOpenChores = { screen = Screen.Chores(it) },
                        update = update,
                        onUpdate = updater::install,
                    )
                    if (pickingDevice) {
                        DevicePicker(
                            devices = devices,
                            error = devicesError,
                            moving = movingTo,
                            currentName = today.playing.firstOrNull { it.target == "kitchen" }?.device,
                            onChoose = { d ->
                                movingTo = d.id
                                devicesError = null
                                scope.launch {
                                    repository.moveMusic(d)
                                        .onSuccess { pickingDevice = false }
                                        .onFailure { devicesError = it.message ?: "Couldn't move it to ${d.name}" }
                                    movingTo = null
                                }
                            },
                            onClose = { pickingDevice = false },
                        )
                    }
                    if (pickingCrate) {
                        CratePicker(
                            crates = crates,
                            error = cratesError,
                            currentId = state.crate?.id,
                            onChoose = { repository.chooseCrate(it); pickingCrate = false },
                            onClose = { pickingCrate = false },
                        )
                    }
                }
            }
            is Screen.Play -> PlayScreen(
                today = state.today,
                repository = repository,
                tv = tv,
                podcasts = podcasts,
                feeds = feeds,
                onOpenShow = { screen = Screen.Show(it) },
                onSetUpTv = { screen = Screen.TvPair },
                onTvDebug = { screen = Screen.TvDebug },
                initialTab = s.tab,
                onHome = { screen = Screen.Home },
            )
            is Screen.Show -> ShowScreen(
                item = s.item,
                repository = repository,
                tv = tv,
                lastEpisodes = lastEpisodes,
                onBack = { screen = Screen.Play(PlayTab.Watch) },
                onStarted = { screen = Screen.Home },
                onSetUpTv = { screen = Screen.TvPair },
            )
            is Screen.Chores -> ChoresScreen(repository, s.person, onHome = { repository.refreshSoon(); screen = Screen.Home })
            Screen.TvPair -> PairScreen(tv = tv, onDone = { screen = Screen.Home })
            Screen.TvDebug -> TvDebugScreen(catalog = state.today?.catalog.orEmpty(), tv = tv, repository = repository, onHome = { screen = Screen.Home }, onPair = { screen = Screen.TvPair })
            is Screen.Note -> NoteScreen(
                onCancel = { screen = s.back },
                onSave = { png -> repository.postNote(png) },
                onSaved = { screen = s.back },
            )
            Screen.Fridge -> FridgeScreen(
                today = state.today,
                loadNotes = repository::fridgeNotes,
                onHome = { screen = Screen.Home },
                onDrawNote = { screen = Screen.Note(back = Screen.Fridge) },
                onOpenMake = { screen = Screen.OpenMake(it) },
            )
            is Screen.OpenMake -> MakeScreen(s.make, onBack = { screen = Screen.Fridge })
        }
    }
}

// Bedtime to morning: just a clock. Hours become a setting later; for now 8pm to 6am.
// Off unless the build sets home.nightClock=true: it hid the whole dashboard (and its
// Update button) every evening once CI, which never sets it, started building the APK.
private fun isNight(): Boolean {
    if (!BuildConfig.NIGHT_CLOCK) return false
    val h = LocalTime.now().hour
    return h >= 20 || h < 6
}
