package app.nova.tv.ui

import android.view.KeyEvent as AndroidKey
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.util.concurrent.atomic.AtomicLong
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.nova.tv.AppState
import app.nova.tv.Playback
import app.nova.tv.Screen
import app.nova.tv.data.Channel
import app.nova.tv.data.Programme
import app.nova.tv.data.XtreamApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class Menu { Quality, Audio, Subtitles }

/** One choice in the quality / audio / subtitle menus. */
private class TrackChoice(val label: String, val selected: Boolean, val apply: () -> Unit)

private const val LIVE_REWIND_MAX_MS = 2 * 60 * 60_000L

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = state.api ?: run { state.screen = Screen.Home; return }
    val pb = state.playback ?: run { state.screen = Screen.Home; return }

    val isLiveList = pb is Playback.Live
    val isVod = pb is Playback.Movie || pb is Playback.Show

    // ---- what is playing ----
    val liveList: List<Channel> = when (pb) {
        is Playback.Live -> pb.list
        is Playback.Catchup -> listOf(pb.channel)
        else -> emptyList()
    }
    var index by remember { mutableIntStateOf(if (pb is Playback.Live) pb.index else 0) }
    val channel: Channel? = liveList.getOrNull(index)

    // Auto-switch: other playlist entries carrying the same channel.
    val alternates = remember(channel?.streamId) {
        if (channel == null) emptyList()
        else listOf(channel) + state.alternatesFor(channel).filter { it.streamId != channel.streamId }
    }
    var altPos by remember(channel?.streamId) { mutableIntStateOf(0) }
    val playing: Channel? = alternates.getOrNull(altPos) ?: channel

    // Timeshift: wall-clock time at position 0 of the current recording (null = live).
    var shiftStart by remember { mutableStateOf<Long?>((pb as? Playback.Catchup)?.programme?.startMs) }
    var shiftKey by remember { mutableIntStateOf(0) }
    var showEpisode by remember { mutableStateOf((pb as? Playback.Show)?.episode) }

    // ---- ui state ----
    var controls by remember { mutableStateOf(true) }
    // Theater layout: channel list docked beside the video (toggle with "Full screen").
    val dockable = Nova.style == UiStyle.Theater && isLiveList
    var docked by remember { mutableStateOf(dockable) }
    var menu by remember { mutableStateOf<Menu?>(null) }
    var channelPanel by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageSticky by remember { mutableStateOf(false) }
    var lastInput by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var subsOn by remember { mutableStateOf(false) }
    var errorCount by remember { mutableIntStateOf(0) }
    var pausedAt by remember { mutableLongStateOf(0L) }
    var pendingBehind by remember { mutableStateOf<Long?>(null) }
    var epg by remember { mutableStateOf<List<Programme>>(emptyList()) }

    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val seekFocus = remember { FocusRequester() }
    val menuFocus = remember { FocusRequester() }
    val panelFocus = remember { FocusRequester() }

    fun toast(text: String, sticky: Boolean = false) { message = text; messageSticky = sticky }

    // Counts bytes received so the info panel can show the real stream bitrate.
    val bytesIn = remember { AtomicLong(0) }
    var stats by remember { mutableStateOf(StreamStats()) }
    var infoPanel by remember { mutableStateOf(false) }

    val player = remember {
        val dataSource = OkHttpDataSource.Factory(XtreamApi.client).setTransferListener(object : TransferListener {
            override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
            override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
            override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
                bytesIn.addAndGet(bytesTransferred.toLong())
            }
            override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
        })
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(dataSource))
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(15_000, 50_000, 1_500, 3_000).build())
            .build()
            .apply { playWhenReady = true }
    }

    // ---- derived times ----
    val behindLive: Long = shiftStart?.let { (now - (it + posMs)).coerceAtLeast(0) } ?: 0L
    val canRewind = playing?.tvArchive == true
    val catchup = pb as? Playback.Catchup

    fun saveVodProgress() {
        val d = player.duration.takeIf { it > 0 } ?: return
        when (pb) {
            is Playback.Movie -> state.saveProgress("m${pb.item.id}", player.currentPosition, d)
            is Playback.Show -> showEpisode?.let { state.saveProgress("e${it.id}", player.currentPosition, d) }
            else -> {}
        }
    }

    fun load(url: String, startPos: Long = 0) {
        player.setMediaItem(MediaItem.fromUri(url), startPos)
        player.prepare()
        player.play()
    }

    fun goLive() {
        shiftStart = null
        pendingBehind = null
        shiftKey += 1
    }

    /** Rewinds/forwards live TV through the provider's catch-up recording. */
    fun shiftTo(behindMs: Long) {
        if (!canRewind) { toast("Rewind isn't available for this channel."); return }
        val maxBehind = minOf(LIVE_REWIND_MAX_MS, (playing?.archiveDays ?: 0) * 86_400_000L)
        val b = behindMs.coerceIn(0, maxBehind)
        if (b < 15_000) { goLive(); return }
        shiftStart = System.currentTimeMillis() - b
        shiftKey += 1
    }

    fun seekStep(dir: Int) {
        when {
            isVod -> {
                val d = player.duration
                val target = (player.currentPosition + dir * 10_000L).coerceAtLeast(0)
                player.seekTo(if (d > 0) target.coerceAtMost(d - 1000) else target)
            }
            catchup != null -> {
                val start = shiftStart ?: catchup.programme.startMs
                val cur = start + posMs
                val target = (cur + dir * 30_000L).coerceIn(catchup.programme.startMs, catchup.programme.endMs - 5_000)
                shiftStart = target; shiftKey += 1
            }
            else -> {
                if (!canRewind) { toast("Rewind isn't available for this channel."); return }
                val base = pendingBehind ?: behindLive
                pendingBehind = (base - dir * 30_000L).coerceIn(0, LIVE_REWIND_MAX_MS)
            }
        }
    }

    fun togglePause() {
        if (player.isPlaying) {
            player.pause(); pausedAt = System.currentTimeMillis()
        } else {
            val pausedFor = System.currentTimeMillis() - pausedAt
            if (!isVod && catchup == null && pausedAt > 0 && pausedFor > 5_000) {
                // Live TV paused: continue from the same moment using catch-up if possible.
                if (canRewind) shiftTo(behindLive + pausedFor) else { shiftKey += 1 }
            } else {
                player.play()
            }
            pausedAt = 0
        }
    }

    fun showControls(focus: FocusRequester = playFocus) {
        controls = true
        lastInput = System.currentTimeMillis()
        scope.launch { delay(30); runCatching { focus.requestFocus() } }
    }

    fun hideOverlays() {
        menu = null; channelPanel = false; controls = false
        scope.launch { delay(30); runCatching { rootFocus.requestFocus() } }
    }

    fun zap(delta: Int) {
        if (!isLiveList || liveList.isEmpty()) return
        index = (index + delta + liveList.size) % liveList.size
        shiftStart = null; pendingBehind = null
    }

    fun nextEpisode(): Boolean {
        val show = pb as? Playback.Show ?: return false
        val cur = showEpisode ?: return false
        val i = show.all.indexOfFirst { it.id == cur.id }
        val next = show.all.getOrNull(i + 1) ?: return false
        saveVodProgress()
        showEpisode = next
        state.rememberEpisode(show.series.id, next.id)
        toast("Next: S${next.season} E${next.number} · ${next.title}")
        return true
    }

    // ---- player listeners ----
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition(); player.prepare(); return
                }
                errorCount += 1
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    errorCount = 0
                    if (!messageSticky) message = null
                }
                if (playbackState == Player.STATE_ENDED) {
                    when {
                        pb is Playback.Show && nextEpisode() -> {}
                        isVod -> { saveVodProgress(); state.screen = Screen.Home }
                        shiftStart != null && catchup == null -> goLive()
                        catchup != null -> toast("End of the recording.", sticky = true)
                    }
                }
            }
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onTracksChanged(t: Tracks) {
                tracks = t
                subsOn = t.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
            }
        }
        player.addListener(listener)
        onDispose {
            saveVodProgress()
            player.removeListener(listener)
            player.release()
        }
    }

    // ---- start / switch source ----
    LaunchedEffect(playing?.streamId, shiftKey, showEpisode?.id) {
        errorCount = 0
        stats = StreamStats()
        when (pb) {
            is Playback.Movie -> load(api.movieUrl(pb.item), if (shiftKey == 0) pb.startMs else 0)
            is Playback.Show -> {
                val ep = showEpisode ?: return@LaunchedEffect
                val start = if (ep.id == pb.episode.id && shiftKey == 0) pb.startMs else 0
                load(api.episodeUrl(ep), start)
            }
            else -> {
                val ch = playing ?: return@LaunchedEffect
                val ss = shiftStart
                if (ss == null) {
                    load(api.streamUrl(ch.streamId))
                } else {
                    val endMs = catchup?.programme?.endMs ?: (System.currentTimeMillis() + 3 * 3_600_000L)
                    val minutes = ((endMs - ss) / 60_000L).toInt() + 1
                    load(api.timeshiftUrl(ch.streamId, ss, minutes))
                }
            }
        }
    }

    // Channel changes: remember it, fetch its guide, show the banner.
    LaunchedEffect(channel?.streamId) {
        val ch = channel ?: return@LaunchedEffect
        state.focusedStreamId = ch.streamId
        state.markWatched(ch.streamId)
        if (isLiveList) state.playback = Playback.Live(liveList, index)
        if (!controls) { controls = true; lastInput = System.currentTimeMillis() }
        epg = emptyList()
        epg = if (ch.tvArchive) state.fullEpg(ch.streamId).ifEmpty { state.epg(ch.streamId) } else state.epg(ch.streamId)
    }

    // Errors: retry once, then try another copy of the channel, then give up.
    LaunchedEffect(errorCount) {
        if (errorCount == 0) return@LaunchedEffect
        if (isVod || shiftStart != null) {
            if (errorCount <= 2) { toast("Connection lost. Retrying…"); delay(2_000); player.prepare(); player.play() }
            else toast(if (shiftStart != null) "This recording isn't available." else "This video can't be played right now.", sticky = true)
            return@LaunchedEffect
        }
        if (errorCount == 1) {
            toast("Stream stopped. Reconnecting…")
            delay(1_500); player.prepare(); player.play()
        } else if (altPos < alternates.lastIndex) {
            val name = channel?.name ?: "This channel"
            altPos += 1
            toast("$name froze. Now playing stream ${altPos + 1} of ${alternates.size}.")
        } else {
            toast("This channel isn't playing right now. Try another one.", sticky = true)
        }
    }

    // A live stream that buffers for 10 s counts as frozen.
    LaunchedEffect(buffering, playing?.streamId, shiftKey) {
        if (!buffering || isVod || shiftStart != null) return@LaunchedEffect
        delay(10_000)
        if (buffering) errorCount = maxOf(errorCount, 1) + 1
    }

    // Apply a pending live rewind after the user stops pressing.
    LaunchedEffect(pendingBehind) {
        val b = pendingBehind ?: return@LaunchedEffect
        delay(700)
        pendingBehind = null
        if (b < 15_000) goLive() else shiftTo(b)
    }

    // Clock, position and auto-hide.
    LaunchedEffect(Unit) {
        var tick = 0
        var lastRendered = -1
        var lastAt = System.currentTimeMillis()
        var readySince = 0L
        while (true) {
            if (tick % 4 == 0) {
                val t = System.currentTimeMillis()
                val elapsed = (t - lastAt).coerceAtLeast(1)
                val counters = player.videoDecoderCounters
                counters?.ensureUpdated()
                val rendered = counters?.renderedOutputBufferCount ?: 0
                val fps = if (lastRendered >= 0 && rendered >= lastRendered) (rendered - lastRendered) * 1000f / elapsed else 0f
                val net = (bytesIn.getAndSet(0) * 8 / elapsed).toInt()
                lastRendered = rendered; lastAt = t
                val prev = stats
                val measured = if (fps > 1f && prev.fps > 1f && prev.fpsMeasured) prev.fps * 0.6f + fps * 0.4f else fps
                stats = readStats(player, measured, net)
                if (player.isPlaying) { if (readySince == 0L) readySince = t } else readySince = 0L
                val ch = playing
                if (ch != null && !isVod && shiftStart == null && readySince > 0 && t - readySince > 6_000 && stats.known) {
                    state.rememberStreamInfo(ch.streamId, stats.shortBadge())
                }
            }
            now = System.currentTimeMillis()
            posMs = player.currentPosition.coerceAtLeast(0)
            durMs = player.duration.takeIf { it > 0 } ?: 0
            if (controls && !docked && menu == null && !channelPanel && player.isPlaying && now - lastInput > 6_000) hideOverlays()
            if (message != null && !messageSticky && now - lastInput > 5_000 && !buffering) message = null
            if (++tick % 20 == 0 && isVod) saveVodProgress()
            delay(500)
        }
    }

    LaunchedEffect(Unit) { delay(80); runCatching { (if (docked) panelFocus else playFocus).requestFocus() } }

    BackHandler {
        when {
            infoPanel -> { infoPanel = false }
            menu != null -> { menu = null; showControls() }
            channelPanel -> { channelPanel = false; showControls() }
            dockable && !docked -> { docked = true; controls = true; scope.launch { delay(60); runCatching { panelFocus.requestFocus() } } }
            controls && !isVod && !docked -> hideOverlays()
            else -> { saveVodProgress(); state.screen = Screen.Home }
        }
    }

    // ---- current programme for the info area ----
    val showTime = shiftStart?.let { it + posMs } ?: now
    val current = epg.firstOrNull { it.startMs <= showTime && it.endMs > showTime }

    var swallowUp by remember { mutableIntStateOf(-1) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { e ->
                val code = e.nativeKeyEvent.keyCode
                lastInput = System.currentTimeMillis()
                if (e.type == KeyEventType.KeyUp) {
                    if (code == swallowUp) { swallowUp = -1; return@onPreviewKeyEvent true }
                    return@onPreviewKeyEvent false
                }
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Media keys work everywhere.
                when (code) {
                    AndroidKey.KEYCODE_MEDIA_PLAY_PAUSE, AndroidKey.KEYCODE_MEDIA_PLAY, AndroidKey.KEYCODE_MEDIA_PAUSE -> {
                        togglePause(); swallowUp = code; return@onPreviewKeyEvent true
                    }
                    AndroidKey.KEYCODE_MEDIA_REWIND -> { seekStep(-1); swallowUp = code; return@onPreviewKeyEvent true }
                    AndroidKey.KEYCODE_MEDIA_FAST_FORWARD -> { seekStep(+1); swallowUp = code; return@onPreviewKeyEvent true }
                    AndroidKey.KEYCODE_CHANNEL_UP -> { zap(-1); swallowUp = code; return@onPreviewKeyEvent true }
                    AndroidKey.KEYCODE_CHANNEL_DOWN -> { zap(+1); swallowUp = code; return@onPreviewKeyEvent true }
                }
                if (controls || docked || menu != null || channelPanel) return@onPreviewKeyEvent false
                // Controls hidden: the remote drives the player directly.
                val handled = when (code) {
                    AndroidKey.KEYCODE_DPAD_UP -> { if (isLiveList) zap(-1) else showControls(); true }
                    AndroidKey.KEYCODE_DPAD_DOWN -> { if (isLiveList) zap(+1) else showControls(); true }
                    AndroidKey.KEYCODE_DPAD_LEFT -> { seekStep(-1); showControls(seekFocus); true }
                    AndroidKey.KEYCODE_DPAD_RIGHT -> { seekStep(+1); showControls(seekFocus); true }
                    AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
                    AndroidKey.KEYCODE_INFO -> { showControls(); true }
                    AndroidKey.KEYCODE_MENU, AndroidKey.KEYCODE_BOOKMARK -> {
                        channel?.let { state.toggleFavorite(it.streamId); toast(if (state.isFavorite(it.streamId)) "Added to favorites" else "Removed from favorites") }
                        true
                    }
                    else -> false
                }
                if (handled) swallowUp = code
                handled
            }
            .focusRequester(rootFocus)
            .focusable()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { if (controls) hideOverlays() else showControls() })
            }
    ) {
      Row(Modifier.fillMaxSize()) {
        if (docked) {
            DockPanel(
                state = state,
                list = liveList,
                current = index,
                focus = panelFocus,
                onPick = { i -> index = i; shiftStart = null },
            )
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    keepScreenOn = true
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        message?.let {
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 28.dp)
                    .clip(RoundedCornerShape(10.dp)).background(Color.White)
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) { Text(it, style = Nova.Body.copy(color = Color.Black, fontWeight = FontWeight.SemiBold)) }
        }

        // ---------- bottom control bar ----------
        androidx.compose.animation.AnimatedVisibility(
            visible = controls,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000), Color(0xF2000000))))
                    .padding(start = 40.dp, end = 40.dp, top = 60.dp, bottom = 22.dp)
            ) {
                // Title row
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (channel != null) {
                        Logo(channel, Modifier.size(width = 72.dp, height = 46.dp))
                        Spacer(Modifier.width(14.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        val (small, big, sub) = when (pb) {
                            is Playback.Movie -> Triple("Movie", pb.item.name, pb.item.rating?.let { "★ $it" } ?: "")
                            is Playback.Show -> {
                                val ep = showEpisode
                                Triple(pb.series.name, ep?.title ?: pb.series.name, ep?.let { "Season ${it.season} · Episode ${it.number}" } ?: "")
                            }
                            else -> Triple(
                                listOfNotNull(channel?.number?.toString(), channel?.name).joinToString(" ") +
                                    if (channel != null && state.isFavorite(channel.streamId)) "  ★" else "",
                                current?.title ?: channel?.name.orEmpty(),
                                current?.let { "${fmtTime(it.startMs)}–${fmtTime(it.endMs)}" + if (catchup != null) "  ·  Catch-up" else "" }
                                    ?: "No guide from your provider",
                            )
                        }
                        Text(small, style = Nova.Small.copy(color = Color(0xFFC8C8CC)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(big, style = Nova.Title.copy(fontSize = 24.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (sub.isNotEmpty()) Text(sub, style = Nova.Small.copy(color = Color(0xFFC8C8CC)), maxLines = 1)
                        val badges = stats.badges()
                        if (badges.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { badges.forEach { QualityPill(it) } }
                        }
                    }
                    Text(fmtTime(now), style = Nova.Title.copy(fontSize = 20.sp))
                }
                Spacer(Modifier.height(14.dp))

                // Progress row
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val label: String
                    val fraction: Float
                    when {
                        isVod -> {
                            label = "${fmtDur(posMs)} / ${fmtDur(durMs)}"
                            fraction = if (durMs > 0) (posMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f
                        }
                        catchup != null -> {
                            val p = catchup.programme
                            val t = (shiftStart ?: p.startMs) + posMs
                            label = "${fmtTime(t)}  ·  ${fmtTime(p.startMs)}–${fmtTime(p.endMs)}"
                            fraction = ((t - p.startMs).toFloat() / (p.endMs - p.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                        }
                        else -> {
                            val b = pendingBehind ?: behindLive
                            label = if (b < 15_000) "LIVE" else "-${fmtDur(b)}"
                            fraction = if (canRewind) (1f - b.toFloat() / LIVE_REWIND_MAX_MS).coerceIn(0f, 1f) else 1f
                        }
                    }
                    Text(label, style = Nova.Small.copy(color = Color.White, fontWeight = FontWeight.SemiBold), modifier = Modifier.width(170.dp))
                    SeekBar(fraction, Modifier.weight(1f).focusRequester(seekFocus)) { dir -> seekStep(dir) }
                }
                Spacer(Modifier.height(14.dp))

                // Buttons row
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvButton(if (isPlaying) "❚❚" else "▶", { togglePause() }, Modifier.focusRequester(playFocus), selected = true)
                    if (!isVod) {
                        TvButton("Go live", {
                            if (catchup != null) {
                                state.play(listOf(catchup.channel), 0)
                            } else goLive()
                        }, selected = true)
                    }
                    if (isLiveList && !dockable) TvButton("☰  Channels", { channelPanel = true; controls = false }, selected = true)
                    if (dockable) TvButton(if (docked) "⛶  Full screen" else "▤  Show channels", {
                        docked = !docked
                        if (docked) scope.launch { delay(60); runCatching { panelFocus.requestFocus() } }
                    }, selected = true)
                    if (pb is Playback.Show) TvButton("Next episode", { if (!nextEpisode()) toast("This is the last episode.") }, selected = true)
                    Spacer(Modifier.weight(1f))
                    TvButton("ⓘ  Stream info", { infoPanel = !infoPanel }, selected = true)
                    val videoCount = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.sumOf { it.length }
                    if (videoCount > 1) TvButton("Quality ▾", { menu = Menu.Quality }, selected = true)
                    val audioCount = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.sumOf { it.length }
                    if (audioCount > 1) TvButton("Audio ▾", { menu = Menu.Audio }, selected = true)
                    if (tracks.groups.any { it.type == C.TRACK_TYPE_TEXT }) {
                        TvButton(if (subsOn) "Subtitles on ▾" else "Subtitles off ▾", { menu = Menu.Subtitles }, selected = true)
                    }
                    when (pb) {
                        is Playback.Movie -> {
                            val key = "m${pb.item.id}"
                            TvButton(if (state.inMyList(key)) "✓ My list" else "+ My list", { state.toggleMyList(key) }, selected = true)
                        }
                        is Playback.Show -> {
                            val key = "s${pb.series.id}"
                            TvButton(if (state.inMyList(key)) "✓ My list" else "+ My list", { state.toggleMyList(key) }, selected = true)
                        }
                        else -> channel?.let { ch ->
                            TvButton(if (state.isFavorite(ch.streamId)) "★" else "☆", { state.toggleFavorite(ch.streamId) }, selected = true)
                        }
                    }
                }
            }
        }

        // ---------- stream info panel ----------
        if (infoPanel) {
            StreamInfoPanel(stats, Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 24.dp))
        }

        // ---------- track menu ----------
        menu?.let { m ->
            val choices = trackChoices(player, tracks, m)
            LaunchedEffect(m) { delay(30); runCatching { menuFocus.requestFocus() } }
            Column(
                Modifier.align(Alignment.BottomEnd).padding(end = 40.dp, bottom = 90.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Color(0xF2161618))
                    .padding(10.dp).width(260.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    when (m) { Menu.Quality -> "Quality"; Menu.Audio -> "Audio"; Menu.Subtitles -> "Subtitles" },
                    style = Nova.Small.copy(fontSize = 13.sp), modifier = Modifier.padding(6.dp),
                )
                choices.forEachIndexed { i, c ->
                    TvButton(
                        (if (c.selected) "✓  " else "     ") + c.label,
                        { c.apply(); menu = null; showControls() },
                        Modifier.fillMaxWidth().let { if (i == 0) it.focusRequester(menuFocus) else it },
                    )
                }
            }
        }

        // ---------- channel list panel ----------
        if (channelPanel && isLiveList) {
            LaunchedEffect(Unit) { delay(30); runCatching { panelFocus.requestFocus() } }
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = (index - 3).coerceAtLeast(0))
            Box(
                Modifier.align(Alignment.CenterStart).fillMaxHeight().width(380.dp)
                    .background(Color(0xF20B0B0C))
            ) {
                LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 24.dp, horizontal = 14.dp)) {
                    itemsIndexed(liveList, key = { _, c -> c.streamId }) { i, ch ->
                        ChannelRow(
                            channel = ch,
                            favorite = state.isFavorite(ch.streamId),
                            modifier = if (i == index) Modifier.focusRequester(panelFocus) else Modifier,
                            onFocused = {},
                            onClick = { index = i; shiftStart = null; channelPanel = false; hideOverlays() },
                            onLongPress = { state.toggleFavorite(ch.streamId) },
                        )
                    }
                }
            }
        }
        }
      }
    }
}

