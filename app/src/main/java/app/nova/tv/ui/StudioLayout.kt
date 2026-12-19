package app.nova.tv.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.nova.tv.AppState
import app.nova.tv.Detail
import app.nova.tv.MediaTab
import app.nova.tv.Section
import app.nova.tv.StudioView
import app.nova.tv.data.Channel
import app.nova.tv.data.Episode
import app.nova.tv.data.Programme
import app.nova.tv.data.SeriesInfo
import app.nova.tv.data.SeriesItem
import app.nova.tv.data.VodItem
import app.nova.tv.data.XtreamApi
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Live & Media" layout: a sidebar that switches between Live (channels, your
 * own lists, favorites) and Media (movies, series, My list). Channels play in a
 * live preview as you move through them, and each channel has its own page.
 */
@Composable
fun StudioShell(state: AppState) {
    var grab by remember { mutableStateOf(true) }
    // Hold OK on a channel opens the list picker; naming = streamId to add to a new list (or -1 for none).
    var picker by remember { mutableStateOf<Channel?>(null) }
    var naming by remember { mutableStateOf<Int?>(null) }

    val select: (Section) -> Unit = { s -> grab = false; state.openSection(s) }

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            StudioSidebar(state, select, onNewList = { naming = -1 }, onOpenChannel = { ch ->
                grab = false
                state.openSection(Section.Live)
                state.studioChannel = ch
                state.studioView = StudioView.Channel
            })
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (state.studioMedia) {
                    when (state.section) {
                        Section.Search -> SearchSection(state, grab)
                        Section.Movies, Section.Series -> MoviesSection(state, grab)
                        Section.Settings -> SettingsScreen(state)
                        else -> StudioMediaHome(state, grab)
                    }
                } else {
                    when (state.section) {
                        Section.Home -> HomeSection(state, grab)
                        Section.Search -> SearchSection(state, grab)
                        Section.Guide -> GuideSection(state, grab)
                        Section.Settings -> SettingsScreen(state)
                        Section.Movies, Section.Series -> MoviesSection(state, grab)
                        else -> StudioChannels(state, grab, onHold = { picker = it }, onNewList = { naming = -1 })
                    }
                }
            }
        }

        picker?.let { ch ->
            ListPicker(state, ch, onNewList = { naming = ch.streamId; picker = null }) { picker = null }
        }
        naming?.let { forId ->
            NewListDialog(onCreate = { name ->
                val l = state.createList(name, forId.takeIf { it >= 0 })
                naming = null
                if (forId < 0) { state.openSection(Section.Lists); state.studioList = l.id; state.studioView = StudioView.List }
            }) { naming = null }
        }
    }
}

// ---------------------------------------------------------------- sidebar

