package home.brimley.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

// Mirror of lib/types.ts in the backend. Keep the two in step.

@Serializable
data class TodayEvent(
    val start: String,
    val end: String? = null,
    val title: String,
    val who: String? = null,
    val allDay: Boolean = false,
)

@Serializable
data class TodayJob(val id: String, val kid: String, val title: String, val done: Boolean)

@Serializable
data class TodayBounty(
    val row: Int,
    val title: String,
    val amountCents: Int,
    val status: String,
    val kid: String? = null,
)

@Serializable
data class JobsBlock(
    val kid: String,
    val jobs: List<TodayJob>,
    val doneCount: Int,
    val allDone: Boolean,
    val starsThisWeek: Int,
    val bounty: TodayBounty? = null,
)

// Chores: the overview rides on /api/today; the whole week is GET /api/chores.
@Serializable
data class ChoreItem(
    val id: String,
    val title: String,
    val kind: String,                 // "daily" | "weekly" | "interval"
    val done: Boolean,
    val doneOn: String? = null,
    val due: String,
    val overdue: Boolean = false,
    val day: String? = null,          // "Sat"
    val area: String = "",
    val notes: String? = null,
    val freq: String = "",
)

@Serializable
data class ChoreDay(val date: String, val due: Int, val done: Int, val full: Boolean)

@Serializable
data class ChoreReference(val title: String, val freq: String = "", val area: String = "", val shared: Boolean = false)

@Serializable
data class ChorePerson(
    val name: String,
    val kind: String,                 // "kid" | "parent"
    val items: List<ChoreItem> = emptyList(),
    val reference: List<ChoreReference> = emptyList(),
    val status: String,               // "working" | "ready" | "approved" | "done"
    val place: Int? = null,
    val days: List<ChoreDay> = emptyList(),
    val daysComplete: Int = 0,
    val daysNeeded: Int = 0,
    val weeklyDone: Int = 0,
    val weeklyTotal: Int = 0,
    val done: Int = 0,
    val total: Int = 0,
    val bounties: List<TodayBounty> = emptyList(),
)

@Serializable
data class ChoresWeek(
    val weekStart: String,
    val weekEnd: String,
    val today: String,
    val kidDaysNeeded: Int = 5,
    val people: List<ChorePerson> = emptyList(),
)

@Serializable
data class ChoresOverviewPerson(
    val name: String,
    val kind: String,
    val done: Int = 0,
    val total: Int = 0,
    val status: String = "working",
    val place: Int? = null,
    val daysComplete: Int = 0,
    val daysNeeded: Int = 0,
    val overdue: Int = 0,
    val waitingBounties: Int = 0,
)

@Serializable
data class ChoresOverview(val weekStart: String, val people: List<ChoresOverviewPerson> = emptyList())

@Serializable
data class CatalogItem(
    val id: String,
    val shelf: String,
    val title: String,
    val service: String,
    val serviceLabel: String,
    val posterUrl: String? = null,
    val link: String? = null,
    val runtimeMinutes: Int? = null,
    val year: Int? = null,
    val hasEpisodes: Boolean = false,   // a show whose episodes can be picked (opens its page)
)

// A show's episodes, from GET /api/episodes?id=<catalog id>. Each has its own link.
@Serializable
data class ShowEpisode(val number: Int, val title: String, val link: String, val stillUrl: String? = null)

@Serializable
data class ShowSeason(val number: Int, val episodes: List<ShowEpisode>)

// The /api/episodes body. `note` says why there are no seasons (TV test screen).
@Serializable
data class ShowEpisodes(val seasons: List<ShowSeason> = emptyList(), val note: String? = null)

@Serializable
data class Card(
    val id: Int,
    val kind: String,
    val title: String,
    val body: String? = null,
    val data: kotlinx.serialization.json.JsonObject? = null,
    val showFrom: String? = null,
    val showUntil: String? = null,
    val priority: Int = 0,
    val source: String = "",
)

