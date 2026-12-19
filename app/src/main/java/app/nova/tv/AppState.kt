package app.nova.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.nova.tv.data.AccountInfo
import app.nova.tv.data.Category
import app.nova.tv.data.Channel
import app.nova.tv.data.Credentials
import app.nova.tv.data.Episode
import app.nova.tv.data.Profile
import app.nova.tv.data.Programme
import app.nova.tv.data.SecureStore
import app.nova.tv.data.SeriesItem
import app.nova.tv.data.VodItem
import app.nova.tv.data.XtreamApi
import app.nova.tv.data.XtreamException
import app.nova.tv.ui.Nova
import org.json.JSONArray
import org.json.JSONObject

enum class Screen { Login, Locked, Loading, Profiles, Home, Player, SetPin }
enum class Tab { All, Favorites }

/** Pages reachable from the left-side menu. */
enum class Section { Home, Search, Live, Favorites, Guide, Movies, Series, Lists, Settings }
enum class ChannelSort(val label: String) { Default("Default order"), Name("A–Z"), Number("Number") }
/** How the Live & Media layout shows channels. */
enum class StudioView { List, Guide, Channel }

/** A channel list the user made ("Sports", "Kids", …). */
data class UserList(val id: Int, val name: String, val ids: List<Int>)
enum class MediaTab { Movies, Series, MyList }

/** What the player is showing. */
sealed interface Playback {
    data class Live(val list: List<Channel>, val index: Int) : Playback
    data class Catchup(val channel: Channel, val programme: Programme) : Playback
    data class Movie(val item: VodItem, val startMs: Long = 0) : Playback
    data class Show(val series: SeriesItem, val episode: Episode, val all: List<Episode>, val startMs: Long = 0) : Playback
}

/** A movie or series page opened from the Movies & Series section. */
sealed interface Detail {
    data class MovieDetail(val item: VodItem) : Detail
    data class SeriesDetail(val item: SeriesItem) : Detail
}

/** Holds everything the screens share. Lives as long as the activity. */
class AppState(val store: SecureStore) {

    var screen by mutableStateOf(Screen.Login)
    var api: XtreamApi? = null
        private set
    var account by mutableStateOf<AccountInfo?>(null)
    var loadError by mutableStateOf<String?>(null)

    // ---------- Live TV (filtered for the current profile) ----------
    private var allCategories: List<Category> = emptyList()
    private var allChannels: List<Channel> = emptyList()
    var categories by mutableStateOf<List<Category>>(emptyList())
    var channels by mutableStateOf<List<Channel>>(emptyList())

    // ---------- Movies & series (loaded the first time the section opens) ----------
    private var allVodCats: List<Category> = emptyList()
    private var allVod: List<VodItem> = emptyList()
    private var allSeriesCats: List<Category> = emptyList()
    private var allSeries: List<SeriesItem> = emptyList()
    var vodCategories by mutableStateOf<List<Category>>(emptyList())
    var vod by mutableStateOf<List<VodItem>>(emptyList())
    var seriesCategories by mutableStateOf<List<Category>>(emptyList())
    var series by mutableStateOf<List<SeriesItem>>(emptyList())
    var mediaLoaded by mutableStateOf(false)
    var mediaLoading by mutableStateOf(false)
    var mediaError by mutableStateOf<String?>(null)

    // ---------- Profiles ----------
    val profiles = mutableStateListOf<Profile>()
    var profile by mutableStateOf<Profile?>(null)
    val favorites = mutableStateListOf<Int>()
    val recents = mutableStateListOf<Int>()
    /** "m<id>" for movies, "s<id>" for series. */
    val myList = mutableStateListOf<String>()
    /** "m<id>" / "e<id>" → [positionMs, durationMs, updatedAt]; "s<id>" → [lastEpisodeId, 0, updatedAt]. */
    val progress = mutableStateMapOf<String, LongArray>()