@Composable
private fun StudioSidebar(
    state: AppState,
    onSelect: (Section) -> Unit,
    onNewList: () -> Unit,
    onOpenChannel: (Channel) -> Unit,
) {
    val sec = state.section
    LazyColumn(
        Modifier.width(210.dp).fillMaxHeight().background(Nova.Surface),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item {
            Row(Modifier.padding(start = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                ModeTab("Live", !state.studioMedia) { state.studioMedia = false; onSelect(Section.Home) }
                Spacer(Modifier.width(4.dp))
                ModeTab("Media", state.studioMedia) { state.studioMedia = true; onSelect(Section.Home) }
            }
        }
        item { SideItem("⌂", "Home", sec == Section.Home) { onSelect(Section.Home) } }
        item { SideItem("⌕", "Search", sec == Section.Search) { onSelect(Section.Search) } }
        item { SideLabel("My lists") }
        if (!state.studioMedia) {
            item {
                SideItem("▭", "Channels", (sec == Section.Live || sec == Section.Guide) && state.studioList == -1) {
                    onSelect(Section.Live); state.studioList = -1; state.studioView = StudioView.List
                }
            }
            item {
                SideItem("☆", "Favorites", state.studioList == -2 && sec in setOf(Section.Live, Section.Favorites, Section.Lists)) {
                    onSelect(Section.Lists); state.studioList = -2; state.studioView = StudioView.List
                }
            }
            items(state.userLists, key = { it.id }) { l ->
                SideItem("≡", l.name, sec == Section.Lists && state.studioList == l.id) {
                    onSelect(Section.Lists); state.studioList = l.id; state.studioView = StudioView.List
                }
            }
            item { SideItem("+", "New list", false, dim = true) { onNewList() } }
            val favs = state.channelsOfList(-2)
            if (favs.isNotEmpty()) {
                item { SideLabel("Favorite channels") }
                items(favs.take(12), key = { "f" + it.streamId }) { ch ->
                    SideChannel(ch, state.studioView == StudioView.Channel && state.studioChannel?.streamId == ch.streamId) { onOpenChannel(ch) }
                }
            }
        } else {
            item {
                SideItem("▣", "Movies", sec == Section.Movies && state.mediaTab == MediaTab.Movies) {
                    onSelect(Section.Movies); state.mediaTab = MediaTab.Movies
                }
            }
            item { SideItem("▤", "Series", sec == Section.Series) { onSelect(Section.Series) } }
            item {
                SideItem("⚑", "My list", sec == Section.Movies && state.mediaTab == MediaTab.MyList) {
                    onSelect(Section.Movies); state.mediaTab = MediaTab.MyList
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
        item {
            SideItem("●", state.profile?.name ?: "Settings", sec == Section.Settings) { onSelect(Section.Settings) }
        }
    }
}

@Composable
private fun ModeTab(text: String, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text,
            style = Nova.Title.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (focused) Color.Black else if (selected) Color.White else Nova.Dim,
            ),
        )
    }
}

@Composable
private fun SideLabel(text: String) {
    Text(text, style = Nova.Small.copy(fontSize = 11.sp, color = Nova.Dim), modifier = Modifier.padding(start = 10.dp, top = 14.dp, bottom = 4.dp))
}

@Composable
private fun SideItem(icon: String, label: String, selected: Boolean, dim: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    focused -> Color.White
                    selected -> Nova.Surface2
                    else -> Color.Transparent
                }
            )
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, style = Nova.Body.copy(color = if (focused) Color.Black else if (selected) Nova.Accent else Nova.Muted), modifier = Modifier.width(22.dp))
        Text(
            label,
            style = Nova.Body.copy(
                color = if (focused) Color.Black else if (selected) Color.White else if (dim) Nova.Muted else Color(0xFFD0D0D6),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SideChannel(ch: Channel, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Color.White else if (selected) Nova.Surface2 else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Logo(ch, Modifier.size(width = 30.dp, height = 20.dp))
        Spacer(Modifier.width(8.dp))
        Text(ch.name, style = Nova.Small.copy(fontSize = 12.sp, color = if (focused) Color.Black else Color(0xFFD0D0D6)),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------- channels (list / guide / channel page)

@Composable
private fun StudioChannels(state: AppState, grab: Boolean, onHold: (Channel) -> Unit, onNewList: () -> Unit) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val base = state.channelsOfList(state.studioList)
    val visible = remember(base, state.categoryId, state.studioList) {
        if (state.studioList == -1) state.categoryId?.let { id -> base.filter { it.categoryId == id } } ?: base else base
    }
    val focusedCh = state.focusedStreamId?.let { id -> visible.firstOrNull { it.streamId == id } } ?: visible.firstOrNull()

    val channelPage = state.studioChannel
    if (state.studioView == StudioView.Channel && channelPage != null) {
        BackHandler { state.studioView = StudioView.List }
        StudioChannelPage(state, channelPage, if (visible.any { it.streamId == channelPage.streamId }) visible else state.channels, onHold)
        return
    }
    val restore = remember { FocusRequester() }
    val restoreId = remember(state.studioList, state.categoryId) { focusedCh?.streamId }
    LaunchedEffect(state.studioList, state.categoryId) {
        val idx = visible.indexOfFirst { it.streamId == restoreId }
        if (idx > 3) listState.scrollToItem(idx - 3)
        if (grab) { delay(80); runCatching { restore.requestFocus() } }
    }
    if (state.studioView == StudioView.Guide) BackHandler { state.studioView = StudioView.List }

    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 28.dp, top = 18.dp)) {
        // Header: lists as tabs, "+", count and view switch.
        Row(verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                item { BigTab("All channels", state.studioList == -1) { state.studioList = -1 } }
                item { BigTab("Favorites", state.studioList == -2) { state.studioList = -2 } }
                items(state.userLists, key = { it.id }) { l -> BigTab(l.name, state.studioList == l.id) { state.studioList = l.id } }
                item { BigTab("+", false) { onNewList() } }
            }
            Text("${visible.size} channels   ", style = Nova.Small)
            TvButton("☰ List", { state.studioView = StudioView.List }, selected = state.studioView == StudioView.List)
            Spacer(Modifier.width(6.dp))
            TvButton("▦ Guide", { state.studioView = StudioView.Guide }, selected = state.studioView == StudioView.Guide)
        }
        Spacer(Modifier.height(10.dp))

        if (state.studioView == StudioView.Guide) {
            Box(Modifier.fillMaxSize()) { GuideSection(state, grabFocus = false) }
        } else {
        if (state.studioList == -1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { TvButton("All  ${state.channels.size}", { state.categoryId = null; scope.launch { listState.scrollToItem(0) } }, selected = state.categoryId == null) }
                items(state.categories, key = { it.id }) { c ->
                    TvButton(c.name, { state.categoryId = c.id; scope.launch { listState.scrollToItem(0) } }, selected = state.categoryId == c.id)
                }
            }
            Spacer(Modifier.height(10.dp))
        } else if (state.studioList > 0) {
            Row {
                TvButton("Delete this list", { state.deleteList(state.studioList) }, danger = true)
            }
            Spacer(Modifier.height(10.dp))
        }

        if (visible.isEmpty()) {
            Text(
                if (state.studioList == -1) "No channels." else "This list is empty. Hold OK on any channel to add it.",
                style = Nova.Body.copy(color = Nova.Muted, fontSize = 16.sp),
            )
        } else Row(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(0.58f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(bottom = 80.dp),
            ) {
                itemsIndexed(visible, key = { _, c -> c.streamId }) { _, ch ->
                    StudioRow(
                        state, ch,
                        modifier = if (ch.streamId == restoreId) Modifier.focusRequester(restore) else Modifier,
                        onOpen = { state.studioChannel = ch; state.studioView = StudioView.Channel },
                        onHold = { onHold(ch) },
                    )
                }
            }
            Spacer(Modifier.width(22.dp))
            Box(Modifier.weight(0.42f).fillMaxHeight()) {
                if (focusedCh != null) StudioPreview(state, focusedCh)
            }
        }
        }
    }
}