// target: "kitchen" | "tv" | "yoto" from the server; "podcast" (anything playing on the tablet) is added on the tablet (ui/MergePlaying.kt).
@Serializable
data class Playing(
    val target: String,
    val title: String,
    val subtitle: String? = null,
    val imageUrl: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long? = null,
    val durationMs: Long? = null,
    // Spotify only: the Connect device it's on, and whether that's this tablet.
    val device: String? = null,
    val here: Boolean = false,
)

// A Spotify Connect device the music can move to (GET /api/music/devices).
@Serializable
data class MusicDevice(
    val id: String,
    val name: String,
    val type: String = "",
    val isActive: Boolean = false,
    val here: Boolean = false,
)

@Serializable
data class Weather(
    val tempF: Int,
    val highF: Int? = null,
    val summary: String,
    val kidLine: String,
    val icon: String,
)

// Home movies from the personal site: a shelf per kid, then "More videos".
// videoUrl is a plain MP4 (behind a redirect), cast to the TV rather than opened.
@Serializable
data class HomeMovie(val id: String, val title: String, val videoUrl: String, val posterUrl: String? = null)

@Serializable
data class HomeMovieShelf(val name: String, val movies: List<HomeMovie> = emptyList())

@Serializable
data class Make(val title: String, val who: String? = null, val link: String? = null, val imageUrl: String? = null)

// An older note on the Fridge, from GET /api/notes. Drawings carry their PNG.
@Serializable
data class FridgeNote(val id: Int, val kind: String, val body: String? = null, val png: String? = null, val createdAt: String = "")

@Serializable
data class FridgeNotes(val notes: List<FridgeNote> = emptyList())

// Today's note as /api/today sends it, in the Fridge's shape. Null for other kinds.
fun Card.toFridgeNote(): FridgeNote? = when (kind) {
    "drawing" -> data?.get("png")?.jsonPrimitive?.contentOrNull?.let { FridgeNote(id, kind, png = it) }
    "note" -> body?.takeIf { it.isNotBlank() }?.let { FridgeNote(id, kind, body = it) }
    else -> null
}

@Serializable
data class Today(
    val generatedAt: String,
    val date: String,
    val tz: String,
    val weather: Weather? = null,
    val events: List<TodayEvent> = emptyList(),
    val tomorrowFirst: TodayEvent? = null,
    val jobs: List<JobsBlock> = emptyList(),    // legacy; the home card now reads `chores`
    val chores: ChoresOverview? = null,
    val cards: List<Card> = emptyList(),       // at most one note or drawing: the newest
    val playing: List<Playing> = emptyList(),
    val catalog: List<CatalogItem> = emptyList(),
    val homeMovies: List<HomeMovieShelf> = emptyList(),
    val makes: List<Make> = emptyList(),
    val warnings: List<String> = emptyList(),
)

// Music shelves from GET /api/music (Crate's crates with their picks).
@Serializable
data class MusicShelf(val id: String, val name: String, val items: List<MusicItem>)

@Serializable
data class MusicItem(
    val id: Int,
    val title: String,
    val creator: String,
    val imageUrl: String? = null,
    val uri: String,
    val mediaType: String = "album",
)

// Stories from GET /api/yoto (the family's Yoto cards) and /api/yoto/cards/{id}.
// Mirrors StoryCard / YotoPlayer / StoryTrack in lib/yoto.ts.
@Serializable
data class StoryCard(val id: String, val title: String, val author: String? = null, val imageUrl: String? = null)

@Serializable
data class YotoPlayer(val id: String, val name: String, val online: Boolean = false)

@Serializable
data class Stories(val cards: List<StoryCard> = emptyList(), val player: YotoPlayer? = null)

@Serializable
data class StoryTrack(val title: String, val chapter: String? = null, val url: String, val durationSec: Int? = null)
