package app.nova.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nova.tv.AppState
import app.nova.tv.Section
import app.nova.tv.data.Channel
import app.nova.tv.data.Programme
import app.nova.tv.data.SeriesItem
import app.nova.tv.data.VodItem
import app.nova.tv.Detail
import app.nova.tv.MediaTab
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/**
 * The main app frame. The menu depends on the chosen layout:
 * Classic = slim icon rail, Compact = rail with labels, Cinema = menu across the top.
 */
@Composable
fun MainShell(state: AppState) {
    // Focus jumps into the page only when the shell first appears (app start,
    // or Back from the player). Moving around the menu leaves focus in the menu.
    var grabFocus by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { state.loadStreamInfo() }

    BackHandler(enabled = state.section != Section.Home) {
        grabFocus = false
        state.openSection(Section.Home)
    }

    val items = navItems(state)
    val select: (Section) -> Unit = { s -> grabFocus = false; state.openSection(s) }
    val page: @Composable () -> Unit = {
        when (state.section) {
            Section.Home -> HomeSection(state, grabFocus)
            Section.Search -> SearchSection(state, grabFocus)
            Section.Live, Section.Favorites -> ChannelListSection(state, grabFocus)
            Section.Guide -> GuideSection(state, grabFocus)
            Section.Movies, Section.Series -> MoviesSection(state, grabFocus)
            Section.Lists -> ChannelListSection(state, grabFocus)
            Section.Settings -> SettingsScreen(state)
        }
    }

    if (Nova.style == UiStyle.Theater) { TheaterShell(state); return }
    if (Nova.style == UiStyle.Studio) { StudioShell(state); return }

    if (Nova.style == UiStyle.Cinema) {
        Column(Modifier.fillMaxSize()) {
            TopNav(state, items, state.section, select)
            Box(Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp)) { page() }
        }
    } else {
        Row(Modifier.fillMaxSize()) {
            NavRail(state, items, state.section, labels = Nova.style == UiStyle.Compact, onSelect = select)
            Box(Modifier.weight(1f).fillMaxHeight()) { page() }
        }
    }
}

// ---------------------------------------------------------------- menu

private class NavItem(val section: Section, val label: String, val icon: @Composable (Color, Boolean) -> Unit)

private fun navItems(state: AppState): List<NavItem> = listOf(
    NavItem(Section.Home, "Home") { tint, sel -> Icon(if (sel) Icons.Filled.Home else Icons.Outlined.Home, null, tint = tint) },
    NavItem(Section.Search, "Search") { tint, sel -> Icon(if (sel) Icons.Filled.Search else Icons.Outlined.Search, null, tint = tint) },
    NavItem(Section.Live, "Live TV") { tint, _ -> TvGlyph(tint) },
    NavItem(Section.Guide, "TV guide") { tint, _ -> GuideGlyph(tint) },
    NavItem(Section.Movies, "Movies & Series") { tint, _ -> FilmGlyph(tint) },
    NavItem(Section.Favorites, "Favorites") { tint, _ -> Icon(Icons.Filled.Star, null, tint = tint) },
)

@Composable
private fun NavRail(state: AppState, items: List<NavItem>, current: Section, labels: Boolean, onSelect: (Section) -> Unit) {
    Column(
        Modifier
            .width(if (labels) 196.dp else 72.dp)
            .fillMaxHeight()
            .background(if (labels) Nova.Surface else Color.Transparent)
            .padding(vertical = 28.dp, horizontal = if (labels) 12.dp else 0.dp),
        horizontalAlignment = if (labels) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        if (labels) {
            Text("Nova", style = Nova.Title.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold), modifier = Modifier.padding(start = 10.dp))
            Spacer(Modifier.height(22.dp))
        } else {
            Spacer(Modifier.weight(1f))
        }
        items.forEachIndexed { i, item ->
            if (i == 2) {
                Box(
                    Modifier.padding(vertical = 8.dp, horizontal = if (labels) 10.dp else 0.dp)
                        .width(if (labels) 150.dp else 22.dp).height(1.dp).background(Nova.Line)
                )
            }
            RailItem(current == item.section, item.label, labels, { onSelect(item.section) }, icon = item.icon)
        }
        Spacer(Modifier.weight(1.4f))
        val p = state.profile
        RailItem(current == Section.Settings, p?.name ?: "Settings", labels, { onSelect(Section.Settings) }, circle = !labels) { tint, sel ->
            if (p != null && !sel) Avatar(p, if (labels) 24.dp else 30.dp)
            else Icon(if (sel) Icons.Filled.Person else Icons.Outlined.Person, null, tint = tint)
        }
    }
}

