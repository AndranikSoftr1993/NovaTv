package app.nova.tv.data

import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/** Minimal, read-only client for the Xtream Codes player API (live TV only). */
class XtreamApi(private val creds: Credentials) {

    val baseUrl: HttpUrl = parseServer(creds.server, creds.allowCleartext)

    /** Output format chosen after sign-in: HLS when the provider offers it. */
    var preferredExt: String = "ts"
        private set

    /** Server time zone, needed to build catch-up (timeshift) links. */
    var serverTimezone: String? = null
        private set

    private fun apiUrl(action: String? = null, extra: Map<String, String> = emptyMap()): HttpUrl {
        val b = baseUrl.newBuilder()
            .addPathSegment("player_api.php")
            .addQueryParameter("username", creds.username)
            .addQueryParameter("password", creds.password)
        if (action != null) b.addQueryParameter("action", action)
        extra.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build()
    }

    private fun <T> call(url: HttpUrl, read: (Response) -> T): T {
        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw XtreamException(
                        when (resp.code) {
                            401, 403 -> "The server refused this username or password."
                            404 -> "This doesn't look like an Xtream server. Check the address."
                            else -> "The server answered with an error (${resp.code})."
                        }
                    )
                }
                read(resp)
            }
        } catch (e: XtreamException) {
            throw e
        } catch (e: javax.net.ssl.SSLException) {
            throw XtreamException("Secure connection failed. The server's certificate isn't trusted.")
        } catch (e: IOException) {
            // Deliberately generic: never echo the URL, which contains the password.
            throw XtreamException("Can't reach the server. Check the address and your connection.")
        } catch (e: Exception) {
            throw XtreamException("The server sent something unexpected.")
        }
    }

    suspend fun authenticate(): AccountInfo = withContext(Dispatchers.IO) {
        call(apiUrl()) { resp ->
            val body = resp.body?.string().orEmpty()
            val root = runCatching { JSONObject(body) }.getOrNull()
                ?: throw XtreamException("This doesn't look like an Xtream server. Check the address.")
            val user = root.optJSONObject("user_info")
                ?: throw XtreamException("Sign-in failed. Check your username and password.")
            if (user.optString("auth") != "1" && user.optInt("auth", 0) != 1) {
                throw XtreamException("Sign-in failed. Check your username and password.")
            }
            val status = user.optString("status", "Active")
            if (!status.equals("Active", ignoreCase = true)) {
                throw XtreamException("Your subscription is $status.")
            }
            val formats = mutableListOf<String>()
            user.optJSONArray("allowed_output_formats")?.let { arr ->
                for (i in 0 until arr.length()) formats += arr.optString(i)
            }
            preferredExt = if ("m3u8" in formats) "m3u8" else "ts"
            serverTimezone = root.optJSONObject("server_info")?.optString("timezone")?.takeIf { it.isNotBlank() }
            AccountInfo(
                status = status,
                expiresAtMs = user.optString("exp_date").toLongOrNull()?.times(1000),
                maxConnections = user.optString("max_connections").toIntOrNull(),
                formats = formats,
                timezone = serverTimezone,
            )
        }
    }

    suspend fun liveCategories(): List<Category> = withContext(Dispatchers.IO) {
        call(apiUrl("get_live_categories")) { resp ->
            val out = mutableListOf<Category>()
            readArray(resp) { obj ->
                val id = obj["category_id"] ?: return@readArray
                out += Category(id, obj["category_name"]?.trim().orEmpty().ifEmpty { "Other" })
            }
            out
        }
    }

    suspend fun liveChannels(): List<Channel> = withContext(Dispatchers.IO) {
        call(apiUrl("get_live_streams")) { resp ->
            val out = ArrayList<Channel>(4096)
            readArray(resp) { obj ->
                val id = obj["stream_id"]?.toDoubleOrNull()?.toInt() ?: return@readArray
                out += Channel(
                    streamId = id,
                    number = obj["num"]?.toDoubleOrNull()?.toInt() ?: (out.size + 1),
                    name = obj["name"]?.trim().orEmpty().ifEmpty { "Channel $id" },
                    logo = obj["stream_icon"]?.takeIf { it.startsWith("http") },
                    categoryId = obj["category_id"],
                    epgChannelId = obj["epg_channel_id"],
                    tvArchive = obj["tv_archive"]?.toDoubleOrNull()?.toInt() == 1,
                    archiveDays = obj["tv_archive_duration"]?.toDoubleOrNull()?.toInt() ?: 0,
                )
            }
            out.sortBy { it.number }
            out
        }
    }

    /** Now and next for one channel. Empty when the provider has no guide. */
    suspend fun shortEpg(streamId: Int): List<Programme> = withContext(Dispatchers.IO) {
        runCatching {
            call(apiUrl("get_short_epg", mapOf("stream_id" to streamId.toString(), "limit" to "2"))) { resp ->
                val root = JSONObject(resp.body?.string().orEmpty())
                val arr = root.optJSONArray("epg_listings") ?: return@call emptyList<Programme>()
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val start = o.optString("start_timestamp").toLongOrNull() ?: return@mapNotNull null
                    val end = o.optString("stop_timestamp").toLongOrNull() ?: return@mapNotNull null
                    Programme(
                        title = b64(o.optString("title")).ifBlank { "Untitled" },
                        description = b64(o.optString("description")),
                        startMs = start * 1000,
                        endMs = end * 1000,
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /** Full listings for one channel (several days when the provider has them). */
    suspend fun fullEpg(streamId: Int): List<Programme> = withContext(Dispatchers.IO) {
        runCatching {
            call(apiUrl("get_simple_data_table", mapOf("stream_id" to streamId.toString()))) { resp ->
                val root = JSONObject(resp.body?.string().orEmpty())
                val arr = root.optJSONArray("epg_listings") ?: return@call emptyList<Programme>()
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val start = o.optString("start_timestamp").toLongOrNull() ?: return@mapNotNull null
                    val end = o.optString("stop_timestamp").toLongOrNull() ?: return@mapNotNull null
                    Programme(
                        title = b64(o.optString("title")).ifBlank { "Untitled" },
                        description = b64(o.optString("description")),
                        startMs = start * 1000,
                        endMs = end * 1000,
                        hasArchive = o.optString("has_archive") == "1" || o.optInt("has_archive", 0) == 1,
                    )
                }.sortedBy { it.startMs }.distinctBy { it.startMs }
            }
        }.getOrDefault(emptyList())
    }

    // ---------- Movies ----------

    suspend fun vodCategories(): List<Category> = categoriesFor("get_vod_categories")
    suspend fun seriesCategories(): List<Category> = categoriesFor("get_series_categories")

    private suspend fun categoriesFor(action: String): List<Category> = withContext(Dispatchers.IO) {
        call(apiUrl(action)) { resp ->
            val out = mutableListOf<Category>()
            readArray(resp) { obj ->
                val id = obj["category_id"] ?: return@readArray
                out += Category(id, obj["category_name"]?.trim().orEmpty().ifEmpty { "Other" })
            }
            out.distinctBy { it.id }
        }
    }

    suspend fun vodStreams(): List<VodItem> = withContext(Dispatchers.IO) {
        call(apiUrl("get_vod_streams")) { resp ->
            val out = ArrayList<VodItem>(4096)
            readArray(resp) { obj ->
                val id = obj["stream_id"]?.toDoubleOrNull()?.toInt() ?: return@readArray
                out += VodItem(
                    id = id,
                    name = obj["name"]?.trim().orEmpty().ifEmpty { "Movie $id" },
                    poster = obj["stream_icon"]?.takeIf { it.startsWith("http") },
                    rating = obj["rating"]?.takeIf { it.isNotBlank() && it != "0" },
                    categoryId = obj["category_id"],
                    ext = obj["container_extension"]?.takeIf { it.isNotBlank() } ?: "mp4",
                    added = obj["added"]?.toLongOrNull() ?: 0L,
                )
            }
            out.distinctBy { it.id }
        }
    }

    suspend fun vodInfo(id: Int): VodInfo? = withContext(Dispatchers.IO) {
        runCatching {
            call(apiUrl("get_vod_info", mapOf("vod_id" to id.toString()))) { resp ->
                val info = JSONObject(resp.body?.string().orEmpty()).optJSONObject("info")
                    ?: return@call null
                VodInfo(
                    plot = info.optString("plot").ifBlank { info.optString("description") },
                    durationSecs = info.optString("duration_secs").toIntOrNull() ?: 0,
                    year = info.optString("releasedate").take(4).takeIf { it.length == 4 },
                    genre = info.optString("genre").takeIf { it.isNotBlank() },
                    backdrop = firstUrl(info.opt("backdrop_path")),
                )
            }
        }.getOrNull()
    }

    // ---------- Series ----------

    suspend fun seriesList(): List<SeriesItem> = withContext(Dispatchers.IO) {
        call(apiUrl("get_series")) { resp ->
            val out = ArrayList<SeriesItem>(2048)
            readArray(resp) { obj ->
                val id = obj["series_id"]?.toDoubleOrNull()?.toInt() ?: return@readArray
                out += SeriesItem(
                    id = id,
                    name = obj["name"]?.trim().orEmpty().ifEmpty { "Series $id" },
                    cover = obj["cover"]?.takeIf { it.startsWith("http") },
                    plot = obj["plot"].orEmpty(),
                    rating = obj["rating"]?.takeIf { it.isNotBlank() && it != "0" },
                    categoryId = obj["category_id"],
                    year = (obj["releaseDate"] ?: obj["release_date"])?.take(4)?.takeIf { it.length == 4 },
                )
            }
            out.distinctBy { it.id }
        }
    }

    suspend fun seriesInfo(id: Int): SeriesInfo? = withContext(Dispatchers.IO) {
        runCatching {
            call(apiUrl("get_series_info", mapOf("series_id" to id.toString()))) { resp ->
                val root = JSONObject(resp.body?.string().orEmpty())
                val info = root.optJSONObject("info")
                val seasons = sortedMapOf<Int, MutableList<Episode>>()
                fun addEpisode(o: JSONObject, fallbackSeason: Int) {
                    val epId = o.optString("id").toIntOrNull() ?: return
                    val season = o.optString("season").toIntOrNull() ?: fallbackSeason
                    val epInfo = o.optJSONObject("info")
                    seasons.getOrPut(season) { mutableListOf() } += Episode(
                        id = epId,
                        season = season,
                        number = o.optString("episode_num").toIntOrNull() ?: 0,
                        title = o.optString("title").ifBlank { "Episode" },
                        ext = o.optString("container_extension").ifBlank { "mp4" },
                        plot = epInfo?.optString("plot").orEmpty(),
                        image = epInfo?.optString("movie_image")?.takeIf { it.startsWith("http") },
                        durationSecs = epInfo?.optString("duration_secs")?.toIntOrNull() ?: 0,
                    )
                }
                when (val eps = root.opt("episodes")) {
                    is JSONObject -> eps.keys().forEach { key ->
                        val arr = eps.optJSONArray(key) ?: return@forEach
                        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { addEpisode(it, key.toIntOrNull() ?: 1) }
                    }
                    is org.json.JSONArray -> for (i in 0 until eps.length()) {
                        val inner = eps.optJSONArray(i)
                        if (inner != null) {
                            for (j in 0 until inner.length()) inner.optJSONObject(j)?.let { addEpisode(it, i + 1) }
                        } else {
                            eps.optJSONObject(i)?.let { addEpisode(it, 1) }
                        }
                    }
                }
                SeriesInfo(
                    plot = info?.optString("plot").orEmpty(),
                    backdrop = firstUrl(info?.opt("backdrop_path")),
                    seasons = seasons.mapValues { (_, v) -> v.sortedBy { it.number } },
                )
            }
        }.getOrNull()
    }

    private fun firstUrl(v: Any?): String? = when (v) {
        is org.json.JSONArray -> (0 until v.length()).map { v.optString(it) }.firstOrNull { it.startsWith("http") }
        is String -> v.takeIf { it.startsWith("http") }
        else -> null
    }

    // ---------- Playback links ----------

    fun movieUrl(item: VodItem): String = mediaUrl("movie", "${item.id}.${item.ext}")
    fun episodeUrl(ep: Episode): String = mediaUrl("series", "${ep.id}.${ep.ext}")

    /**
     * Catch-up / rewind link: plays [durationMin] minutes of a channel's
     * recording starting at [startMs]. Times are in the server's time zone.
     */
    fun timeshiftUrl(streamId: Int, startMs: Long, durationMin: Int): String {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd:HH-mm", java.util.Locale.US)
        serverTimezone?.let { tz -> runCatching { fmt.timeZone = java.util.TimeZone.getTimeZone(tz) } }
        return baseUrl.newBuilder()
            .addPathSegment("timeshift")
            .addPathSegment(creds.username)
            .addPathSegment(creds.password)
            .addPathSegment(durationMin.coerceAtLeast(1).toString())
            .addPathSegment(fmt.format(java.util.Date(startMs)))
            .addPathSegment("$streamId.ts")
            .build()
            .toString()
    }

    private fun mediaUrl(kind: String, file: String): String =
        baseUrl.newBuilder()
            .addPathSegment(kind)
            .addPathSegment(creds.username)
            .addPathSegment(creds.password)
            .addPathSegment(file)
            .build()
            .toString()

    fun streamUrl(streamId: Int): String =
        baseUrl.newBuilder()
            .addPathSegment("live")
            .addPathSegment(creds.username)
            .addPathSegment(creds.password)
            .addPathSegment("$streamId.$preferredExt")
            .build()
            .toString()

    // ---------- JSON helpers ----------

    /** Streams a JSON array of flat objects without loading it all in memory. */
    private fun readArray(resp: Response, onObject: (Map<String, String?>) -> Unit) {
        val body = resp.body ?: return
        JsonReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { r ->
            if (r.peek() != JsonToken.BEGIN_ARRAY) {
                // Some servers return {} or an error object when the list is empty.
                r.skipValue(); return
            }
            r.beginArray()
            while (r.hasNext()) {
                if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
                val map = HashMap<String, String?>(16)
                r.beginObject()
                while (r.hasNext()) {
                    val name = r.nextName()
                    map[name] = when (r.peek()) {
                        JsonToken.STRING, JsonToken.NUMBER -> r.nextString()
                        JsonToken.BOOLEAN -> r.nextBoolean().toString()
                        JsonToken.NULL -> { r.nextNull(); null }
                        else -> { r.skipValue(); null }
                    }
                }
                r.endObject()
                onObject(map)
            }
            r.endArray()
        }
    }

    private fun b64(s: String): String =
        runCatching { String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8) }.getOrDefault(s).trim()

    companion object {
        val client: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(false) // never silently drop from https to http
                .retryOnConnectionFailure(true)
                .build()
        }

        /**
         * Turns what the user typed into a base URL.
         * No scheme → https is assumed. http is accepted only when the user
         * explicitly allowed an unencrypted connection.
         */
        fun parseServer(input: String, allowCleartext: Boolean): HttpUrl {
            var s = input.trim().trimEnd('/')
            if (s.isEmpty()) throw XtreamException("Enter your server address.")
            if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "https://$s"
            val url = s.toHttpUrlOrNull()
                ?: throw XtreamException("That server address isn't valid.")
            if (!url.isHttps && !allowCleartext) {
                throw XtreamException(
                    "This server uses http://, which isn't encrypted. " +
                        "Turn on \"Allow unencrypted connection\" only if your provider has no https address."
                )
            }
            // Drop anything after the host/port path a user might paste (e.g. a full player_api.php link).
            val segments = url.pathSegments.filter { it.isNotEmpty() && !it.endsWith(".php") && !it.endsWith(".m3u") }
            val b = url.newBuilder().query(null).fragment(null).encodedPath("/")
            segments.forEach { b.addPathSegment(it) }
            return b.build()
        }
    }
}
