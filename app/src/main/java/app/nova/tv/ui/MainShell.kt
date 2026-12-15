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
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/**
 * The main app frame: a slim menu on the left (Home, Search, Live TV,
 * Favorites, Settings) and the selected page on the right.
 */
@Composable
fun MainShell(state: AppState) {
    // Focus jumps into the page only when the shell first appears (app start,
    // or Back from the player). Moving around the menu leaves focus in the menu.
    var grabFocus by remember { mutableStateOf(true) }

    BackHandler(enabled = state.section != Section.Home) {
        grabFocus = false
        state.openSection(Section.Home)
    }

    Row(Modifier.fillMaxSize()) {
        NavRail(state.section) { s ->
            grabFocus = false
            state.openSection(s)
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            when (state.section) {
                Section.Home -> HomeSection(state, grabFocus)
                Section.Search -> SearchSection(state, grabFocus)
                Section.Live, Section.Favorites -> ChannelListSection(state, grabFocus)
                Section.Settings -> SettingsScreen(state)
            }
        }
    }
}

// ---------------------------------------------------------------- menu

@Composable
private fun NavRail(current: Section, onSelect: (Section) -> Unit) {
    Column(
        Modifier.width(72.dp).fillMaxHeight().padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        RailItem(current == Section.Home, { onSelect(Section.Home) }) { tint, sel ->
            Icon(if (sel) Icons.Filled.Home else Icons.Outlined.Home, "Home", tint = tint)
        }
        RailItem(current == Section.Search, { onSelect(Section.Search) }) { tint, sel ->
            Icon(if (sel) Icons.Filled.Search else Icons.Outlined.Search, "Search", tint = tint)
        }
        Box(Modifier.padding(vertical = 8.dp).width(22.dp).height(1.dp).background(Nova.Line))
        RailItem(current == Section.Live, { onSelect(Section.Live) }) { tint, _ ->
            TvGlyph(tint)
        }
        RailItem(current == Section.Favorites, { onSelect(Section.Favorites) }) { tint, _ ->
            Icon(Icons.Filled.Star, "Favorites", tint = tint)
        }
        Spacer(Modifier.weight(1.4f))
        RailItem(current == Section.Settings, { onSelect(Section.Settings) }, circle = true) { tint, sel ->
            Icon(if (sel) Icons.Filled.Person else Icons.Outlined.Person, "Settings", tint = tint)
        }
    }
}

@Composable
private fun RailItem(
    selected: Boolean,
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
    Box(
        Modifier
            .padding(vertical = 4.dp)
            .size(42.dp)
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
    }
}

/** Small TV-screen icon for "Live TV" (not in the core icon set). */
@Composable
private fun TvGlyph(tint: Color) {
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

// ---------------------------------------------------------------- home page

@Composable
private fun HomeSection(state: AppState, grabFocus: Boolean) {
    val byId = remember(state.channels) { state.channels.associateBy { it.streamId } }
    val favs = state.favorites.toList().mapNotNull { byId[it] }
    val recent = state.recents.toList().mapNotNull { byId[it] }
    val featured = recent.firstOrNull() ?: favs.firstOrNull() ?: state.channels.firstOrNull()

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
                ShelfTitle("Continue watching")
                Shelf(recent, live = true) { i -> state.play(recent, i) }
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
            .height(300.dp)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF4A1518), Color(0xFF1C0A0C), Color.Black),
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
private fun SearchSection(state: AppState, grabFocus: Boolean) {
    val listState = rememberLazyListState()
    val q = state.searchQuery.trim()
    val results = remember(q, state.channels) {
        if (q.isEmpty()) emptyList()
        else state.channels.asSequence().filter { it.name.contains(q, ignoreCase = true) }.take(300).toList()
    }
    val byId = remember(state.channels) { state.channels.associateBy { it.streamId } }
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
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.58f).fillMaxHeight()) {
                when {
                    q.isEmpty() -> Text("Press OK on the box above to type.", style = Nova.Body.copy(color = Nova.Muted))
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
