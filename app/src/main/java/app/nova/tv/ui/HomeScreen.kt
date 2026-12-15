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
fun HomeScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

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
    val restoreId = remember { state.focusedStreamId ?: visible.firstOrNull()?.streamId }
    val restore = remember { FocusRequester() }
    val fallbackFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        val idx = visible.indexOfFirst { it.streamId == restoreId }
        if (idx >= 0) {
            listState.scrollToItem((idx - 3).coerceAtLeast(0))
            delay(50)
            if (runCatching { restore.requestFocus() }.isFailure) runCatching { fallbackFocus.requestFocus() }
        } else {
            runCatching { fallbackFocus.requestFocus() }
        }
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }

    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 28.dp)) {
        // ----- Top bar -----
        Row(verticalAlignment = Alignment.CenterVertically) {
            TopTab("All channels", state.tab == Tab.All, Modifier.focusRequester(fallbackFocus)) {
                state.tab = Tab.All; scope.launch { listState.scrollToItem(0) }
            }
            Spacer(Modifier.width(28.dp))
            TopTab("Favorites", state.tab == Tab.Favorites) {
                state.tab = Tab.Favorites; scope.launch { listState.scrollToItem(0) }
            }
            Spacer(Modifier.weight(1f))
            Text(fmtTime(now), style = Nova.Body.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium))
            Spacer(Modifier.width(16.dp))
            TvButton("Settings", { state.screen = Screen.Settings })
        }
        Spacer(Modifier.height(18.dp))

        // ----- Category chips -----
        if (state.tab == Tab.All) {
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

        // ----- Channel list + preview -----
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.58f).fillMaxHeight()) {
                if (visible.isEmpty()) {
                    Text(
                        if (state.tab == Tab.Favorites) "No favorites yet.\nHold OK on any channel to add it here."
                        else "No channels in this category.",
                        style = Nova.Body.copy(color = Nova.Muted, fontSize = 16.sp),
                        modifier = Modifier.padding(top = 24.dp, start = 8.dp),
                    )
                } else {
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
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(28.dp))
            Box(Modifier.weight(0.42f).fillMaxHeight()) {
                val focused = state.focusedStreamId?.let { byId[it] }
                if (focused != null) PreviewPanel(state, focused, now)
            }
        }
    }
}

@Composable
private fun TopTab(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Nova.Surface2 else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            style = Nova.Title.copy(
                fontSize = 22.sp,
                color = if (selected || focused) Nova.Text else Nova.Dim,
            ),
        )
    }
}

/**
 * One channel line. OK = watch, hold OK (or Menu) = add/remove favorite.
 * Key handling is done by hand so a long press doesn't also start playback.
 */
@Composable
private fun ChannelRow(
    channel: Channel,
    favorite: Boolean,
    modifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val rowFocus = remember { RowFocus() }
    val tap by rememberUpdatedState(onClick)
    val hold by rememberUpdatedState(onLongPress)
    // [0] = OK went down on this row, [1] = the press already became a long press
    val press = remember { BooleanArray(2) }

    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) Nova.FocusBg else Color.Transparent)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused() else { press[0] = false; press[1] = false }
            }
            .onPreviewKeyEvent { e ->
                val native = e.nativeKeyEvent
                when (native.keyCode) {
                    AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER -> {
                        when (e.type) {
                            KeyEventType.KeyDown -> {
                                if (native.repeatCount == 0) { press[0] = true; press[1] = false }
                                else if (!press[1] && press[0] && (native.repeatCount >= 1 || native.isLongPress)) {
                                    press[1] = true; onLongPress()
                                }
                            }
                            KeyEventType.KeyUp -> {
                                if (press[0] && !press[1]) onClick()
                                press[0] = false; press[1] = false
                            }
                        }
                        true
                    }
                    AndroidKey.KEYCODE_MENU, AndroidKey.KEYCODE_BOOKMARK -> {
                        if (e.type == KeyEventType.KeyUp) onLongPress()
                        true
                    }
                    else -> false
                }
            }
            .focusRequester(rowFocus)
            .focusable()
            // Touch screens (phones, tablets): tap = watch, long press = favorite.
            .pointerInput(channel.streamId) {
                detectTapGestures(
                    onTap = { runCatching { rowFocus.requestFocus() }; tap() },
                    onLongPress = { runCatching { rowFocus.requestFocus() }; hold() },
                )
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            channel.number.toString(),
            style = Nova.Small.copy(color = if (focused) Color(0xFF555555) else Nova.Dim, fontSize = 13.sp),
            modifier = Modifier.width(44.dp),
            maxLines = 1,
        )
        Logo(channel, Modifier.size(width = 60.dp, height = 38.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            channel.name,
            style = Nova.Body.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (focused) Nova.FocusText else Nova.Text,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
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
private fun PreviewPanel(state: AppState, channel: Channel, now: Long) {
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
        Spacer(Modifier.height(14.dp))
        Row {
            KeyHint("OK", "Watch")
            KeyHint("Hold OK", if (state.isFavorite(channel.streamId)) "Remove favorite" else "Add favorite")
        }
    }
}