@Composable
private fun SeekBar(fraction: Float, modifier: Modifier, onStep: (Int) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .height(26.dp)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.nativeKeyEvent.keyCode) {
                    AndroidKey.KEYCODE_DPAD_LEFT -> { onStep(-1); true }
                    AndroidKey.KEYCODE_DPAD_RIGHT -> { onStep(+1); true }
                    else -> false
                }
            }
            .focusable(),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth().height(if (focused) 6.dp else 4.dp)
                .clip(RoundedCornerShape(3.dp)).background(Color(0x55FFFFFF))
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Nova.Accent))
        }
        Box(Modifier.fillMaxWidth(fraction.coerceAtLeast(0.01f))) {
            Box(
                Modifier.align(Alignment.CenterEnd).size(if (focused) 18.dp else 12.dp)
                    .clip(CircleShape).background(Color.White)
            )
        }
    }
}

@OptIn(UnstableApi::class)
private fun trackChoices(player: ExoPlayer, tracks: Tracks, menu: Menu): List<TrackChoice> {
    val type = when (menu) {
        Menu.Quality -> C.TRACK_TYPE_VIDEO
        Menu.Audio -> C.TRACK_TYPE_AUDIO
        Menu.Subtitles -> C.TRACK_TYPE_TEXT
    }
    val params = player.trackSelectionParameters
    val hasOverride = params.overrides.keys.any { it.type == type }
    val out = mutableListOf<TrackChoice>()
    when (menu) {
        Menu.Quality -> out += TrackChoice("Auto", !hasOverride) {
            player.trackSelectionParameters = params.buildUpon().clearOverridesOfType(type).build()
        }
        Menu.Subtitles -> out += TrackChoice("Off", tracks.groups.none { it.type == type && it.isSelected }) {
            player.trackSelectionParameters = params.buildUpon()
                .clearOverridesOfType(type).setTrackTypeDisabled(type, true).build()
        }
        Menu.Audio -> {}
    }
    tracks.groups.filter { it.type == type }.forEach { g ->
        for (i in 0 until g.length) {
            if (!g.isTrackSupported(i)) continue
            val f = g.getTrackFormat(i)
            val lang = f.language?.takeIf { it != "und" }?.let { Locale(it).displayLanguage.ifBlank { it } }
            val label = when (menu) {
                Menu.Quality -> if (f.height > 0) "${f.height}p" else (f.label ?: "Video ${i + 1}")
                else -> listOfNotNull(f.label, lang).distinct().joinToString(" · ").ifBlank { "Track ${i + 1}" }
            }
            val selected = g.isTrackSelected(i) && (menu != Menu.Quality || hasOverride)
            out += TrackChoice(label, selected) {
                player.trackSelectionParameters = params.buildUpon()
                    .setTrackTypeDisabled(type, false)
                    .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                    .build()
            }
        }
    }
    return out
}

