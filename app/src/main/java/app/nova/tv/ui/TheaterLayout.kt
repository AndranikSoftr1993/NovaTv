package app.nova.tv.ui

import android.view.KeyEvent as AndroidKey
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nova.tv.AppState
import app.nova.tv.ChannelSort
import app.nova.tv.Detail
import app.nova.tv.Screen
import app.nova.tv.Section
import app.nova.tv.data.Channel
import app.nova.tv.data.SeriesItem
import app.nova.tv.data.VodItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Theater layout: a top bar with search, a welcome banner with "Refresh data",
 * a category sidebar beside a grid of channel cards, colored remote keys,
 * and a player with the channel list docked beside the video.
 */
@Composable
fun TheaterShell(state: AppState) {
    var grab by remember { mutableStateOf(true) }
    val select: (Section) -> Unit = { s -> grab = false; state.openSection(s) }
    Column(Modifier.fillMaxSize()) {
        TheaterTopBar(state, select)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (state.section) {
                Section.Home -> TheaterHome(state, grab)
                Section.Live, Section.Favorites, Section.Lists -> TheaterLive(state, grab)
                Section.Movies, Section.Series -> Box(Modifier.padding(start = 16.dp)) { MoviesSection(state, grab) }
                Section.Search -> Box(Modifier.padding(start = 16.dp)) { SearchSection(state, grab) }
                Section.Guide -> Box(Modifier.padding(start = 8.dp)) { GuideSection(state, grab) }
                Section.Settings -> SettingsScreen(state)
            }
        }
    }
}

// ---------------------------------------------------------------- top bar

@Composable
private fun TheaterTopBar(state: AppState, onSelect: (Section) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Nova.Surface)
            .padding(horizontal = 28.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("NOVA", style = Nova.Title.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp))
        Spacer(Modifier.weight(1f))
        val current = state.section
        TopLink("Home", current == Section.Home) { onSelect(Section.Home) }
        TopLink("Live", current == Section.Live || current == Section.Lists) { onSelect(Section.Live) }
        TopLink("Series", current == Section.Series) { onSelect(Section.Series) }
        TopLink("Movies", current == Section.Movies) { onSelect(Section.Movies) }
        TopLink("Guide", current == Section.Guide) { onSelect(Section.Guide) }
        TopLink("☆ Favorites", current == Section.Favorites) { onSelect(Section.Favorites) }
        Spacer(Modifier.weight(1f))
        SearchPill(current == Section.Search) { onSelect(Section.Search) }
        Spacer(Modifier.width(10.dp))
        IconPill("☰", current == Section.Settings) { onSelect(Section.Settings) }
    }
}

@Composable
private fun TopLink(text: String, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale = focusScale(focused, 1.08f)
    Column(
        Modifier
            .padding(horizontal = 4.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text,
            style = Nova.Body.copy(
                fontSize = 15.sp,
                color = if (focused) Color.Black else if (selected) Color.White else Color(0xFFBDBDC4),
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
            ),
        )
        Box(
            Modifier.padding(top = 4.dp).width(38.dp).height(2.dp)
                .background(if (selected && !focused) Nova.Accent else Color.Transparent)
        )
    }
}

@Composable
private fun SearchPill(selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier
            .width(220.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) Color.White else Nova.Surface2)
            .border(1.dp, if (selected && !focused) Nova.Accent else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⌕", style = Nova.Body.copy(fontSize = 16.sp, color = if (focused) Color.Black else Nova.Muted))
        Spacer(Modifier.width(8.dp))
        Text("Search", style = Nova.Body.copy(color = if (focused) Color.Black else Nova.Muted))
    }
}

@Composable
private fun IconPill(text: String, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) Color.White else if (selected) Nova.Surface2 else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Nova.Title.copy(fontSize = 20.sp, color = if (focused) Color.Black else Color.White)) }
}

/** A filled button in the accent color (e.g. "Refresh data"). */
@Composable
fun AccentButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale = focusScale(focused, 1.06f)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
            .padding(if (focused) 3.dp else 0.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Nova.Accent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) { Text(text, style = Nova.Body.copy(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)) }
}

/** A white (primary) or grey (secondary) square-ish button. */
@Composable
fun BlockButton(text: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale = focusScale(focused, 1.06f)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .border(if (focused) 2.dp else 0.dp, if (focused) Nova.Accent else Color.Transparent, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .background(if (primary || focused) Color.White else Nova.Surface2)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(text, style = Nova.Body.copy(color = if (primary || focused) Color.Black else Color.White, fontWeight = FontWeight.Bold))
    }
}

// ---------------------------------------------------------------- home