@Composable
private fun RailItem(
    selected: Boolean,
    label: String,
    showLabel: Boolean,
    onClick: () -> Unit,
    circle: Boolean = false,
    icon: @Composable (tint: Color, selected: Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val tint = when {
        focused -> Color.Black
        selected -> Color.White
        else -> Nova.Dim
    }
    val scale = focusScale(focused, 1.08f)
    if (showLabel) {
        Row(
            Modifier
                .padding(vertical = 2.dp)
                .fillMaxWidth()
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(12.dp))
                .background(
                    when {
                        focused -> Color.White
                        selected -> Nova.Surface2
                        else -> Color.Transparent
                    }
                )
                .clickable(interactionSource = source, indication = null, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { icon(tint, selected) }
            Spacer(Modifier.width(12.dp))
            Text(
                label,
                style = Nova.Body.copy(
                    color = if (focused) Color.Black else if (selected) Color.White else Nova.Muted,
                    fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal,
                ),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (selected && !focused) {
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(6.dp).clip(CircleShape).background(Nova.Accent))
            }
        }
    } else {
        Box(
            Modifier
                .padding(vertical = 4.dp)
                .size(42.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape)
                .background(
                    when {
                        focused -> Color.White
                        circle -> Nova.Surface2
                        else -> Color.Transparent
                    }
                )
                .clickable(interactionSource = source, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { icon(tint, selected) }
            if (selected && !focused && !circle) {
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp).clip(CircleShape).background(Nova.Accent))
            }
        }
    }
}

/** Cinema layout: the menu runs across the top. */
@Composable
private fun TopNav(state: AppState, items: List<NavItem>, current: Section, onSelect: (Section) -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }
    Row(
        Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 22.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Nova", style = Nova.Title.copy(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold))
        Box(Modifier.padding(start = 3.dp).size(7.dp).clip(CircleShape).background(Nova.Accent))
        Spacer(Modifier.width(28.dp))
        items.forEach { item ->
            TopNavItem(item.label, current == item.section) { onSelect(item.section) }
        }
        Spacer(Modifier.weight(1f))
        Text(fmtTime(now), style = Nova.Body.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium))
        Spacer(Modifier.width(14.dp))
        val p = state.profile
        val source = remember { MutableInteractionSource() }
        val focused by source.collectIsFocusedAsState()
        Box(
            Modifier
                .graphicsLayer { val sc = if (focused) 1.12f else 1f; scaleX = sc; scaleY = sc }
                .clickable(interactionSource = source, indication = null) { onSelect(Section.Settings) },
        ) {
            if (p != null) Avatar(p, 38.dp, focused) else Icon(Icons.Filled.Person, "Settings", tint = Color.White)
        }
    }
}

@Composable
private fun TopNavItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale = focusScale(focused, 1.08f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(50))
                .background(if (focused) Color.White else Color.Transparent)
                .clickable(interactionSource = source, indication = null, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        ) {
            Text(
                label,
                style = Nova.Body.copy(
                    fontSize = 15.sp,
                    color = if (focused) Color.Black else if (selected) Color.White else Nova.Muted,
                    fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                ),
            )
        }
        Box(
            Modifier.padding(top = 3.dp).width(18.dp).height(3.dp).clip(RoundedCornerShape(2.dp))
                .background(if (selected) Nova.Accent else Color.Transparent)
        )
    }
}

/** Small TV-screen icon for "Live TV" (not in the core icon set). */
@Composable
internal fun TvGlyph(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.05f, h * 0.12f),
            size = Size(w * 0.9f, h * 0.62f),
            cornerRadius = CornerRadius(w * 0.12f),
            style = Stroke(width = w * 0.1f),
        )
        drawLine(tint, Offset(w * 0.32f, h * 0.9f), Offset(w * 0.68f, h * 0.9f), strokeWidth = w * 0.1f, cap = StrokeCap.Round)
    }
}

