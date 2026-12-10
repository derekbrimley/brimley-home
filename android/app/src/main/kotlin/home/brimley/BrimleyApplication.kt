package home.brimley

import android.app.Application
import home.brimley.audio.PodcastFeeds
import home.brimley.audio.PodcastPlayer
import home.brimley.data.AppUpdater
import home.brimley.data.HomeApi
import home.brimley.data.PrefsCrateChoice
import home.brimley.data.SpotifyWaker
import home.brimley.data.TodayRepository
import home.brimley.tv.AtvConnector
import home.brimley.tv.LastEpisodeStore
import home.brimley.tv.NsdDiscovery
import home.brimley.tv.PrefsLastEpisodes
import home.brimley.tv.PrefsTvStore
import home.brimley.tv.TvController
import home.brimley.tv.TvIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BrimleyApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var repository: TodayRepository
        private set
    lateinit var tv: TvController
        private set
    lateinit var podcasts: PodcastPlayer
        private set
    lateinit var lastEpisodes: LastEpisodeStore
        private set
    lateinit var updater: AppUpdater
        private set
    val feeds = PodcastFeeds()
    val spotify = SpotifyWaker(BuildConfig.SPOTIFY_CLIENT_ID)

    override fun onCreate() {
        super.onCreate()
        val api = HomeApi(BuildConfig.API_BASE, BuildConfig.API_TOKEN)
        updater = AppUpdater(this, api, BuildConfig.VERSION_CODE, scope).also { it.start() }
        repository = TodayRepository(api, cacheDir, waker = spotify, crateChoice = PrefsCrateChoice(this))
        podcasts = PodcastPlayer(this)
        lastEpisodes = PrefsLastEpisodes(this)
        tv = TvController(PrefsTvStore(this), AtvConnector(TvIdentity(), scope), NsdDiscovery(this), scope).also { it.start() }
    }
}
