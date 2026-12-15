package app.nova.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.nova.tv.data.AccountInfo
import app.nova.tv.data.Category
import app.nova.tv.data.Channel
import app.nova.tv.data.Credentials
import app.nova.tv.data.Programme
import app.nova.tv.data.SecureStore
import app.nova.tv.data.XtreamApi
import app.nova.tv.data.XtreamException

enum class Screen { Login, Locked, Loading, Home, Player, SetPin }
enum class Tab { All, Favorites }

/** Pages reachable from the left-side menu. */
enum class Section { Home, Search, Live, Favorites, Settings }

/** Holds everything the screens share. Lives as long as the activity. */
class AppState(val store: SecureStore) {

    var screen by mutableStateOf(Screen.Login)
    var api: XtreamApi? = null
        private set
    var account by mutableStateOf<AccountInfo?>(null)
    var categories by mutableStateOf<List<Category>>(emptyList())
    var channels by mutableStateOf<List<Channel>>(emptyList())
    val favorites = mutableStateListOf<Int>()
    var loadError by mutableStateOf<String?>(null)

    // What the home screen was showing, so Back from the player returns to the same spot.
    var section by mutableStateOf(Section.Home)
    var tab by mutableStateOf(Tab.All)
    var searchQuery by mutableStateOf("")
    val recents = mutableStateListOf<Int>()
    var categoryId by mutableStateOf<String?>(null)
    var focusedStreamId by mutableStateOf<Int?>(null)

    // What the player zaps through with up/down.
    var playList: List<Channel> = emptyList()
    var playIndex by mutableStateOf(0)

    val epgCache = HashMap<Int, Pair<Long, List<Programme>>>()

    fun start() {
        val creds = store.loadCredentials()
        if (creds == null) {
            screen = Screen.Login
            return
        }
        api = runCatching { XtreamApi(creds) }.getOrNull()
        if (api == null) { screen = Screen.Login; return }
        favorites.clear(); favorites.addAll(store.loadFavorites())
        recents.clear(); recents.addAll(store.loadRecents())
        screen = if (store.hasPin) Screen.Locked else Screen.Loading
    }

    /** Signs in, and only stores the credentials once the server accepted them. */
    suspend fun signIn(creds: Credentials) {
        val newApi = XtreamApi(creds)
        val info = newApi.authenticate()
        store.saveCredentials(creds)
        api = newApi
        account = info
        favorites.clear(); favorites.addAll(store.loadFavorites())
        recents.clear(); recents.addAll(store.loadRecents())
        screen = Screen.Loading
    }

    suspend fun load() {
        val a = api ?: run { screen = Screen.Login; return }
        loadError = null
        try {
            if (account == null) account = a.authenticate()
            val cats = a.liveCategories().distinctBy { it.id }
            val chans = a.liveChannels().distinctBy { it.streamId }
            val used = chans.mapNotNullTo(HashSet()) { it.categoryId }
            categories = cats.filter { it.id in used }
            channels = chans
            if (categoryId != null && categories.none { it.id == categoryId }) categoryId = null
            epgCache.clear()
            screen = Screen.Home
        } catch (e: XtreamException) {
            loadError = e.message
        }
    }

    fun isFavorite(id: Int) = id in favorites

    fun toggleFavorite(id: Int) {
        if (id in favorites) favorites.remove(id) else favorites.add(id)
        store.saveFavorites(favorites.toList())
    }

    fun openSection(s: Section) {
        section = s
        when (s) {
            Section.Live -> tab = Tab.All
            Section.Favorites -> tab = Tab.Favorites
            else -> {}
        }
    }

    /** Remembers the last 12 channels watched, newest first. */
    fun markWatched(id: Int) {
        recents.remove(id)
        recents.add(0, id)
        while (recents.size > 12) recents.removeAt(recents.lastIndex)
        store.saveRecents(recents.toList())
    }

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

    fun play(list: List<Channel>, index: Int) {
        if (list.isEmpty()) return
        playList = list
        playIndex = index.coerceIn(0, list.lastIndex)
        screen = Screen.Player
    }

    fun signOut() {
        store.wipeAll()
        api = null; account = null
        channels = emptyList(); categories = emptyList()
        favorites.clear(); recents.clear(); epgCache.clear()
        section = Section.Home; searchQuery = ""
        tab = Tab.All; categoryId = null; focusedStreamId = null
        screen = Screen.Login
    }

    /** Called when the app leaves the screen: re-lock if a PIN is set. */
    fun onBackgrounded() {
        if (store.hasPin && screen != Screen.Login && screen != Screen.SetPin) {
            screen = Screen.Locked
        }
    }
}
