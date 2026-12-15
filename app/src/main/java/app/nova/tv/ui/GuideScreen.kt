package app.nova.tv.ui

import android.view.KeyEvent as AndroidKey
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nova.tv.AppState
import app.nova.tv.data.Channel
import app.nova.tv.data.Programme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val SLOT = 30 * 60_000L
private const val WINDOW = 5 * SLOT            // 2.5 hours on screen
private val DP_PER_MIN = 4.dp
private val ROW_H = 46.dp
private val NAME_W = 190.dp

private fun floorSlot(t: Long) = t - (t % SLOT)

private data class Focus(val channel: Channel, val programme: Programme?)

@Composable
fun GuideSection(state: AppState, grabFocus: Boolean) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(30_000) } }

    var windowStart by remember { mutableLongStateOf(floorSlot(System.currentTimeMillis()) - SLOT) }
    var focus by remember { mutableStateOf<Focus?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    val favs = state.favorites.toList()
    val group = state.guideCategoryId ?: if (favs.isNotEmpty()) FAVORITES else state.categories.firstOrNull()?.id
    val rows: List<Channel> = remember(group, state.channels, favs) {
        if (group == FAVORITES) {
            val byId = state.channels.associateBy { it.streamId }
            favs.mapNotNull { byId[it] }
        } else state.channels.filter { it.categoryId == group }
    }

    val firstCell = remember { FocusRequester() }
    LaunchedEffect(group) {
        if (grabFocus) { delay(120); runCatching { firstCell.requestFocus() } }
    }

    fun jumpTo(t: Long) { windowStart = floorSlot(t) - SLOT }

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 32.dp, top = 24.dp)) {
        // ---- groups + day ----
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (favs.isNotEmpty()) item {
                TvButton("★ Favorites", { state.guideCategoryId = FAVORITES }, selected = group == FAVORITES)
            }
            items(state.categories, key = { it.id }) { c ->
                TvButton(c.name, { state.guideCategoryId = c.id }, selected = group == c.id)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val day = 86_400_000L
            TvButton("Now", { jumpTo(System.currentTimeMillis()) }, selected = windowStart <= now && now < windowStart + WINDOW)
            TvButton("2 days ago", { jumpTo(dayAt(-2, 20)) })
            TvButton("Yesterday", { jumpTo(dayAt(-1, 20)) })
            TvButton("Tonight", { jumpTo(dayAt(0, 20)) })
            TvButton("Tomorrow", { jumpTo(dayAt(1, 20)) })
            Spacer(Modifier.width(10.dp))
            Text(dayLabel(windowStart, now), style = Nova.Body.copy(color = Nova.Muted))
            if (windowStart + WINDOW < now - 7 * day) Text("  (older than a week)", style = Nova.Small)
        }
        Spacer(Modifier.height(12.dp))

        // ---- focused programme info ----
        Box(Modifier.fillMaxWidth().height(92.dp)) {
            val f = focus
            if (f != null) {
                Row {
                    Column(Modifier.weight(1f)) {
                        val p = f.programme
                        Text(
                            f.channel.name + (p?.let { "  ·  ${dayLabel(it.startMs, now)} ${fmtTime(it.startMs)}–${fmtTime(it.endMs)}" } ?: ""),
                            style = Nova.Small.copy(color = Color(0xFFC8C8CC)),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(p?.title ?: "No guide for this channel", style = Nova.Title.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (p != null && p.description.isNotBlank()) {
                            Text(p.description, style = Nova.Small.copy(color = Color(0xFFB0B0B6)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row {
                            val action = p?.let { actionFor(f.channel, it, now) } ?: GuideAction.Live
                            KeyHint("OK", when (action) {
                                GuideAction.Live -> "Watch now"
                                GuideAction.Catchup -> "Watch from the start"
                                GuideAction.Future -> "Not started yet"
                                GuideAction.NoArchive -> "No catch-up for this channel"
                            })
                            KeyHint("◀ ▶", "Time")
                            KeyHint("▲ ▼", "Channels")
                        }
                    }
                    Logo(f.channel, Modifier.width(150.dp).height(84.dp))
                }
            }
        }
        notice?.let {
            LaunchedEffect(it) { delay(3_000); notice = null }
            Text(it, style = Nova.Body.copy(color = Nova.Accent))
        }
        Spacer(Modifier.height(6.dp))

        // ---- time axis ----
        Row {
            Text(fmtTime(now), style = Nova.Body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.width(NAME_W))
            Box(Modifier.width(DP_PER_MIN * (WINDOW / 60_000L).toInt()).height(20.dp)) {
                for (i in 0 until 5) {
                    val t = windowStart + i * SLOT
                    Text(fmtTime(t), style = Nova.Small, modifier = Modifier.offset(x = DP_PER_MIN * (i * 30)))
                }
                val nowMin = (now - windowStart) / 60_000L
                if (nowMin in 0..(WINDOW / 60_000L)) {
                    Box(Modifier.offset(x = DP_PER_MIN * nowMin.toInt()).width(2.dp).height(20.dp).background(Color.White))
                }
            }
        }
        Spacer(Modifier.height(4.dp))

        // ---- grid ----
        if (rows.isEmpty()) {
            Text("No channels in this group.", style = Nova.Body.copy(color = Nova.Muted))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp), contentPadding = PaddingValues(bottom = 60.dp)) {
                itemsIndexed(rows, key = { _, c -> c.streamId }) { rowIndex, ch ->
                    GuideRow(
                        state = state,
                        channel = ch,
                        windowStart = windowStart,
                        now = now,
                        firstCell = if (rowIndex == 0) firstCell else null,
                        onShift = { delta -> windowStart += delta },
                        onFocus = { p -> focus = Focus(ch, p) },
                        onOpen = { p ->
                            when (if (p == null) GuideAction.Live else actionFor(ch, p, now)) {
                                GuideAction.Live -> state.play(rows, rowIndex)
                                GuideAction.Catchup -> state.playCatchup(ch, p!!)
                                GuideAction.Future -> notice = "Starts at ${fmtTime(p!!.startMs)}."
                                GuideAction.NoArchive -> notice = "Your provider doesn't record this channel, so it can't be watched later."
                            }
                        },
                    )
                }
            }
        }
    }
}

private const val FAVORITES = "__favorites__"

private enum class GuideAction { Live, Catchup, Future, NoArchive }

private fun actionFor(ch: Channel, p: Programme, now: Long): GuideAction = when {
    p.startMs <= now && p.endMs > now -> GuideAction.Live
    p.startMs > now -> GuideAction.Future
    ch.tvArchive && (p.hasArchive || now - p.startMs < ch.archiveDays * 86_400_000L) -> GuideAction.Catchup
    else -> GuideAction.NoArchive
}

private fun dayAt(offsetDays: Int, hour: Int): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, offsetDays)
    set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun dayLabel(t: Long, now: Long): String {
    val a = Calendar.getInstance().apply { timeInMillis = t }
    val b = Calendar.getInstance().apply { timeInMillis = now }
    val diff = ((a.apply { set(Calendar.HOUR_OF_DAY, 12) }.timeInMillis - b.apply { set(Calendar.HOUR_OF_DAY, 12) }.timeInMillis) / 86_400_000L).toInt()
    return when (diff) {
        0 -> "Today"
        -1 -> "Yesterday"
        1 -> "Tomorrow"
        else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(t))
    }
}

