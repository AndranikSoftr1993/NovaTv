package app.nova.tv.ui

import android.view.KeyEvent as AndroidKey
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.focus.FocusRequester as RowFocus
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nova.tv.AppState
import app.nova.tv.Screen
import app.nova.tv.Tab
import app.nova.tv.data.Channel
import app.nova.tv.data.Programme
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault())
fun fmtTime(ms: Long): String = hhmm.format(Date(ms))

@Composable
fun ChannelListSection(state: AppState, grabFocus: Boolean) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val favoritesOnly = state.tab == Tab.Favorites

    val visible by remember {
        derivedStateOf {
            when (state.tab) {
                Tab.Favorites -> {
                    val byId = state.channels.associateBy { it.streamId }
                    state.favorites.toList().mapNotNull { byId[it] }
                }
                Tab.All -> state.categoryId?.let { id -> state.channels.filter { it.categoryId == id } }
                    ?: state.channels
            }
        }
    }
    val counts = remember(state.channels) { state.channels.groupingBy { it.categoryId }.eachCount() }
    val byId = remember(state.channels) { state.channels.associateBy { it.streamId } }

    // Put focus back on the channel the user was on (e.g. after leaving the player).
    val restoreId = remember(state.tab) {
        state.focusedStreamId?.takeIf { id -> visible.any { it.streamId == id } } ?: visible.firstOrNull()?.streamId
    }
    val restore = remember { FocusRequester() }
    LaunchedEffect(state.tab) {
        val idx = visible.indexOfFirst { it.streamId == restoreId }
        if (idx >= 0) listState.scrollToItem((idx - 3).coerceAtLeast(0))
        if (grabFocus && idx >= 0) {
            delay(50)
            runCatching { restore.requestFocus() }
        }
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 48.dp, top = 28.dp)) {
        // ----- Header -----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (favoritesOnly) "Favorites" else "Live TV", style = Nova.Title.copy(fontSize = 24.sp))
            if (favoritesOnly && visible.isNotEmpty()) {
                Text("  ${visible.size}", style = Nova.Title.copy(fontSize = 24.sp, color = Nova.Dim))
            }
            Spacer(Modifier.weight(1f))
            Text(fmtTime(now), style = Nova.Body.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium))
        }
        Spacer(Modifier.height(16.dp))

        // ----- Category chips -----
        if (!favoritesOnly) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(end = 48.dp)) {
                item {
                    TvButton(
                        text = if (state.categoryId == null) "All  ${state.channels.size}" else "All",
                        selected = state.categoryId == null,
                        onClick = { state.categoryId = null; scope.launch { listState.scrollToItem(0) } },
                    )
                }
                items(state.categories, key = { it.id }) { cat ->
                    val sel = state.categoryId == cat.id
                    TvButton(
                        text = if (sel) "${cat.name}  ${counts[cat.id] ?: 0}" else cat.name,
                        selected = sel,
                        onClick = { state.categoryId = cat.id; scope.launch { listState.scrollToItem(0) } },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // ----- Channel list + preview (Classic, Compact) or tiles (Cinema) -----
        if (visible.isEmpty()) {
            Text(
                if (favoritesOnly) "No favorites yet.\nHold OK on any channel to add it here."
                else "No channels in this category.",
                style = Nova.Body.copy(color = Nova.Muted, fontSize = 16.sp),
                modifier = Modifier.padding(top = 24.dp, start = 8.dp),
            )
        } else if (Nova.style == UiStyle.Cinema) {
            val focusedCh = state.focusedStreamId?.let { byId[it] }
            if (focusedCh != null) NowLine(state, focusedCh, now)
            Spacer(Modifier.height(10.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(168.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 80.dp),
            ) {
                gridItemsIndexed(visible, key = { _, c -> c.streamId }) { index, ch ->
                    ChannelTile(
                        channel = ch,
                        favorite = state.isFavorite(ch.streamId),
                        badge = state.streamInfo[ch.streamId],
                        modifier = if (ch.streamId == restoreId) Modifier.focusRequester(restore) else Modifier,
                        onFocused = { state.focusedStreamId = ch.streamId },
                        onClick = { state.focusedStreamId = ch.streamId; state.play(visible, index) },
                        onLongPress = { state.toggleFavorite(ch.streamId) },
                    )
                }
            }
        } else {
            val compact = Nova.style == UiStyle.Compact
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(if (compact) 0.66f else 0.58f).fillMaxHeight()) {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        contentPadding = PaddingValues(bottom = 120.dp),
                    ) {
                        itemsIndexed(visible, key = { _, c -> c.streamId }) { index, ch ->
                            ChannelRow(
                                channel = ch,
                                favorite = state.isFavorite(ch.streamId),
                                modifier = if (ch.streamId == restoreId) Modifier.focusRequester(restore) else Modifier,
                                onFocused = { state.focusedStreamId = ch.streamId },
                                onClick = { state.focusedStreamId = ch.streamId; state.play(visible, index) },
                                onLongPress = { state.toggleFavorite(ch.streamId) },
                                badge = state.streamInfo[ch.streamId],
                            )
                        }
                    }
                }
                Spacer(Modifier.width(28.dp))
                Box(Modifier.weight(if (compact) 0.34f else 0.42f).fillMaxHeight()) {
                    val focused = state.focusedStreamId?.let { byId[it] }
                    if (focused != null) PreviewPanel(state, focused, now)
                }
            }
        }
    }
}