    // ---------- Navigation memory ----------
    var section by mutableStateOf(Section.Home)
    var tab by mutableStateOf(Tab.All)
    var mediaTab by mutableStateOf(MediaTab.Movies)
    var mediaCategoryId by mutableStateOf<String?>(null)
    var detail by mutableStateOf<Detail?>(null)
    var searchQuery by mutableStateOf("")
    var categoryId by mutableStateOf<String?>(null)
    var guideCategoryId by mutableStateOf<String?>(null)
    var focusedStreamId by mutableStateOf<Int?>(null)
    var playback by mutableStateOf<Playback?>(null)
    // ---------- Theater layout ----------
    /** null = all channels, FAVORITES_KEY = favorites, else a category id. */
    var theaterCategory by mutableStateOf<String?>(null)
    var channelSort by mutableStateOf(ChannelSort.Default)

    // ---------- Live & Media layout ----------
    var studioMedia by mutableStateOf(false)
    var studioView by mutableStateOf(StudioView.List)
    /** -1 = all channels, -2 = favorites, otherwise a [UserList] id. */
    var studioList by mutableStateOf(-1)
    var studioChannel by mutableStateOf<Channel?>(null)

    // ---------- per-profile extras ----------
    val userLists = mutableStateListOf<UserList>()
    /** "m<id>" / "s<id>" → 1 (liked) or -1 (disliked). */
    val likes = mutableStateMapOf<String, Int>()

    /** Where to go after the PIN is entered (e.g. leaving a kids profile). */
    var unlockTarget: Screen? = null

    private val epgCache = HashMap<Int, Pair<Long, List<Programme>>>()
    private val fullEpgCache = HashMap<Int, Pair<Long, List<Programme>>>()

    // ================================================================ start / sign in

    fun start() {
        val creds = store.loadCredentials()
        if (creds == null) { screen = Screen.Login; return }
        Nova.decode(store.getSecret("theme_last"))
        api = runCatching { XtreamApi(creds) }.getOrNull()
        if (api == null) { screen = Screen.Login; return }
        loadProfiles()
        screen = if (store.hasPin) Screen.Locked else Screen.Loading
    }

    /** Signs in, and only stores the credentials once the server accepted them. */
    suspend fun signIn(creds: Credentials) {
        val newApi = XtreamApi(creds)
        val info = newApi.authenticate()
        store.saveCredentials(creds)
        api = newApi
        account = info
        loadProfiles()
        screen = Screen.Loading
    }

    /** After the channel list is loaded (or the PIN is entered): pick a profile. */
    fun afterLoaded() {
        val remembered = store.rememberedProfile?.let { id -> profiles.firstOrNull { it.id == id } }
        when {
            profile != null -> screen = Screen.Home
            profiles.size == 1 -> { selectProfile(profiles[0]); screen = Screen.Home }
            remembered != null -> { selectProfile(remembered); screen = Screen.Home }
            else -> screen = Screen.Profiles
        }
    }

    suspend fun load() {
        val a = api ?: run { screen = Screen.Login; return }
        loadError = null
        try {
            if (account == null) account = a.authenticate()
            val cats = a.liveCategories().distinctBy { it.id }
            val chans = a.liveChannels().distinctBy { it.streamId }
            val used = chans.mapNotNullTo(HashSet()) { it.categoryId }
            allCategories = cats.filter { it.id in used }
            allChannels = chans
            altIndex = null
            epgCache.clear(); fullEpgCache.clear()
            applyProfileFilter()
            afterLoaded()
        } catch (e: XtreamException) {
            loadError = e.message
        }
    }

    suspend fun loadMedia(force: Boolean = false) {
        if ((mediaLoaded && !force) || mediaLoading) return
        val a = api ?: return
        mediaLoading = true; mediaError = null
        try {
            allVodCats = a.vodCategories()
            allVod = a.vodStreams().sortedByDescending { it.added }
            allSeriesCats = runCatching { a.seriesCategories() }.getOrDefault(emptyList())
            allSeries = runCatching { a.seriesList() }.getOrDefault(emptyList())
            mediaLoaded = true
            applyProfileFilter()
        } catch (e: XtreamException) {
            mediaError = e.message
        } finally {
            mediaLoading = false
        }
    }