@Composable
private fun GuideRow(
    state: AppState,
    channel: Channel,
    windowStart: Long,
    now: Long,
    firstCell: FocusRequester?,
    onShift: (Long) -> Unit,
    onFocus: (Programme?) -> Unit,
    onOpen: (Programme?) -> Unit,
) {
    var epg by remember(channel.streamId) { mutableStateOf(state.peekFullEpg(channel.streamId)) }
    LaunchedEffect(channel.streamId) {
        if (epg == null) { delay(250); epg = state.fullEpg(channel.streamId) }
    }
    val windowEnd = windowStart + WINDOW
    val visible = epg.orEmpty().filter { it.endMs > windowStart && it.startMs < windowEnd }

    Row(Modifier.height(ROW_H), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.width(NAME_W), verticalAlignment = Alignment.CenterVertically) {
            Text(channel.number.toString(), style = Nova.Small.copy(color = Nova.Dim), modifier = Modifier.width(36.dp))
            Logo(channel, Modifier.size(width = 50.dp, height = 32.dp))
            Spacer(Modifier.width(8.dp))
            Text(channel.name, style = Nova.Body.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (channel.tvArchive) Text(" ⟲", style = Nova.Small.copy(color = Nova.Muted))
            Spacer(Modifier.width(8.dp))
        }
        Box(Modifier.width(DP_PER_MIN * (WINDOW / 60_000L).toInt()).fillMaxHeight()) {
            if (visible.isEmpty()) {
                GuideCell(
                    text = if (epg == null) "Loading…" else "No guide · press OK to watch",
                    sub = null,
                    offsetMin = 0, widthMin = (WINDOW / 60_000L).toInt(),
                    live = true, past = false,
                    modifier = firstCell?.let { Modifier.focusRequester(it) } ?: Modifier,
                    onKey = { dir -> onShift(dir * SLOT); true },
                    onFocus = { onFocus(null) },
                    onClick = { onOpen(null) },
                )
            } else {
                val focusTarget = visible.firstOrNull { it.startMs <= now && it.endMs > now } ?: visible.first()
                visible.forEach { p ->
                    val s = maxOf(p.startMs, windowStart)
                    val e = minOf(p.endMs, windowEnd)
                    val atLeftEdge = p.startMs <= windowStart
                    val atRightEdge = p.endMs >= windowEnd
                    GuideCell(
                        text = p.title,
                        sub = fmtTime(p.startMs),
                        offsetMin = ((s - windowStart) / 60_000L).toInt(),
                        widthMin = ((e - s) / 60_000L).toInt(),
                        live = p.startMs <= now && p.endMs > now,
                        past = p.endMs <= now,
                        modifier = if (firstCell != null && p === focusTarget) Modifier.focusRequester(firstCell) else Modifier,
                        onKey = { dir ->
                            if ((dir < 0 && atLeftEdge) || (dir > 0 && atRightEdge)) { onShift(dir * SLOT); true } else false
                        },
                        onFocus = { onFocus(p) },
                        onClick = { onOpen(p) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideCell(
    text: String,
    sub: String?,
    offsetMin: Int,
    widthMin: Int,
    live: Boolean,
    past: Boolean,
    modifier: Modifier,
    onKey: (Int) -> Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val w = (DP_PER_MIN * widthMin - 3.dp).coerceAtLeast(6.dp)
    Box(
        modifier
            .offset(x = DP_PER_MIN * offsetMin)
            .width(w)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    focused -> Color.White
                    live -> Color(0xFF26262B)
                    past -> Color(0xFF141416)
                    else -> Nova.Surface
                }
            )
            .onFocusChanged { if (it.isFocused) onFocus() }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.nativeKeyEvent.keyCode) {
                    AndroidKey.KEYCODE_DPAD_LEFT -> onKey(-1)
                    AndroidKey.KEYCODE_DPAD_RIGHT -> onKey(+1)
                    else -> false
                }
            }
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        if (widthMin >= 12) {
            Column {
                Text(
                    text,
                    style = Nova.Small.copy(
                        color = if (focused) Color.Black else if (past) Nova.Muted else Color.White,
                        fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                    ),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (sub != null) Text(sub, style = Nova.Small.copy(color = if (focused) Color.DarkGray else Nova.Dim, fontSize = 10.sp), maxLines = 1)
            }
        }
    }
}