@Composable
private fun TheaterHome(state: AppState, grab: Boolean) {
    LaunchedEffect(Unit) { state.loadMedia() }
    val refreshFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (grab) { delay(60); runCatching { refreshFocus.requestFocus() } } }

    fun rating(r: String?) = r?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
    val popularMovies = remember(state.vod) { state.vod.sortedByDescending { rating(it.rating) }.take(30) }
    val popularShows = remember(state.series) { state.series.sortedByDescending { rating(it.rating) }.take(30) }
    val recent = remember(state.vod) { state.vod.take(30) }
    val continueMovies = remember(state.progress.toMap(), state.vod) {
        val byId = state.vod.associateBy { it.id }
        state.progress.entries.filter { it.key.startsWith("m") && !state.watched(it.key) }
            .sortedByDescending { it.value[2] }
            .mapNotNull { e -> e.key.drop(1).toIntOrNull()?.let { byId[it] } }
            .take(20)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .background(Brush.radialGradient(listOf(Nova.Hero, Nova.Bg), center = Offset(1100f, 300f), radius = 900f))
            ) {
                // Decorative ring with a play mark, like a projector light.
                Canvas(Modifier.fillMaxSize()) {
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    for (i in 1..4) {
                        drawCircle(Nova.Accent.copy(alpha = 0.10f / i), radius = size.height * (0.18f + i * 0.12f), center = c, style = Stroke(width = 2f))
                    }
                    drawCircle(Nova.Accent.copy(alpha = 0.35f), radius = size.height * 0.30f, center = c, style = Stroke(width = 3f))
                    val p = Path().apply {
                        moveTo(c.x - 22f, c.y - 30f); lineTo(c.x + 30f, c.y); lineTo(c.x - 22f, c.y + 30f); close()
                    }
                    drawPath(p, Color.White.copy(alpha = 0.12f))
                }
                Column(Modifier.align(Alignment.BottomStart).padding(start = 28.dp, bottom = 26.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).border(2.dp, Color.White, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) { TvGlyph(Nova.Accent) }
                        Spacer(Modifier.width(16.dp))
                        Text(
                            "Welcome to Nova" + (state.profile?.name?.takeIf { it != "Me" }?.let { ", $it" } ?: ""),
                            style = Nova.Title.copy(fontSize = 32.sp, fontWeight = FontWeight.ExtraBold),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Your IPTV, beautifully organized: ${state.channels.size} channels" +
                            (if (state.mediaLoaded) ", ${state.vod.size} movies and ${state.series.size} series." else "."),
                        style = Nova.Body.copy(color = Color(0xFFD0D0D6), fontSize = 15.sp),
                    )
                    Spacer(Modifier.height(16.dp))
                    AccentButton("⟳  Refresh data", Modifier.focusRequester(refreshFocus)) {
                        state.mediaLoaded = false
                        state.screen = Screen.Loading
                    }
                }
            }
        }
        if (continueMovies.isNotEmpty()) item { PosterShelf(state, "Continue watching", continueMovies.map { Either(it, null) }) }
        item {
            when {
                state.mediaLoading && popularMovies.isEmpty() -> ShelfHeading("Loading movies and series…")
                popularMovies.isNotEmpty() -> PosterShelf(state, "Popular Movies", popularMovies.map { Either(it, null) })
            }
        }
        if (popularShows.isNotEmpty()) item { PosterShelf(state, "Popular TV Shows", popularShows.map { Either(null, it) }) }
        if (recent.isNotEmpty()) item { PosterShelf(state, "Recently Added", recent.map { Either(it, null) }) }
    }
}

private class Either(val movie: VodItem?, val show: SeriesItem?)

@Composable
private fun ShelfHeading(text: String) {
    Text(text, style = Nova.Title.copy(fontSize = 18.sp), modifier = Modifier.padding(start = 28.dp, top = 22.dp, bottom = 12.dp))
}

