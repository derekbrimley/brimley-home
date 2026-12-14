package home.brimley.data

import home.brimley.model.ChoresWeek
import home.brimley.model.FridgeNote
import home.brimley.model.FridgeNotes
import home.brimley.model.MusicDevice
import home.brimley.model.MusicShelf
import home.brimley.model.Playing
import home.brimley.model.ShowEpisodes
import home.brimley.model.Stories
import home.brimley.model.StoryTrack
import home.brimley.model.Today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(message: String) : IOException(message)

class HomeApi(private val baseUrl: String, private val token: String) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    val isConfigured: Boolean get() = baseUrl.isNotBlank() && token.isNotBlank()

    private fun request(path: String): Request.Builder =
        Request.Builder().url(baseUrl.trimEnd('/') + path).header("Authorization", "Bearer $token")

    suspend fun today(): Today = withContext(Dispatchers.IO) {
        client.newCall(request("/api/today").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException("today ${res.code}")
            json.decodeFromString(Today.serializer(), body)
        }
    }

    // The Watch page's Refresh. The server re-checks the sheet's titles for up to
    // ~45 s, so this call waits longer than the others.
    private val slowClient = client.newBuilder().readTimeout(90, TimeUnit.SECONDS).build()

    suspend fun refreshWatch(): WatchRefresh = withContext(Dispatchers.IO) {
        val req = request("/api/today").post("{}".toRequestBody(jsonType)).build()
        slowClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(body) ?: "refresh ${res.code}")
            json.decodeFromString(WatchRefresh.serializer(), body)
        }
    }

    suspend fun playing(): List<Playing> = withContext(Dispatchers.IO) {
        client.newCall(request("/api/playing").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException("playing ${res.code}")
            json.decodeFromString(PlayingResponse.serializer(), body).playing
        }
    }

    suspend fun musicShelves(): List<MusicShelf> = withContext(Dispatchers.IO) {
        client.newCall(request("/api/music").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(body) ?: "music ${res.code}")
            json.decodeFromString(ShelvesResponse.serializer(), body).shelves
        }
    }

    suspend fun homeCrate(chosen: String? = null): MusicShelf? = withContext(Dispatchers.IO) {
        val query = chosen?.let { "?crate=" + java.net.URLEncoder.encode(it, "UTF-8") }.orEmpty()
        client.newCall(request("/api/music/crate$query").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(body) ?: "music ${res.code}")
            json.decodeFromString(CrateResponse.serializer(), body).crate
        }
    }

    suspend fun episodes(catalogId: String): ShowEpisodes = withContext(Dispatchers.IO) {
        val id = java.net.URLEncoder.encode(catalogId, "UTF-8")
        client.newCall(request("/api/episodes?id=$id").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(body) ?: "episodes ${res.code}")
            json.decodeFromString(ShowEpisodes.serializer(), body)
        }
    }

    suspend fun playMusic(uri: String) = withContext(Dispatchers.IO) {
        post("/api/music/play", buildJsonObject { put("uri", uri); put("source", "kitchen") }.toString())
    }

    suspend fun controlMusic(action: String) = withContext(Dispatchers.IO) {
        post("/api/music/control", buildJsonObject { put("action", action) }.toString())
    }

    suspend fun musicDevices(): List<MusicDevice> = withContext(Dispatchers.IO) {
        client.newCall(request("/api/music/devices").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(body) ?: "devices ${res.code}")
            json.decodeFromString(DevicesResponse.serializer(), body).devices
        }
    }

    suspend fun moveMusic(deviceId: String) = withContext(Dispatchers.IO) {
        post("/api/music/move", buildJsonObject { put("deviceId", deviceId) }.toString())
    }

    suspend fun stories(): Stories = withContext(Dispatchers.IO) {
        client.newCall(request("/api/yoto").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(body) ?: "yoto ${res.code}")
            json.decodeFromString(Stories.serializer(), body)
        }
    }

    suspend fun storyTracks(cardId: String): List<StoryTrack> = withContext(Dispatchers.IO) {
        client.newCall(request("/api/yoto/tracks?cardId=$cardId").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(body) ?: "yoto ${res.code}")
            json.decodeFromString(TracksResponse.serializer(), body).tracks
        }
    }

    suspend fun notes(limit: Int = 12): List<FridgeNote> = withContext(Dispatchers.IO) {
        client.newCall(request("/api/notes?limit=$limit").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(body) ?: "notes ${res.code}")
            json.decodeFromString(FridgeNotes.serializer(), body).notes
        }
    }

    suspend fun playOnYoto(cardId: String) = withContext(Dispatchers.IO) {
        post("/api/yoto/play", buildJsonObject { put("cardId", cardId) }.toString())
    }

    suspend fun controlYoto(action: String) = withContext(Dispatchers.IO) {
        post("/api/yoto/control", buildJsonObject { put("action", action) }.toString())
    }

    suspend fun setJobDone(jobId: String, done: Boolean, date: String) = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("jobId", jobId); put("done", done); put("date", date) }
        post("/api/jobs/done", body.toString())
    }

    suspend fun claimBounty(row: Int) = withContext(Dispatchers.IO) {
        post("/api/jobs/bounty/claim", buildJsonObject { put("row", row) }.toString())
    }

    suspend fun chores(): ChoresWeek = withContext(Dispatchers.IO) {
        client.newCall(request("/api/chores").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(body) ?: "chores ${res.code}")
            json.decodeFromString(ChoresWeek.serializer(), body)
        }
    }

    // Each chores POST answers with the whole week, already updated.
    private fun choresPost(path: String, body: String): ChoresWeek =
        client.newCall(request("/api/chores/$path").post(body.toRequestBody(jsonType)).build()).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(text) ?: "chores ${res.code}")
            json.decodeFromString(ChoresWeek.serializer(), text)
        }

    suspend fun setChoreDone(choreId: String, done: Boolean) = withContext(Dispatchers.IO) {
        choresPost("done", buildJsonObject { put("choreId", choreId); put("done", done) }.toString())
    }

    suspend fun approveKidWeek(kid: String, code: String) = withContext(Dispatchers.IO) {
        choresPost("approve", buildJsonObject { put("kid", kid); put("code", code) }.toString())
    }

    suspend fun claimChoreBounty(row: Int) = withContext(Dispatchers.IO) {
        choresPost("claim", buildJsonObject { put("row", row) }.toString())
    }

    suspend fun approveBounty(row: Int, code: String) = withContext(Dispatchers.IO) {
        choresPost("bounty-approve", buildJsonObject { put("row", row); put("code", code) }.toString())
    }

    // The newest tablet build CI has published, or null when there is none yet.
    suspend fun latestApp(): AppRelease? = withContext(Dispatchers.IO) {
        client.newCall(request("/api/app").get().build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException(errorMessage(body) ?: "app ${res.code}")
            json.decodeFromString(AppResponse.serializer(), body).latest
        }
    }

    suspend fun postNotePng(base64Png: String) = withContext(Dispatchers.IO) {
        post("/api/notes", buildJsonObject { put("png", base64Png) }.toString())
    }

    private fun post(path: String, body: String) {
        client.newCall(request(path).post(body.toRequestBody(jsonType)).build()).execute().use { res ->
            if (!res.isSuccessful) throw ApiException(errorMessage(res.body?.string().orEmpty()) ?: "$path ${res.code}")
        }
    }

    // The backend answers errors as { "error": "…" } in words a kid can read.
    private fun errorMessage(body: String): String? = runCatching {
        json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.content
    }.getOrNull()
}

@Serializable
private data class ShelvesResponse(val shelves: List<MusicShelf>)

@Serializable
private data class DevicesResponse(val devices: List<MusicDevice>)

@Serializable
private data class CrateResponse(val crate: MusicShelf? = null)

@Serializable
private data class TracksResponse(val tracks: List<StoryTrack>)

@Serializable
private data class PlayingResponse(val playing: List<Playing>)

// refreshed is false when a refresh ran in the last couple of minutes: nothing
// was re-checked, and today is the shelf as it stands.
@Serializable
data class WatchRefresh(val refreshed: Boolean, val retryInSeconds: Int = 0, val checked: Int = 0, val today: Today)

@Serializable
data class AppRelease(val versionCode: Int, val versionName: String, val url: String, val sha256: String? = null)

@Serializable
private data class AppResponse(val latest: AppRelease? = null)