@Composable
private fun StudioRow(state: AppState, ch: Channel, modifier: Modifier, onOpen: () -> Unit, onHold: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    var epg by remember(ch.streamId) { mutableStateOf<List<Programme>?>(null) }
    LaunchedEffect(ch.streamId) { delay(400); epg = state.epg(ch.streamId) }
    val now = System.currentTimeMillis()
    val cur = epg?.firstOrNull { it.startMs <= now && it.endMs > now }
    val scale = focusScale(focused, 1.02f)
    Row(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Nova.Surface2 else Color.Transparent)
            .border(1.dp, if (focused) Color(0x55FFFFFF) else Color.Transparent, RoundedCornerShape(10.dp))
            .okPress(ch.streamId, { f -> focused = f; if (f) state.focusedStreamId = ch.streamId }, onOpen, onHold)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Logo(ch, Modifier.size(width = 52.dp, height = 32.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ch.name, style = Nova.Body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (state.isFavorite(ch.streamId)) Text(" ★", style = Nova.Small.copy(color = Nova.Star))
            }
            Text(cur?.title ?: " ", style = Nova.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (cur != null) {
            Column(Modifier.width(72.dp), horizontalAlignment = Alignment.End) {
                Text("until ${fmtTime(cur.endMs)}", style = Nova.Small.copy(fontSize = 11.sp))
                Spacer(Modifier.height(4.dp))
                ProgressLine(((now - cur.startMs).toFloat() / (cur.endMs - cur.startMs).coerceAtLeast(1)).coerceIn(0f, 1f), Modifier.width(60.dp))
            }
        }
    }
}

@Composable
private fun ProgressLine(fraction: Float, modifier: Modifier) {
    Box(modifier.height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x44FFFFFF))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Color.White))
    }
}