fun fmtDur(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%d:%02d", m, sec)
}

@Composable
private fun QualityPill(text: String) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x33FFFFFF))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) { Text(text, style = Nova.Small.copy(color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)) }
}

@Composable
private fun StreamInfoPanel(s: StreamStats, modifier: Modifier) {
    Column(
        modifier.width(330.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xE6111114)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Stream info", style = Nova.Title.copy(fontSize = 18.sp))
        Spacer(Modifier.height(6.dp))
        InfoHeader("Picture", s.pictureVerdict)
        InfoLine("Resolution", if (s.height > 0) "${s.width} × ${s.height}  (${s.resolutionName})" else "—")
        InfoLine("Frame rate", s.fpsLabel?.let { it + if (s.fpsMeasured) "  (measured)" else "" } ?: "—")
        InfoLine("Codec", listOfNotNull(s.videoCodec, s.hdr).joinToString(" · ").ifEmpty { "—" })
        if (s.videoKbps > 0) InfoLine("Video bitrate", kbpsLabel(s.videoKbps))
        InfoLine("Dropped frames", s.dropped.toString())
        Spacer(Modifier.height(8.dp))
        InfoHeader("Sound", s.soundVerdict)
        InfoLine("Format", s.audioCodec ?: "—")
        InfoLine("Channels", s.channelLabel ?: "—")
        InfoLine("Sample rate", if (s.sampleRate > 0) "${s.sampleRate / 1000.0} kHz".replace(".0 ", " ") else "—")
        if (s.audioKbps > 0) InfoLine("Audio bitrate", kbpsLabel(s.audioKbps))
        Spacer(Modifier.height(8.dp))
        InfoHeader("Connection", null)
        InfoLine("Receiving", if (s.networkKbps > 0) kbpsLabel(s.networkKbps) else "—")
        InfoLine("Buffered", "${s.bufferMs / 1000} s")
        Spacer(Modifier.height(6.dp))
        Text("Press Back to close", style = Nova.Small.copy(fontSize = 11.sp))
    }
}