    // ================================================================ profiles

    private fun loadProfiles() {
        profiles.clear()
        val raw = store.getSecret("profiles")
        if (raw != null) {
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    profiles += Profile(o.getInt("id"), o.getString("name"), o.optInt("color"), o.optBoolean("kids"))
                }
            }
        }
        if (profiles.isEmpty()) {
            // First run (or upgrade from a version without profiles): one profile
            // that inherits any favorites and history saved before.
            val me = Profile(1, "Me", 0, false)
            profiles += me
            saveProfiles()
            store.putSecret("fav_1", store.loadFavorites().joinToString(","))
            store.putSecret("rec_1", store.loadRecents().joinToString(","))
        }
        profile = null
    }

    private fun saveProfiles() {
        val arr = JSONArray()
        profiles.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("color", it.color).put("kids", it.kids))
        }
        store.putSecret("profiles", arr.toString())
    }

    fun selectProfile(p: Profile) {
        profile = p
        fun ids(key: String) = store.getSecret(key)?.split(',')?.mapNotNull { it.toIntOrNull() } ?: emptyList()
        favorites.clear(); favorites.addAll(ids("fav_${p.id}"))
        recents.clear(); recents.addAll(ids("rec_${p.id}"))
        myList.clear(); myList.addAll(store.getSecret("list_${p.id}")?.split(',')?.filter { it.isNotBlank() } ?: emptyList())
        progress.clear()
        store.getSecret("pos_${p.id}")?.let { raw ->
            runCatching {
                val o = JSONObject(raw)
                o.keys().forEach { k ->
                    val a = o.getJSONArray(k)
                    progress[k] = LongArray(a.length().coerceAtLeast(3)) { i -> a.optLong(i) }
                }
            }
        }
        userLists.clear()
        store.getSecret("lists_${p.id}")?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val ids = o.getJSONArray("ids")
                    userLists += UserList(o.getInt("id"), o.getString("name"), (0 until ids.length()).map { ids.getInt(it) })
                }
            }
        }
        likes.clear()
        store.getSecret("likes_${p.id}")?.let { raw ->
            runCatching { val o = JSONObject(raw); o.keys().forEach { k -> likes[k] = o.getInt(k) } }
        }
        studioList = -1; studioChannel = null; studioView = StudioView.List; theaterCategory = null
        Nova.decode(store.getSecret("theme_${p.id}") ?: store.getSecret("theme_last"))
        section = Section.Home; detail = null; categoryId = null; mediaCategoryId = null
        focusedStreamId = null; searchQuery = ""
        applyProfileFilter()
    }

    fun addProfile(name: String, kids: Boolean): Profile? {
        if (profiles.size >= MAX_PROFILES) return null
        val id = (profiles.maxOfOrNull { it.id } ?: 0) + 1
        val p = Profile(id, name.trim().ifEmpty { "Profile $id" }.take(20), id % AVATAR_COLORS, kids)
        profiles += p
        saveProfiles()
        return p
    }

    fun updateProfile(p: Profile) {
        val i = profiles.indexOfFirst { it.id == p.id }
        if (i < 0) return
        profiles[i] = p
        saveProfiles()
        if (profile?.id == p.id) { profile = p; applyProfileFilter() }
    }

    fun deleteProfile(p: Profile) {
        if (profiles.size <= 1) return
        profiles.removeAll { it.id == p.id }
        saveProfiles()
        listOf("fav_", "rec_", "list_", "pos_").forEach { store.removeSecret(it + p.id) }
        if (store.rememberedProfile == p.id) store.rememberedProfile = null
        if (profile?.id == p.id) { profile = null; screen = Screen.Profiles }
    }

    val isKids: Boolean get() = profile?.kids == true

    /** Kids profiles only see children's categories; adult categories are always hidden for them. */
    private fun applyProfileFilter() {
        val kids = isKids
        fun allowed(c: Category) = !kids || (KIDS.containsMatchIn(c.name) && !ADULT.containsMatchIn(c.name))
        val liveCats = allCategories.filter(::allowed)
        val liveIds = liveCats.mapTo(HashSet()) { it.id }
        categories = liveCats
        channels = if (kids) allChannels.filter { it.categoryId in liveIds } else allChannels
        if (categoryId != null && categories.none { it.id == categoryId }) categoryId = null

        val vCats = allVodCats.filter(::allowed)
        val vIds = vCats.mapTo(HashSet()) { it.id }
        vodCategories = vCats
        vod = if (kids) allVod.filter { it.categoryId in vIds } else allVod
        val sCats = allSeriesCats.filter(::allowed)
        val sIds = sCats.mapTo(HashSet()) { it.id }
        seriesCategories = sCats
        series = if (kids) allSeries.filter { it.categoryId in sIds } else allSeries
    }

    // ================================================================ per-profile data

    private fun pid() = profile?.id ?: 1

    fun isFavorite(id: Int) = id in favorites

    fun toggleFavorite(id: Int) {
        if (id in favorites) favorites.remove(id) else favorites.add(id)
        store.putSecret("fav_${pid()}", favorites.joinToString(","))
    }

    /** Remembers the last 12 channels watched, newest first. */
    fun markWatched(id: Int) {
        recents.remove(id)
        recents.add(0, id)
        while (recents.size > 12) recents.removeAt(recents.lastIndex)
        store.putSecret("rec_${pid()}", recents.joinToString(","))
    }

    /** Saves the current colors and layout for this profile. */
    fun saveTheme() {
        store.putSecret("theme_${pid()}", Nova.encode())
        store.putSecret("theme_last", Nova.encode())
    }

    // ---------- stream quality seen per channel (shown as badges in lists) ----------
    val streamInfo = mutableStateMapOf<Int, String>()
    private var streamInfoLoaded = false

    fun loadStreamInfo() {
        if (streamInfoLoaded) return
        streamInfoLoaded = true
        store.getSecret("streaminfo")?.let { raw ->
            runCatching {
                val o = JSONObject(raw)
                o.keys().forEach { k -> k.toIntOrNull()?.let { streamInfo[it] = o.getString(k) } }
            }
        }
    }

    fun rememberStreamInfo(streamId: Int, badge: String) {
        if (streamInfo[streamId] == badge) return
        streamInfo[streamId] = badge
        val o = JSONObject()
        streamInfo.entries.toList().takeLast(3000).forEach { (k, v) -> o.put(k.toString(), v) }
        store.putSecret("streaminfo", o.toString())
    }

    fun inMyList(key: String) = key in myList

    fun toggleMyList(key: String) {
        if (key in myList) myList.remove(key) else myList.add(0, key)
        store.putSecret("list_${pid()}", myList.joinToString(","))
    }

    fun saveProgress(key: String, posMs: Long, durMs: Long) {
        when {
            durMs <= 0 -> return
            // Finished: remember it as watched (position = length).
            posMs > durMs * 0.95 -> progress[key] = longArrayOf(durMs, durMs, System.currentTimeMillis())
            // Barely started: don't keep a position.
            posMs < 30_000 -> if (progress[key]?.let { isWatched(it) } != true) progress.remove(key)
            else -> progress[key] = longArrayOf(posMs, durMs, System.currentTimeMillis())
        }
        persistProgress()
    }

    /** Where to resume a movie or episode (0 = from the start, also when it was finished). */
    fun resumeAt(key: String): Long = progress[key]?.takeIf { !isWatched(it) }?.get(0) ?: 0L

    fun watched(key: String): Boolean = progress[key]?.let { isWatched(it) } == true

    private fun isWatched(v: LongArray) = v[1] > 0 && v[0] >= v[1] * 0.95

    fun rememberEpisode(seriesId: Int, episodeId: Int, season: Int = 0, number: Int = 0) {
        progress["s$seriesId"] = longArrayOf(episodeId.toLong(), 0, System.currentTimeMillis(), season.toLong(), number.toLong())
        persistProgress()
    }

    private fun persistProgress() {
        // Keep the 400 most recent entries.
        val entries = progress.entries.sortedByDescending { it.value.getOrElse(2) { 0 } }.take(400)
        val o = JSONObject()
        entries.forEach { (k, v) -> o.put(k, JSONArray().apply { v.forEach { put(it) } }) }
        store.putSecret("pos_${pid()}", o.toString())
    }

    // ---------- likes ----------

    fun setLike(key: String, value: Int) {
        if (likes[key] == value) likes.remove(key) else likes[key] = value
        val o = JSONObject()
        likes.forEach { (k, v) -> o.put(k, v) }
        store.putSecret("likes_${pid()}", o.toString())
    }

    // ---------- custom channel lists ----------

    private fun saveLists() {
        val arr = JSONArray()
        userLists.forEach { l ->
            arr.put(JSONObject().put("id", l.id).put("name", l.name).put("ids", JSONArray().apply { l.ids.forEach { put(it) } }))
        }
        store.putSecret("lists_${pid()}", arr.toString())
    }

    fun createList(name: String, firstChannel: Int? = null): UserList {
        val id = (userLists.maxOfOrNull { it.id } ?: 0) + 1
        val l = UserList(id, name.trim().ifEmpty { "List $id" }.take(24), listOfNotNull(firstChannel))
        userLists += l
        saveLists()
        return l
    }

    fun toggleInList(listId: Int, streamId: Int) {
        val i = userLists.indexOfFirst { it.id == listId }
        if (i < 0) return
        val l = userLists[i]
        userLists[i] = l.copy(ids = if (streamId in l.ids) l.ids - streamId else l.ids + streamId)
        saveLists()
    }

    fun deleteList(listId: Int) {
        userLists.removeAll { it.id == listId }
        if (studioList == listId) studioList = -1
        saveLists()
    }

    fun channelsOfList(listId: Int): List<Channel> {
        val byId = channels.associateBy { it.streamId }
        return when (listId) {
            -1 -> channels
            -2 -> favorites.mapNotNull { byId[it] }
            else -> userLists.firstOrNull { it.id == listId }?.ids?.mapNotNull { byId[it] }.orEmpty()
        }
    }

    fun sorted(list: List<Channel>): List<Channel> = when (channelSort) {
        ChannelSort.Default -> list
        ChannelSort.Name -> list.sortedBy { it.name.lowercase() }
        ChannelSort.Number -> list.sortedBy { it.number }
    }

    // ================================================================ navigation

    fun openSection(s: Section) {
        section = s
        detail = null
        when (s) {
            Section.Live -> { tab = Tab.All; if (theaterCategory == FAVORITES_KEY) theaterCategory = null }
            Section.Favorites -> { tab = Tab.Favorites; theaterCategory = FAVORITES_KEY }
            Section.Series -> mediaTab = MediaTab.Series
            Section.Movies -> if (mediaTab == MediaTab.Series && Nova.style == app.nova.tv.ui.UiStyle.Theater) mediaTab = MediaTab.Movies
            else -> {}
        }
    }

    fun play(list: List<Channel>, index: Int) {
        if (list.isEmpty()) return
        playback = Playback.Live(list, index.coerceIn(0, list.lastIndex))
        screen = Screen.Player
    }

    fun playCatchup(channel: Channel, programme: Programme) {
        playback = Playback.Catchup(channel, programme)
        screen = Screen.Player
    }

    fun playMovie(item: VodItem, startMs: Long = 0) {
        playback = Playback.Movie(item, startMs)
        screen = Screen.Player
    }

    fun playEpisode(series: SeriesItem, ep: Episode, all: List<Episode>, startMs: Long = 0) {
        rememberEpisode(series.id, ep.id, ep.season, ep.number)
        playback = Playback.Show(series, ep, all, startMs)
        screen = Screen.Player
    }

    // ================================================================ guide

    suspend fun epg(streamId: Int): List<Programme> {
        val now = System.currentTimeMillis()
        epgCache[streamId]?.let { (at, list) ->
            val stillCurrent = list.firstOrNull()?.let { it.endMs > now } ?: (now - at < 10 * 60_000)
            if (stillCurrent && now - at < 30 * 60_000) return list
        }
        val list = api?.shortEpg(streamId) ?: emptyList()
        epgCache[streamId] = now to list
        return list
    }

    suspend fun fullEpg(streamId: Int): List<Programme> {
        val now = System.currentTimeMillis()
        fullEpgCache[streamId]?.let { (at, list) -> if (now - at < 60 * 60_000) return list }
        val list = api?.fullEpg(streamId) ?: emptyList()
        fullEpgCache[streamId] = now to list
        return list
    }

    fun peekFullEpg(streamId: Int): List<Programme>? = fullEpgCache[streamId]?.second

    // ================================================================ auto-switch

    private var altIndex: Map<String, List<Channel>>? = null

    /** Other entries in the playlist that carry the same channel (e.g. "UK: Sky Sports 1 HD" / "Sky Sports 1 FHD"). */
    fun alternatesFor(ch: Channel): List<Channel> {
        val idx = altIndex ?: allChannels.groupBy { normalizeName(it.name) }.also { altIndex = it }
        return idx[normalizeName(ch.name)].orEmpty()
    }

    // ================================================================ sign out / lock

    fun signOut() {
        store.wipeAll()
        api = null; account = null
        allChannels = emptyList(); allCategories = emptyList()
        allVod = emptyList(); allVodCats = emptyList(); allSeries = emptyList(); allSeriesCats = emptyList()
        channels = emptyList(); categories = emptyList()
        vod = emptyList(); vodCategories = emptyList(); series = emptyList(); seriesCategories = emptyList()
        mediaLoaded = false
        profiles.clear(); profile = null
        favorites.clear(); recents.clear(); myList.clear(); progress.clear()
        epgCache.clear(); fullEpgCache.clear(); altIndex = null
        streamInfo.clear(); streamInfoLoaded = false
        section = Section.Home; searchQuery = ""; detail = null; playback = null
        tab = Tab.All; categoryId = null; focusedStreamId = null
        screen = Screen.Login
    }

    /** Called when the app leaves the screen: re-lock if a PIN is set. */
    fun onBackgrounded() {
        if (store.hasPin && screen != Screen.Login && screen != Screen.SetPin) {
            screen = Screen.Locked
        }
    }

    companion object {
        const val MAX_PROFILES = 6
        const val FAVORITES_KEY = "__favorites__"
        const val AVATAR_COLORS = 6

        private val KIDS = Regex(
            "kid|child|cartoon|anima|family|junior|disney|nick|baby|toon|enfant|kinder|niñ|infantil|bambin|çocuk|cocuk|детск|мульт|մանկ",
            RegexOption.IGNORE_CASE,
        )
        private val ADULT = Regex("adult|xxx|18\\+|porn|erotic|for adults", RegexOption.IGNORE_CASE)

        private val PREFIX = Regex("^\\s*[\\[(|]?[A-Za-z]{2,3}[\\])|:]\\s*[-|:]?\\s*")
        private val TAGS = Regex("\\b(uhd|fhd|hd|sd|hq|lq|4k|8k|hevc|h265|h\\.265|backup|raw|vip|50fps|60fps|1080p?|720p?)\\b", RegexOption.IGNORE_CASE)

        fun normalizeName(name: String): String =
            name.replace(PREFIX, "")
                .replace(TAGS, "")
                .lowercase()
                .filter { it.isLetterOrDigit() }
    }
}