@Composable
internal fun GuideGlyph(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.1f
        for (row in 0..2) {
            val y = h * (0.2f + row * 0.3f)
            drawLine(tint, Offset(w * 0.05f, y), Offset(w * 0.3f, y), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.45f, y), Offset(w * 0.95f, y), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

@Composable
internal fun FilmGlyph(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint, topLeft = Offset(w * 0.12f, h * 0.08f), size = Size(w * 0.76f, h * 0.84f),
            cornerRadius = CornerRadius(w * 0.1f), style = Stroke(width = w * 0.1f),
        )
        drawLine(tint, Offset(w * 0.12f, h * 0.5f), Offset(w * 0.88f, h * 0.5f), strokeWidth = w * 0.08f)
        drawLine(tint, Offset(w * 0.35f, h * 0.08f), Offset(w * 0.35f, h * 0.92f), strokeWidth = w * 0.08f)
        drawLine(tint, Offset(w * 0.65f, h * 0.08f), Offset(w * 0.65f, h * 0.92f), strokeWidth = w * 0.08f)
    }
}

// ---------------------------------------------------------------- home page

@Composable
internal fun HomeSection(state: AppState, grabFocus: Boolean) {
    val byId = remember(state.channels) { state.channels.associateBy { it.streamId } }
    val favs = state.favorites.toList().mapNotNull { byId[it] }
    val recent = state.recents.toList().mapNotNull { byId[it] }
    val featured = recent.firstOrNull() ?: favs.firstOrNull() ?: state.channels.firstOrNull()

    // Movies and series in progress, newest first.
    val hasProgress = state.progress.keys.any { it.startsWith("m") || it.startsWith("s") }
    LaunchedEffect(hasProgress) { if (hasProgress) state.loadMedia() }
    val keepWatching: List<Pair<String, Any>> = remember(state.progress.toMap(), state.vod, state.series) {
        val movies = state.vod.associateBy { it.id }
        val shows = state.series.associateBy { it.id }
        state.progress.entries
            .filter { it.key.startsWith("m") || it.key.startsWith("s") }
            .filter { !(it.key.startsWith("m") && state.watched(it.key)) }
            .sortedByDescending { it.value[2] }
            .mapNotNull { (k, _) ->
                val id = k.drop(1).toIntOrNull() ?: return@mapNotNull null
                if (k[0] == 'm') movies[id]?.let { k to (it as Any) } else shows[id]?.let { k to (it as Any) }
            }
            .take(20)
    }

    val watchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (grabFocus) { delay(50); runCatching { watchFocus.requestFocus() } }
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            if (featured != null) {
                Hero(state, featured, now, watchFocus) { playChannel(state, featured, recent, favs) }
            }
        }
        item {
            ShelfTitle("Your favorites")
            if (favs.isEmpty()) {
                Text(
                    "Hold OK on any channel in Live TV and it shows up here.",
                    style = Nova.Body.copy(color = Nova.Muted),
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp),
                )
            } else {
                Shelf(favs, star = true) { i -> state.play(favs, i) }
            }
        }
        if (recent.isNotEmpty()) {
            item {
                ShelfTitle("Recently watched")
                Shelf(recent, live = true) { i -> state.play(recent, i) }
            }
        }
        if (keepWatching.isNotEmpty()) {
            item {
                ShelfTitle("Keep watching")
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 48.dp),
                ) {
                    items(keepWatching, key = { it.first }) { (k, v) ->
                        Box(Modifier.width(110.dp)) {
                            when (v) {
                                is VodItem -> PosterCard(v.name, v.poster, null, state.progress[k]?.let { p ->
                                    if (p[1] > 0) (p[0].toFloat() / p[1]).coerceIn(0f, 1f) else null
                                }) { state.openSection(Section.Movies); state.detail = Detail.MovieDetail(v) }
                                is SeriesItem -> PosterCard(v.name, v.cover, null, null) {
                                    state.openSection(Section.Movies); state.detail = Detail.SeriesDetail(v)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun playChannel(state: AppState, ch: Channel, recent: List<Channel>, favs: List<Channel>) {
    when {
        favs.any { it.streamId == ch.streamId } -> state.play(favs, favs.indexOfFirst { it.streamId == ch.streamId })
        recent.any { it.streamId == ch.streamId } -> state.play(recent, recent.indexOfFirst { it.streamId == ch.streamId })
        else -> state.play(state.channels, state.channels.indexOfFirst { it.streamId == ch.streamId })
    }
}

@Composable
private fun Hero(
    state: AppState,
    channel: Channel,
    now: Long,
    watchFocus: FocusRequester,
    onWatch: () -> Unit,
) {
    var epg by remember(channel.streamId) { mutableStateOf<List<Programme>>(emptyList()) }
    LaunchedEffect(channel.streamId) { epg = state.epg(channel.streamId) }
    val current = epg.firstOrNull { it.startMs <= now && it.endMs > now }
    val category = state.categories.firstOrNull { it.id == channel.categoryId }?.name

    Box(
        Modifier
            .fillMaxWidth()
            .height(if (Nova.style == UiStyle.Cinema) 340.dp else 300.dp)
            .background(
                Brush.radialGradient(
                    colors = listOf(Nova.Hero, androidx.compose.ui.graphics.lerp(Nova.Bg, Nova.Hero, 0.4f), Nova.Bg),
                    center = Offset(1400f, 0f),
                    radius = 1300f,
                )
            )
    ) {
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 48.dp, top = 28.dp)) {
            Column(Modifier.weight(1f).padding(top = 64.dp)) {
                Text(
                    channel.name,
                    style = Nova.Title.copy(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    listOfNotNull(current?.title, category).joinToString(" · ").ifEmpty { "Live" },
                    style = Nova.Body.copy(color = Color(0xFFC8C8CC), fontSize = 15.sp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(20.dp))
                WatchButton(Modifier.focusRequester(watchFocus), onWatch)
            }
            Box(Modifier.width(260.dp).padding(top = 60.dp).height(120.dp), contentAlignment = Alignment.Center) {
                if (channel.logo != null) {
                    AsyncImage(
                        model = channel.logo,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchButton(modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        modifier
            .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(50))
            .padding(if (focused) 4.dp else 0.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp),
    ) {
        Text("▶  Watch", style = Nova.Body.copy(color = Color.Black, fontWeight = FontWeight.SemiBold, fontSize = 16.sp))
    }
}

@Composable
private fun ShelfTitle(text: String) {
    Text(
        text,
        style = Nova.Title.copy(fontSize = 18.sp),
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 10.dp),
    )
}

@Composable
private fun Shelf(list: List<Channel>, star: Boolean = false, live: Boolean = false, onPlay: (Int) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 48.dp),
    ) {
        itemsIndexed(list, key = { _, c -> c.streamId }) { i, ch ->
            ChannelCard(ch, star, live) { onPlay(i) }
        }
    }
}

@Composable
private fun ChannelCard(channel: Channel, star: Boolean, live: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val cardW: Dp = 156.dp
    Column(Modifier.width(cardW)) {
        Box(
            Modifier
                .width(cardW).height(88.dp)
                .border(if (focused) 2.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(12.dp))
                .clickable(interactionSource = source, indication = null, onClick = onClick)
        ) {
            Logo(channel, Modifier.fillMaxSize().padding(if (focused) 3.dp else 0.dp))
            if (star) {
                Text("★", style = Nova.Small.copy(color = Nova.Star, fontSize = 13.sp),
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp))
            }
            if (live) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(6.dp)
                        .clip(RoundedCornerShape(4.dp)).background(Nova.Accent)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) { Text("LIVE", style = Nova.Small.copy(color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            channel.name,
            style = Nova.Body.copy(color = if (focused) Color.White else Color(0xFFC8C8CC), fontWeight = FontWeight.Medium),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------- search page

@Composable
internal fun SearchSection(state: AppState, grabFocus: Boolean) {
    val listState = rememberLazyListState()
    val q = state.searchQuery.trim()
    val results = remember(q, state.channels) {
        if (q.isEmpty()) emptyList()
        else state.channels.asSequence().filter { it.name.contains(q, ignoreCase = true) }.take(300).toList()
    }
    val byId = remember(state.channels) { state.channels.associateBy { it.streamId } }
    var kind by remember { mutableStateOf(MediaTab.MyList) } // MyList here means "Channels"
    LaunchedEffect(q.isNotEmpty()) { if (q.isNotEmpty()) state.loadMedia() }
    val movieHits = remember(q, state.vod) {
        if (q.isEmpty()) emptyList() else state.vod.asSequence().filter { it.name.contains(q, ignoreCase = true) }.take(200).toList()
    }
    val seriesHits = remember(q, state.series) {
        if (q.isEmpty()) emptyList() else state.series.asSequence().filter { it.name.contains(q, ignoreCase = true) }.take(200).toList()
    }
    val restoreId = remember { state.focusedStreamId?.takeIf { id -> results.any { it.streamId == id } } }
    val restore = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (grabFocus && restoreId != null) {
            val idx = results.indexOfFirst { it.streamId == restoreId }
            listState.scrollToItem((idx - 3).coerceAtLeast(0))
            delay(50)
            runCatching { restore.requestFocus() }
        }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 48.dp, top = 28.dp)) {
        Text("Search", style = Nova.Title.copy(fontSize = 24.sp))
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { state.searchQuery = it },
            modifier = Modifier.width(520.dp),
            singleLine = true,
            placeholder = { Text("Channel name", color = Nova.Dim) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.White,
                unfocusedBorderColor = Nova.Line,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = Color.White,
            ),
        )
        Spacer(Modifier.height(10.dp))
        if (q.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TvButton("Channels  ${results.size}", { kind = MediaTab.MyList }, selected = kind == MediaTab.MyList)
                TvButton("Movies  ${movieHits.size}", { kind = MediaTab.Movies }, selected = kind == MediaTab.Movies)
                TvButton("Series  ${seriesHits.size}", { kind = MediaTab.Series }, selected = kind == MediaTab.Series)
            }
            Spacer(Modifier.height(10.dp))
        }
        if (q.isNotEmpty() && kind != MediaTab.MyList) {
            val tiles: List<Triple<String, String?, () -> Unit>> = if (kind == MediaTab.Movies) {
                movieHits.map { m -> Triple(m.name, m.poster, { state.openSection(Section.Movies); state.detail = Detail.MovieDetail(m) }) }
            } else {
                seriesHits.map { m -> Triple(m.name, m.cover, { state.openSection(Section.Movies); state.detail = Detail.SeriesDetail(m) }) }
            }
            if (tiles.isEmpty()) {
                Text(if (state.mediaLoading) "Searching movies and series…" else "Nothing matches \"$q\".", style = Nova.Body.copy(color = Nova.Muted))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(110.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 60.dp, start = 4.dp, end = 4.dp, top = 4.dp),
                ) {
                    items(tiles.size) { i -> val t = tiles[i]; PosterCard(t.first, t.second, null, null, t.third) }
                }
            }
        } else Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.58f).fillMaxHeight()) {
                when {
                    q.isEmpty() -> Text("Press OK on the box above to type. Searches channels, movies and series.", style = Nova.Body.copy(color = Nova.Muted))
                    results.isEmpty() -> Text("No channels match \"$q\".", style = Nova.Body.copy(color = Nova.Muted))
                    else -> LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        contentPadding = PaddingValues(bottom = 120.dp),
                    ) {
                        itemsIndexed(results, key = { _, c -> c.streamId }) { index, ch ->
                            ChannelRow(
                                channel = ch,
                                favorite = state.isFavorite(ch.streamId),
                                modifier = if (ch.streamId == restoreId) Modifier.focusRequester(restore) else Modifier,
                                onFocused = { state.focusedStreamId = ch.streamId },
                                onClick = { state.focusedStreamId = ch.streamId; state.play(results, index) },
                                onLongPress = { state.toggleFavorite(ch.streamId) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(28.dp))
            Box(Modifier.weight(0.42f).fillMaxHeight()) {
                val focused = state.focusedStreamId?.let { byId[it] }?.takeIf { f -> results.any { it.streamId == f.streamId } }
                if (focused != null) PreviewPanel(state, focused, now)
            }
        }
    }
}