@Composable
private fun InfoHeader(title: String, verdict: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Nova.Body.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
        if (verdict != null) {
            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Nova.Accent).padding(horizontal = 7.dp, vertical = 2.dp)) {
                Text(verdict, style = Nova.Small.copy(color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 11.sp))
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row {
        Text(label, style = Nova.Small.copy(fontSize = 13.sp), modifier = Modifier.width(120.dp))
        Text(value, style = Nova.Body.copy(fontSize = 13.sp))
    }
}

private fun kbpsLabel(k: Int): String =
    if (k >= 1000) String.format(Locale.US, "%.1f Mbps", k / 1000f) else "$k kbps"

/** Theater layout: the channel list docked on the left of the video, with a filter box. */
@Composable
private fun DockPanel(
    state: AppState,
    list: List<Channel>,
    current: Int,
    focus: FocusRequester,
    onPick: (Int) -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    val shown = remember(filter, list) {
        val q = filter.trim()
        if (q.isEmpty()) list.indices.toList() else list.indices.filter { list[it].name.contains(q, ignoreCase = true) }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (shown.indexOf(current) - 3).coerceAtLeast(0))
    val groupName = list.getOrNull(current)?.categoryId?.let { id -> state.categories.firstOrNull { it.id == id }?.name } ?: "Channels"
    Column(Modifier.width(300.dp).fillMaxHeight().background(Nova.Surface).padding(top = 16.dp)) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(groupName, style = Nova.Body.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp), maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("${list.size}", style = Nova.Small)
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            singleLine = true,
            placeholder = { Text("⌕  Filter channels", color = Nova.Dim, fontSize = 13.sp) },
            textStyle = Nova.Body.copy(fontSize = 13.sp),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(50.dp),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.White, unfocusedBorderColor = Nova.Line,
                focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Color.White,
            ),
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(state = listState, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {
            items(shown.size, key = { list[shown[it]].streamId }) { k ->
                val i = shown[k]
                val ch = list[i]
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (i == current) Nova.Accent.copy(alpha = 0.28f) else Color.Transparent)
                ) {
                    if (i == current) Box(Modifier.align(Alignment.CenterStart).width(3.dp).height(30.dp).background(Nova.Accent))
                    ChannelRow(
                        channel = ch,
                        favorite = state.isFavorite(ch.streamId),
                        modifier = if (i == current) Modifier.focusRequester(focus) else Modifier,
                        onFocused = {},
                        onClick = { onPick(i) },
                        onLongPress = { state.toggleFavorite(ch.streamId) },
                    )
                }
            }
        }
    }
}
