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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.nova.tv.AppState
import app.nova.tv.Screen
import app.nova.tv.data.Programme
import app.nova.tv.data.XtreamApi
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(state: AppState) {
    val context = LocalContext.current
    val api = state.api ?: run { state.screen = Screen.Home; return }
    val list = state.playList
    if (list.isEmpty()) { state.screen = Screen.Home; return }

    var index by remember { mutableIntStateOf(state.playIndex.coerceIn(0, list.lastIndex)) }
    val channel = list[index]

    var message by remember { mutableStateOf<String?>(null) }
    var infoVisible by remember { mutableStateOf(true) }
    var infoTick by remember { mutableIntStateOf(0) }
    var retries by remember { mutableIntStateOf(0) }
    var retryTick by remember { mutableIntStateOf(0) }
    var epg by remember { mutableStateOf<List<Programme>>(emptyList()) }

    val player = remember {
        val dataSource = OkHttpDataSource.Factory(XtreamApi.client)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(dataSource))
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(15_000, 50_000, 1_500, 3_000)
                    .build()
            )
            .build()
            .apply { playWhenReady = true }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition(); player.prepare(); return
                }
                retries += 1
                if (retries <= 3) {
                    message = "Stream stopped. Reconnecting ($retries of 3)…"
                    retryTick += 1
                } else {
                    message = "This channel isn't playing right now. Try another one."
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) { message = null; retries = 0 }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Start (or switch to) the current channel.
    LaunchedEffect(channel.streamId) {
        state.playIndex = index
        state.focusedStreamId = channel.streamId
        state.markWatched(channel.streamId)
        retries = 0; message = null
        player.setMediaItem(MediaItem.fromUri(api.streamUrl(channel.streamId)))
        player.prepare()
        infoVisible = true; infoTick += 1
        epg = emptyList()
        epg = state.epg(channel.streamId)
    }

    // Automatic reconnect after a stall or error.
    LaunchedEffect(retryTick) {
        if (retryTick == 0) return@LaunchedEffect
        delay(2_000L * retries)
        player.prepare()
        player.play()
    }

    // Hide the channel banner after a few seconds.
    LaunchedEffect(infoTick) {
        delay(4_500)
        infoVisible = false
    }

    BackHandler {
        if (infoVisible) infoVisible = false else state.screen = Screen.Home
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    fun zap(delta: Int) {
        index = (index + delta + list.size) % list.size
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.nativeKeyEvent.keyCode) {
                    AndroidKey.KEYCODE_DPAD_UP, AndroidKey.KEYCODE_CHANNEL_UP -> { zap(-1); true }
                    AndroidKey.KEYCODE_DPAD_DOWN, AndroidKey.KEYCODE_CHANNEL_DOWN -> { zap(+1); true }
                    AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_INFO -> {
                        infoVisible = true; infoTick += 1; true
                    }
                    AndroidKey.KEYCODE_MENU, AndroidKey.KEYCODE_BOOKMARK -> {
                        state.toggleFavorite(channel.streamId); infoVisible = true; infoTick += 1; true
                    }
                    AndroidKey.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (player.isPlaying) player.pause() else player.play(); true
                    }
                    else -> false
                }
            }
            .focusable()
            // Touch: tap shows the banner, swipe up/down changes channel.
            .pointerInput(Unit) {
                detectTapGestures(onTap = { infoVisible = true; infoTick += 1 })
            }
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total < -120f) zap(+1) else if (total > 120f) zap(-1)
                        total = 0f
                    },
                    onVerticalDrag = { _, dy -> total += dy },
                )
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                    )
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

        AnimatedVisibility(
            visible = infoVisible,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 40.dp, bottom = 32.dp),
        ) {
            val now = System.currentTimeMillis()
            val current = epg.firstOrNull { it.startMs <= now && it.endMs > now }
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xE6101012))
                    .padding(14.dp).widthIn(max = 560.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Logo(channel, Modifier.size(width = 84.dp, height = 52.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        "${channel.number}" + if (state.isFavorite(channel.streamId)) "  ★" else "",
                        style = Nova.Small.copy(color = Nova.Muted),
                    )
                    Text(channel.name, style = Nova.Title.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        current?.let { "${fmtTime(it.startMs)}–${fmtTime(it.endMs)}  ${it.title}" }
                            ?: "No guide from your provider",
                        style = Nova.Small.copy(color = Color(0xFFC8C8CC)),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row {
                        KeyHint("▲▼", "Channels")
                        KeyHint("Menu", "Favorite")
                        KeyHint("Back", "List")
                    }
                }
            }
        }
    }
}