@Composable
private fun PosterShelf(state: AppState, title: String, items: List<Either>) {
    ShelfHeading(title)
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 28.dp, end = 28.dp),
    ) {
        items(items.size) { i ->
            val e = items[i]
            Box(Modifier.width(124.dp)) {
                val m = e.movie
                val sh = e.show
                if (m != null) {
                    val p = state.progress["m${m.id}"]
                    PosterCard(m.name, m.poster, m.rating, p?.let { if (it[1] > 0) (it[0].toFloat() / it[1]).coerceIn(0f, 1f) else null }) {
                        state.openSection(Section.Movies); state.detail = Detail.MovieDetail(m)
                    }
                } else if (sh != null) {
                    PosterCard(sh.name, sh.cover, sh.rating, null) {
                        state.openSection(Section.Series); state.detail = Detail.SeriesDetail(sh)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- live

@Composable
private fun TheaterLive(state: AppState, grab: Boolean) {
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val sideState = rememberLazyListState()
    val cat = state.theaterCategory
    val counts = remember(state.channels) { state.channels.groupingBy { it.categoryId }.eachCount() }
    val visible: List<Channel> = remember(cat, state.channels, state.favorites.toList(), state.channelSort) {
        val base = when (cat) {
            null -> state.channels
            AppState.FAVORITES_KEY -> state.channelsOfList(-2)
            else -> state.channels.filter { it.categoryId == cat }
        }
        state.sorted(base)
    }
    val title = when (cat) {
        null -> "All"
        AppState.FAVORITES_KEY -> "Favorites"
        else -> state.categories.firstOrNull { it.id == cat }?.name ?: "Channels"
    }
    var gridHasFocus by remember { mutableStateOf(false) }
    val sideFocus = remember { FocusRequester() }
    val gridFocus = remember { FocusRequester() }
    val restoreId = remember(cat) { state.focusedStreamId?.takeIf { id -> visible.any { it.streamId == id } } ?: visible.firstOrNull()?.streamId }

    LaunchedEffect(Unit) {
        val idx = visible.indexOfFirst { it.streamId == restoreId }
        if (idx > 0) gridState.scrollToItem(idx)
        if (grab) { delay(80); runCatching { gridFocus.requestFocus() } }
    }
    // Back from the channel grid goes to the categories first.
    BackHandler(enabled = gridHasFocus) { runCatching { sideFocus.requestFocus() } }

    fun cycleSort() {
        state.channelSort = ChannelSort.entries[(state.channelSort.ordinal + 1) % ChannelSort.entries.size]
        scope.launch { gridState.scrollToItem(0) }
    }
    fun page(dir: Int) {
        val step = gridState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(6)
        scope.launch { gridState.scrollToItem((gridState.firstVisibleItemIndex + dir * step).coerceIn(0, (visible.size - 1).coerceAtLeast(0))) }
    }

    Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 16.dp, top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TvGlyph(Color.White)
            Spacer(Modifier.width(10.dp))
            Text("Live TV", style = Nova.Title.copy(fontSize = 24.sp))
        }
        Text("Browse the live channels from your own IPTV subscription.", style = Nova.Small.copy(fontSize = 13.sp))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BlockButton("Browse Channels", primary = true) { runCatching { gridFocus.requestFocus() } }
            BlockButton("Account", primary = false) { state.openSection(Section.Settings) }
        }
        Spacer(Modifier.height(10.dp))

        Row(Modifier.weight(1f).fillMaxWidth()) {
            // ----- categories -----
            LazyColumn(
                state = sideState,
                modifier = Modifier.width(210.dp).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(Nova.Surface),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item {
                    SideCategory("Favorites", state.favorites.size, cat == AppState.FAVORITES_KEY, bold = true,
                        modifier = if (cat == AppState.FAVORITES_KEY) Modifier.focusRequester(sideFocus) else Modifier) {
                        state.theaterCategory = AppState.FAVORITES_KEY; scope.launch { gridState.scrollToItem(0) }
                    }
                }
                item {
                    SideCategory("All", state.channels.size, cat == null, bold = true,
                        modifier = if (cat == null) Modifier.focusRequester(sideFocus) else Modifier) {
                        state.theaterCategory = null; scope.launch { gridState.scrollToItem(0) }
                    }
                }
                items(state.categories, key = { it.id }) { c ->
                    SideCategory(c.name, counts[c.id] ?: 0, cat == c.id,
                        modifier = if (cat == c.id) Modifier.focusRequester(sideFocus) else Modifier) {
                        state.theaterCategory = c.id; scope.launch { gridState.scrollToItem(0) }
                    }
                }
            }
            Spacer(Modifier.width(14.dp))

            // ----- channel cards -----
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = Nova.Title.copy(fontSize = 18.sp))
                    Text("  ${visible.size}", style = Nova.Body.copy(color = Nova.Muted))
                    Spacer(Modifier.weight(1f))
                    BlockButton("Sort: ${state.channelSort.label}", primary = false) { cycleSort() }
                }
                Spacer(Modifier.height(8.dp))
                if (visible.isEmpty()) {
                    Text(
                        if (cat == AppState.FAVORITES_KEY) "No favorites yet. Press the red button (or hold OK) on a channel."
                        else "No channels here.",
                        style = Nova.Body.copy(color = Nova.Muted),
                    )
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(116.dp),
                        modifier = Modifier.weight(1f).onFocusChanged { gridHasFocus = it.hasFocus },
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(4.dp, 4.dp, 4.dp, 30.dp),
                    ) {
                        itemsIndexed(visible, key = { _, c -> c.streamId }) { i, ch ->
                            TheaterCard(
                                state, ch,
                                modifier = if (ch.streamId == restoreId) Modifier.focusRequester(gridFocus) else Modifier,
                                onPlay = { state.focusedStreamId = ch.streamId; state.play(visible, i) },
                                onKey = { code ->
                                    when (code) {
                                        AndroidKey.KEYCODE_PROG_RED -> { state.toggleFavorite(ch.streamId); true }
                                        AndroidKey.KEYCODE_PROG_GREEN -> {
                                            state.guideCategoryId = ch.categoryId; state.openSection(Section.Guide); true
                                        }
                                        AndroidKey.KEYCODE_PROG_YELLOW -> { cycleSort(); true }
                                        AndroidKey.KEYCODE_CHANNEL_UP, AndroidKey.KEYCODE_PAGE_UP -> { page(-1); true }
                                        AndroidKey.KEYCODE_CHANNEL_DOWN, AndroidKey.KEYCODE_PAGE_DOWN -> { page(+1); true }
                                        else -> false
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // ----- A–Z jump -----
            if (visible.size > 30) {
                Spacer(Modifier.width(8.dp))
                LazyColumn(
                    Modifier.width(26.dp).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(Nova.Surface),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(LETTERS) { letter ->
                        LetterKey(letter) {
                            val idx = visible.indexOfFirst {
                                val c = it.name.trimStart().firstOrNull()?.uppercaseChar() ?: '#'
                                if (letter == "#") !c.isLetter() else c == letter[0]
                            }
                            if (idx >= 0) scope.launch { gridState.scrollToItem(idx) }
                        }
                    }
                }
            }
        }

        // ----- remote hints -----
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(224.dp))
            ColorHint(Color(0xFFE5484D), "Favorite")
            ColorHint(Color(0xFF30A46C), "Catch-up")
            ColorHint(Color(0xFFFFC53D), "Sort")
            KeyHint("CH", "Page")
            KeyHint("Back", "Categories")
        }
    }
}

private val LETTERS = listOf("#") + ('A'..'Z').map { it.toString() }

@Composable
private fun SideCategory(name: String, count: Int, selected: Boolean, bold: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    focused -> Color.White
                    selected -> Nova.Accent
                    else -> Color.Transparent
                }
            )
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            style = Nova.Body.copy(
                color = if (focused) Color.Black else if (selected || bold) Color.White else Color(0xFFC8C8CC),
                fontWeight = if (bold || selected) FontWeight.Bold else FontWeight.Normal,
            ),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(if (focused) Color(0x22000000) else Color(0x33FFFFFF))
                .padding(horizontal = 7.dp, vertical = 1.dp)
        ) { Text("$count", style = Nova.Small.copy(fontSize = 11.sp, color = if (focused) Color.Black else Color.White)) }
    }
}