/** One line above the tiles: what's on the focused channel now. */
@Composable
private fun NowLine(state: AppState, channel: Channel, now: Long) {
    var epg by remember(channel.streamId) { mutableStateOf<List<Programme>?>(null) }
    LaunchedEffect(channel.streamId) { delay(300); epg = state.epg(channel.streamId) }
    val current = epg?.firstOrNull { it.startMs <= now && it.endMs > now }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(channel.name, style = Nova.Body.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp))
        Text(
            "   " + (current?.let { "${fmtTime(it.startMs)}–${fmtTime(it.endMs)}  ${it.title}" } ?: if (epg == null) "" else "No guide from your provider"),
            style = Nova.Body.copy(color = Color(0xFFC8C8CC)), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        state.streamInfo[channel.streamId]?.let { Text("   $it", style = Nova.Small) }
    }
}

/**
 * Remote + touch handling shared by channel rows and tiles:
 * OK = watch, hold OK (or Menu) = add/remove favorite. Done by hand so a long
 * press doesn't also start playback.
 */
@Composable
fun Modifier.okPress(
    key: Any,
    onFocusChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
): Modifier {
    val focus = remember { RowFocus() }
    val tap by rememberUpdatedState(onClick)
    val hold by rememberUpdatedState(onLongPress)
    // [0] = OK went down here, [1] = the press already became a long press
    val press = remember { BooleanArray(2) }
    return this
        .onFocusChanged {
            onFocusChange(it.isFocused)
            if (!it.isFocused) { press[0] = false; press[1] = false }
        }
        .onPreviewKeyEvent { e ->
            val native = e.nativeKeyEvent
            when (native.keyCode) {
                AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER -> {
                    when (e.type) {
                        KeyEventType.KeyDown -> {
                            if (native.repeatCount == 0) { press[0] = true; press[1] = false }
                            else if (!press[1] && press[0]) { press[1] = true; hold() }
                        }
                        KeyEventType.KeyUp -> {
                            if (press[0] && !press[1]) tap()
                            press[0] = false; press[1] = false
                        }
                    }
                    true
                }
                AndroidKey.KEYCODE_MENU, AndroidKey.KEYCODE_BOOKMARK -> {
                    if (e.type == KeyEventType.KeyUp) hold()
                    true
                }
                else -> false
            }
        }
        .focusRequester(focus)
        .focusable()
        .pointerInput(key) {
            detectTapGestures(
                onTap = { runCatching { focus.requestFocus() }; tap() },
                onLongPress = { runCatching { focus.requestFocus() }; hold() },
            )
        }
}

/** One channel line in the Classic and Compact layouts. */
@Composable
fun ChannelRow(
    channel: Channel,
    favorite: Boolean,
    modifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    badge: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val compact = Nova.style == UiStyle.Compact
    val scale = focusScale(focused, 1.02f)

    Row(
        modifier
            .fillMaxWidth()
            .height(if (compact) 42.dp else 54.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(Nova.Radius))
            .background(if (focused) Nova.FocusBg else Color.Transparent)
            .okPress(channel.streamId, { f -> focused = f; if (f) onFocused() }, onClick, onLongPress)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            channel.number.toString(),
            style = Nova.Small.copy(color = if (focused) Color(0xFF555555) else Nova.Dim, fontSize = 13.sp),
            modifier = Modifier.width(if (compact) 38.dp else 44.dp),
            maxLines = 1,
        )
        Logo(channel, if (compact) Modifier.size(width = 46.dp, height = 30.dp) else Modifier.size(width = 60.dp, height = 38.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                channel.name,
                style = Nova.Body.copy(
                    fontSize = if (compact) 14.sp else 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (focused) Nova.FocusText else Nova.Text,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (badge != null && badge.isNotEmpty() && !compact) {
                Text(badge, style = Nova.Small.copy(fontSize = 11.sp, color = if (focused) Color(0xFF555555) else Nova.Dim), maxLines = 1)
            }
        }
        if (badge != null && badge.isNotEmpty() && compact) {
            Text(badge, style = Nova.Small.copy(fontSize = 11.sp, color = if (focused) Color(0xFF555555) else Nova.Dim), maxLines = 1)
            Spacer(Modifier.width(8.dp))
        }
        if (favorite) Text("★", style = Nova.Body.copy(color = Nova.Star, fontSize = 16.sp))
        if (focused) {
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) { Text("Watch ▶", style = Nova.Small.copy(color = Color.White, fontWeight = FontWeight.SemiBold)) }
        }
    }
}