/** Right-hand panel: the focused channel plays live, with what's on now and next. */
@Composable
private fun StudioPreview(state: AppState, ch: Channel) {
    var epg by remember(ch.streamId) { mutableStateOf<List<Programme>>(emptyList()) }
    LaunchedEffect(ch.streamId) {
        delay(300)
        epg = if (ch.tvArchive) state.fullEpg(ch.streamId).ifEmpty { state.epg(ch.streamId) } else state.epg(ch.streamId)
    }
    val now = System.currentTimeMillis()
    val cur = epg.firstOrNull { it.startMs <= now && it.endMs > now }
    val upcoming = epg.filter { it.startMs >= now }.take(3)
    Column {
        LivePreview(state, ch, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LiveBadge()
            Spacer(Modifier.width(8.dp))
            Text(ch.name, style = Nova.Small, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        Text(cur?.title ?: ch.name, style = Nova.Title.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (cur != null) {
            Text("${fmtTime(cur.startMs)}–${fmtTime(cur.endMs)}", style = Nova.Small)
            Spacer(Modifier.height(4.dp))
            ProgressLine(((now - cur.startMs).toFloat() / (cur.endMs - cur.startMs).coerceAtLeast(1)).coerceIn(0f, 1f), Modifier.fillMaxWidth(0.6f))
            if (cur.description.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(cur.description, style = Nova.Small.copy(color = Color(0xFFC8C8CC)), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text("No guide from your provider", style = Nova.Small)
        }
        Spacer(Modifier.height(10.dp))
        upcoming.forEach { p ->
            Row {
                Text(fmtTime(p.startMs), style = Nova.Small.copy(color = Color.White), modifier = Modifier.width(52.dp))
                Text(p.title, style = Nova.Small.copy(color = Color(0xFFC8C8CC)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row { KeyHint("OK", "Open"); KeyHint("Hold OK", "Add to list") }
    }
}

@Composable
fun LiveBadge() {
    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Nova.Accent).padding(horizontal = 5.dp, vertical = 1.dp)) {
        Text("LIVE", style = Nova.Small.copy(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold))
    }
}

/**
 * A small live player. It starts after the focus has rested on a channel for a
 * moment, so scrolling quickly doesn't open lots of connections.
 */
@OptIn(UnstableApi::class)
@Composable
fun LivePreview(state: AppState, ch: Channel, modifier: Modifier) {
    val context = LocalContext.current
    val api = state.api
    var playing by remember(ch.streamId) { mutableStateOf(false) }
    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(OkHttpDataSource.Factory(XtreamApi.client)))
            .build()
            .apply { volume = 0.7f; playWhenReady = true }
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onRenderedFirstFrame() { playing = true }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    LaunchedEffect(ch.streamId) {
        player.stop()
        playing = false
        delay(900)
        if (api != null) {
            player.setMediaItem(MediaItem.fromUri(api.streamUrl(ch.streamId)))
            player.prepare()
        }
    }
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Nova.Surface2)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (!playing) Logo(ch, Modifier.fillMaxSize(), big = true)
    }
}

/** Channel page: big live picture, what's on, actions, and the list beside it. */
@Composable
private fun StudioChannelPage(state: AppState, ch: Channel, list: List<Channel>, onHold: (Channel) -> Unit) {
    var epg by remember(ch.streamId) { mutableStateOf<List<Programme>>(emptyList()) }
    LaunchedEffect(ch.streamId) {
        epg = if (ch.tvArchive) state.fullEpg(ch.streamId).ifEmpty { state.epg(ch.streamId) } else state.epg(ch.streamId)
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val cur = epg.firstOrNull { it.startMs <= now && it.endMs > now }
    val next = epg.firstOrNull { it.startMs >= now }
    val group = ch.categoryId?.let { id -> state.categories.firstOrNull { it.id == id }?.name } ?: "Channels"
    val watchFocus = remember { FocusRequester() }
    LaunchedEffect(ch.streamId) { delay(80); runCatching { watchFocus.requestFocus() } }
    val idx = list.indexOfFirst { it.streamId == ch.streamId }.coerceAtLeast(0)

    Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                Text("$group  ›  ${ch.name}", style = Nova.Title.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                LivePreview(state, ch, Modifier.fillMaxWidth().aspectRatio(16f / 9f).widthIn(max = 760.dp))
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveBadge()
                    Text(
                        cur?.let { "  Now · ${fmtTime(it.startMs)}–${fmtTime(it.endMs)} · ${((it.endMs - now) / 60_000).coerceAtLeast(0)} min left" } ?: "  Now",
                        style = Nova.Small,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(cur?.title ?: ch.name, style = Nova.Title.copy(fontSize = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (cur != null) {
                    Spacer(Modifier.height(6.dp))
                    ProgressLine(((now - cur.startMs).toFloat() / (cur.endMs - cur.startMs).coerceAtLeast(1)).coerceIn(0f, 1f), Modifier.width(260.dp))
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(ch, Modifier.size(width = 40.dp, height = 26.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(ch.name, style = Nova.Body.copy(color = Color(0xFFC8C8CC)))
                    state.streamInfo[ch.streamId]?.let { Text("   $it", style = Nova.Small) }
                }
                if (cur != null && cur.description.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(cur.description, style = Nova.Body.copy(color = Color(0xFFC8C8CC)), maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (next != null) {
                    Spacer(Modifier.height(6.dp))
                    Text("Next  ${fmtTime(next.startMs)}  ${next.title}", style = Nova.Small)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvButton("⛶  Watch full screen", { state.play(list, idx) }, Modifier.focusRequester(watchFocus), selected = true)
                    if (ch.tvArchive && cur != null) TvButton("⟲  From the start", { state.playCatchup(ch, cur) }, selected = true)
                    TvButton("▦  TV guide", { state.guideCategoryId = ch.categoryId; state.studioView = StudioView.Guide }, selected = true)
                    if (ch.tvArchive) Text("Catch-up · ${ch.archiveDays} days", style = Nova.Small)
                    TvButton(if (state.isFavorite(ch.streamId)) "★" else "☆", { state.toggleFavorite(ch.streamId) }, selected = true)
                    TvButton("⋯", { onHold(ch) }, selected = true)
                }
            }
        }
        Spacer(Modifier.width(18.dp))
        // Channel list on the right
        val side = rememberLazyListState(initialFirstVisibleItemIndex = (idx - 3).coerceAtLeast(0))
        LazyColumn(
            state = side,
            modifier = Modifier.width(280.dp).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(Nova.Surface),
            contentPadding = PaddingValues(8.dp),
        ) {
            itemsIndexed(list, key = { _, c -> c.streamId }) { _, c ->
                PageListRow(state, c, c.streamId == ch.streamId) { state.studioChannel = c }
            }
        }
    }
}

@Composable
private fun PageListRow(state: AppState, ch: Channel, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var epg by remember(ch.streamId) { mutableStateOf<List<Programme>?>(null) }
    LaunchedEffect(ch.streamId) { delay(500); epg = state.epg(ch.streamId) }
    val now = System.currentTimeMillis()
    val cur = epg?.firstOrNull { it.startMs <= now && it.endMs > now }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Color.White else if (selected) Nova.Surface2 else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Logo(ch, Modifier.size(width = 40.dp, height = 26.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(ch.name, style = Nova.Small.copy(color = if (focused) Color.Black else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (cur != null) Text(cur.title, style = Nova.Small.copy(fontSize = 11.sp, color = if (focused) Color.DarkGray else Nova.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (state.isFavorite(ch.streamId)) Text("★", style = Nova.Small.copy(color = Nova.Star))
    }
}

// ---------------------------------------------------------------- dialogs

@Composable
private fun DialogFrame(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    BackHandler { onDismiss() }
    Box(Modifier.fillMaxSize().background(Color(0xB3000000)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(380.dp).clip(RoundedCornerShape(18.dp)).background(Nova.Surface).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = Nova.Title.copy(fontSize = 18.sp))
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun ListPicker(state: AppState, ch: Channel, onNewList: () -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
    DialogFrame("Add “${ch.name}” to…", onDismiss) {
        TvButton(
            (if (state.isFavorite(ch.streamId)) "✓  " else "     ") + "Favorites",
            { state.toggleFavorite(ch.streamId) },
            Modifier.fillMaxWidth().focusRequester(first),
        )
        state.userLists.forEach { l ->
            TvButton((if (ch.streamId in l.ids) "✓  " else "     ") + l.name, { state.toggleInList(l.id, ch.streamId) }, Modifier.fillMaxWidth())
        }
        TvButton("+  New list…", onNewList, Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        TvButton("Done", onDismiss, selected = true)
    }
}

@Composable
private fun NewListDialog(onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
    DialogFrame("New list", onDismiss) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(24) },
            singleLine = true,
            label = { Text("Name, e.g. Sports") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().focusRequester(first),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.White, unfocusedBorderColor = Nova.Line,
                focusedLabelColor = Color.White, unfocusedLabelColor = Nova.Muted,
                focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Color.White,
            ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvButton("Create", { onCreate(name) }, selected = true)
            TvButton("Cancel", onDismiss)
        }
    }
}

// ---------------------------------------------------------------- media home

private class Cont(val key: String, val title: String, val sub: String, val image: String?, val fraction: Float, val open: () -> Unit)

@Composable
private fun StudioMediaHome(state: AppState, grab: Boolean) {
    LaunchedEffect(Unit) { state.loadMedia() }
    fun rating(r: String?) = r?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
    val popular = remember(state.vod) { state.vod.sortedByDescending { rating(it.rating) }.take(24) }
    val recent = remember(state.vod) { state.vod.take(24) }
    val pickFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (grab) { delay(80); runCatching { pickFocus.requestFocus() } } }

    val cont: List<Cont> = remember(state.progress.toMap(), state.vod, state.series) {
        val movies = state.vod.associateBy { it.id }
        val shows = state.series.associateBy { it.id }
        state.progress.entries.sortedByDescending { it.value.getOrElse(2) { 0 } }.mapNotNull { (k, v) ->
            val id = k.drop(1).toIntOrNull() ?: return@mapNotNull null
            when (k[0]) {
                'm' -> movies[id]?.takeIf { !state.watched(k) }?.let { m ->
                    Cont(k, m.name, "${((v[1] - v[0]) / 60_000).coerceAtLeast(1)} min left", m.poster,
                        if (v[1] > 0) v[0].toFloat() / v[1] else 0f) { state.openSection(Section.Movies); state.detail = Detail.MovieDetail(m) }
                }
                's' -> shows[id]?.let { sh ->
                    val ep = state.progress["e${v[0]}"]
                    val label = if (v.size >= 5 && v[3] > 0) "S${v[3]} · E${v[4]}" else "Continue"
                    val left = ep?.takeIf { it[1] > 0 && it[0] < it[1] }?.let { " · ${((it[1] - it[0]) / 60_000).coerceAtLeast(1)} min left" } ?: ""
                    Cont(k, sh.name, label + left, sh.cover, ep?.let { if (it[1] > 0) it[0].toFloat() / it[1] else 0f } ?: 0f) {
                        state.openSection(Section.Series); state.detail = Detail.SeriesDetail(sh)
                    }
                }
                else -> null
            }
        }.take(20)
    }

    fun pick(good: Boolean) {
        val pool: List<Any> = if (good) {
            (state.vod.filter { rating(it.rating) >= 7.5 } + state.series.filter { rating(it.rating) >= 7.5 })
                .ifEmpty { popular }
        } else {
            (state.vod.filter { !state.watched("m${it.id}") && state.likes["m${it.id}"] != -1 }.take(600) + state.series.take(300))
        }
        when (val p = pool.randomOrNull()) {
            is VodItem -> { state.openSection(Section.Movies); state.detail = Detail.MovieDetail(p) }
            is SeriesItem -> { state.openSection(Section.Series); state.detail = Detail.SeriesDetail(p) }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 40.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Home", style = Nova.Title.copy(fontSize = 24.sp))
                Spacer(Modifier.weight(1f))
                TvButton("☾  What shall we watch tonight?", { pick(false) }, Modifier.focusRequester(pickFocus), selected = true)
                Spacer(Modifier.width(8.dp))
                TvButton("✦  Something good", { pick(true) }, selected = true)
            }
        }
        if (state.mediaLoading && state.vod.isEmpty()) item { Text("Loading movies and series…", style = Nova.Body.copy(color = Nova.Muted), modifier = Modifier.padding(top = 20.dp)) }
        if (cont.isNotEmpty()) {
            item { MediaShelfTitle("Continue watching") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(cont, key = { it.key }) { c -> WideCard(c.title, c.sub, c.image, c.fraction, false, c.open) }
                }
            }
        }
        if (popular.isNotEmpty()) {
            item { MediaShelfTitle("Popular") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(popular, key = { it.id }) { m ->
                        Box(Modifier.width(132.dp)) {
                            PosterCard(m.name, m.poster, m.rating, null) { state.openSection(Section.Movies); state.detail = Detail.MovieDetail(m) }
                        }
                    }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { MediaShelfTitle("Recently added") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recent, key = { it.id }) { m ->
                        Box(Modifier.width(112.dp)) {
                            PosterCard(m.name, m.poster, null, null) { state.openSection(Section.Movies); state.detail = Detail.MovieDetail(m) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaShelfTitle(text: String) {
    Text(text, style = Nova.Title.copy(fontSize = 18.sp), modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))
}

/** Landscape card with a progress line, for "Continue watching" and episodes. */
@Composable
fun WideCard(title: String, sub: String, image: String?, fraction: Float, watched: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale = focusScale(focused, 1.06f)
    Column(Modifier.width(214.dp).graphicsLayer { scaleX = scale; scaleY = scale }) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(12.dp))
                .background(Nova.Surface2)
                .clickable(interactionSource = source, indication = null, onClick = onClick),
        ) {
            Text(title, style = Nova.Small, modifier = Modifier.align(Alignment.Center).padding(8.dp), maxLines = 2)
            if (image != null) {
                AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (focused) 3.dp else 0.dp).clip(RoundedCornerShape(10.dp)))
            }
            if (watched) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(Color(0xCC000000)),
                    contentAlignment = Alignment.Center,
                ) { Text("✓", style = Nova.Small.copy(color = Color.White, fontSize = 11.sp)) }
            }
            if (fraction > 0f && !watched) {
                Box(
                    Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 8.dp)
                        .fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x66FFFFFF))
                ) { Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(Color.White)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(title, style = Nova.Body.copy(fontWeight = FontWeight.SemiBold, color = if (focused) Color.White else Color(0xFFD0D0D6)),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub.isNotEmpty()) Text(sub, style = Nova.Small.copy(fontSize = 11.sp), maxLines = 1)
    }
}

// ---------------------------------------------------------------- series page

@Composable
fun StudioSeriesPage(state: AppState, item: SeriesItem) {
    var info by remember(item.id) { mutableStateOf<SeriesInfo?>(null) }
    var failed by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) { info = state.api?.seriesInfo(item.id); failed = info == null }
    val all: List<Episode> = remember(info) { info?.seasons?.values?.flatten().orEmpty() }
    val key = "s${item.id}"
    val last = state.progress[key]?.get(0)?.toInt()?.let { id -> all.firstOrNull { it.id == id } }
    var season by remember(item.id) { mutableStateOf<Int?>(null) }
    val seasons = info?.seasons?.keys?.toList().orEmpty()
    val shown = season ?: last?.season ?: seasons.firstOrNull()
    val similar = remember(state.series, item.id) { state.series.filter { it.categoryId == item.categoryId && it.id != item.id }.take(15) }
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(info) { if (info != null) { delay(60); runCatching { playFocus.requestFocus() } } }

    Box(Modifier.fillMaxSize()) {
        val bg = info?.backdrop ?: item.cover
        if (bg != null) {
            AsyncImage(model = bg, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(340.dp).alpha(0.3f))
        }
        Box(Modifier.fillMaxWidth().height(342.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Nova.Bg))))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 20.dp, top = 30.dp, bottom = 40.dp)) {
            item {
                Text(item.name, style = Nova.Title.copy(fontSize = 38.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Text(
                    listOfNotNull(
                        seasons.size.takeIf { it > 0 }?.let { if (it == 1) "1 season" else "$it seasons" },
                        item.year, item.rating?.let { "★ $it" },
                    ).joinToString("  ·  "),
                    style = Nova.Body.copy(color = Color(0xFFC8C8CC)),
                )
                Spacer(Modifier.height(8.dp))
                Text((info?.plot ?: "").ifBlank { item.plot }, style = Nova.Body.copy(color = Color(0xFFD8D8DE)), maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 640.dp))
                if (failed) Text("Couldn't load the episodes. Try again later.", style = Nova.Body.copy(color = Nova.Accent))
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val target = last ?: all.firstOrNull()
                    if (target != null) {
                        WhiteButton(
                            if (last != null) "▶  Resume  S${last.season} · E${last.number}" else "▶  Play  S${target.season} · E${target.number}",
                            Modifier.focusRequester(playFocus),
                        ) { state.playEpisode(item, target, all, state.resumeAt("e${target.id}")) }
                    }
                    TvButton(if (state.inMyList(key)) "✓" else "+", { state.toggleMyList(key) }, selected = true)
                    LikeButtons(state, key)
                    TvButton(if (state.likes[key] == 2) "♥" else "♡", { state.setLike(key, 2) }, selected = true)
                }
                Spacer(Modifier.height(22.dp))
                if (seasons.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        items(seasons) { s ->
                            SeasonTab("Season $s", info?.seasons?.get(s)?.size ?: 0, s == shown) { season = s }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
            item {
                val eps = shown?.let { info?.seasons?.get(it) }.orEmpty()
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(eps, key = { it.id }) { ep ->
                        val p = state.progress["e${ep.id}"]
                        val watched = state.watched("e${ep.id}")
                        val left = p?.takeIf { !watched && it[1] > 0 }?.let { "${((it[1] - it[0]) / 60_000).coerceAtLeast(1)} min left" }
                        WideCard(
                            title = ep.title,
                            sub = "EPISODE ${ep.number}" + (if (ep.durationSecs > 0) " · ${ep.durationSecs / 60} min" else "") + (left?.let { " · $it" } ?: ""),
                            image = ep.image ?: item.cover,
                            fraction = p?.let { if (it[1] > 0) it[0].toFloat() / it[1] else 0f } ?: 0f,
                            watched = watched,
                        ) { state.playEpisode(item, ep, all, state.resumeAt("e${ep.id}")) }
                    }
                }
            }
            if (similar.isNotEmpty()) {
                item { MediaShelfTitle("Similar titles") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(similar, key = { it.id }) { sh ->
                            Box(Modifier.width(118.dp)) { PosterCard(sh.name, sh.cover, sh.rating, null) { state.detail = Detail.SeriesDetail(sh) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeasonTab(text: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = Nova.Body.copy(fontWeight = FontWeight.SemiBold, color = if (focused) Color.Black else if (selected) Color.White else Nova.Muted))
            Text("  $count", style = Nova.Small.copy(fontSize = 11.sp, color = if (focused) Color.DarkGray else Nova.Dim))
        }
        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(2.dp).background(if (selected && !focused) Color.White else Color.Transparent))
    }
}

@Composable
private fun WhiteButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale = focusScale(focused, 1.06f)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .border(if (focused) 3.dp else 0.dp, if (focused) Nova.Accent else Color.Transparent, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) { Text(text, style = Nova.Body.copy(color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)) }
}