@Composable
private fun TheaterCard(state: AppState, ch: Channel, modifier: Modifier, onPlay: () -> Unit, onKey: (Int) -> Boolean) {
    var focused by remember { mutableStateOf(false) }
    val scale = focusScale(focused, 1.07f)
    val badge = state.streamInfo[ch.streamId]
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(10.dp))
            .background(Nova.Surface2)
            .border(2.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
            .onPreviewKeyEvent { e -> e.type == KeyEventType.KeyDown && onKey(e.nativeKeyEvent.keyCode) }
            .okPress(ch.streamId, { f -> focused = f; if (f) state.focusedStreamId = ch.streamId }, onPlay) { state.toggleFavorite(ch.streamId) }
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.45f).background(Color(0xFF26262B))) {
            Logo(ch, Modifier.fillMaxSize().padding(10.dp))
            Box(
                Modifier.padding(5.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) { Text("${ch.number}", style = Nova.Small.copy(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)) }
            if (state.isFavorite(ch.streamId)) {
                Text("★", style = Nova.Small.copy(color = Nova.Star), modifier = Modifier.align(Alignment.TopEnd).padding(5.dp))
            }
            if (ch.tvArchive) {
                Box(Modifier.align(Alignment.BottomEnd).padding(5.dp).size(8.dp).clip(CircleShape).background(Color(0xFF30A46C)))
            }
        }
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(
                ch.name,
                style = Nova.Body.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(badge ?: " ", style = Nova.Small.copy(fontSize = 10.sp), maxLines = 1)
        }
    }
}

@Composable
private fun LetterKey(letter: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier.fillMaxWidth().height(19.dp)
            .background(if (focused) Color.White else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(letter, style = Nova.Small.copy(fontSize = 10.sp, color = if (focused) Color.Black else Nova.Muted)) }
}

@Composable
fun ColorHint(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text("  $label", style = Nova.Small)
        Spacer(Modifier.width(16.dp))
    }
}