/** A big channel card for the Cinema layout. */
@Composable
fun ChannelTile(
    channel: Channel,
    favorite: Boolean,
    badge: String?,
    modifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale = focusScale(focused, 1.07f)
    Column(modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(Nova.Radius))
                .background(if (focused) Color.White else Nova.Surface2)
                .okPress(channel.streamId, { f -> focused = f; if (f) onFocused() }, onClick, onLongPress)
                .padding(if (focused) 3.dp else 0.dp),
        ) {
            Logo(channel, Modifier.fillMaxSize(), big = false)
            Text(
                channel.number.toString(),
                style = Nova.Small.copy(fontSize = 11.sp, color = Nova.Muted),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            )
            if (favorite) {
                Text("★", style = Nova.Small.copy(color = Nova.Star, fontSize = 13.sp), modifier = Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
            if (badge != null && badge.isNotEmpty()) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(6.dp)
                        .clip(RoundedCornerShape(5.dp)).background(Color(0xCC000000))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) { Text(badge.split(" · ").take(2).joinToString(" · "), style = Nova.Small.copy(fontSize = 10.sp, color = Color.White)) }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            channel.name,
            style = Nova.Body.copy(color = if (focused) Color.White else Color(0xFFC8C8CC), fontWeight = FontWeight.SemiBold),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun Logo(channel: Channel, modifier: Modifier, big: Boolean = false) {
    Box(
        modifier.clip(RoundedCornerShape(if (big) 14.dp else 8.dp)).background(Nova.Surface2),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            channel.name.filter { it.isLetterOrDigit() }.take(3).uppercase(),
            style = Nova.Small.copy(
                color = Nova.Muted,
                fontWeight = FontWeight.Bold,
                fontSize = if (big) 34.sp else 11.sp,
            ),
        )
        if (channel.logo != null) {
            AsyncImage(
                model = channel.logo,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().background(Nova.Surface2).padding(if (big) 28.dp else 4.dp),
            )
        }
    }
}

@Composable
fun PreviewPanel(state: AppState, channel: Channel, now: Long) {
    var epg by remember(channel.streamId) { mutableStateOf<List<Programme>?>(null) }
    LaunchedEffect(channel.streamId) {
        delay(300) // don't hit the server while the user scrolls quickly
        epg = state.epg(channel.streamId)
    }
    val current = epg?.firstOrNull { it.startMs <= now && it.endMs > now } ?: epg?.firstOrNull()
    val next = epg?.firstOrNull { current != null && it.startMs >= current.endMs }

    Column {
        Logo(channel, Modifier.fillMaxWidth().aspectRatio(16f / 9f), big = true)
        Spacer(Modifier.height(16.dp))
        Text(
            current?.title ?: channel.name,
            style = Nova.Title.copy(fontSize = 20.sp),
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        when {
            epg == null -> Text("Loading guide…", style = Nova.Small)
            current == null -> Text("No guide from your provider", style = Nova.Small)
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(fmtTime(current.startMs), style = Nova.Small)
                    val p = ((now - current.startMs).toFloat() / (current.endMs - current.startMs).coerceAtLeast(1))
                        .coerceIn(0f, 1f)
                    Box(
                        Modifier.weight(1f).padding(horizontal = 10.dp).height(3.dp)
                            .clip(RoundedCornerShape(2.dp)).background(Nova.Line)
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(p).background(Color.White))
                    }
                    Text(fmtTime(current.endMs), style = Nova.Small)
                }
                if (current.description.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(current.description, style = Nova.Body.copy(color = Color(0xFFC8C8CC)), maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (next != null) {
                    Spacer(Modifier.height(8.dp))
                    Row {
                        Text(fmtTime(next.startMs) + "  ", style = Nova.Body.copy(fontWeight = FontWeight.SemiBold))
                        Text(next.title, style = Nova.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        state.streamInfo[channel.streamId]?.takeIf { it.isNotEmpty() }?.let {
            Spacer(Modifier.height(8.dp))
            Text("Last seen in  $it", style = Nova.Small)
        }
        Spacer(Modifier.height(14.dp))
        Row {
            KeyHint("OK", "Watch")
            KeyHint("Hold OK", if (state.isFavorite(channel.streamId)) "Remove favorite" else "Add favorite")
        }
    }
}
