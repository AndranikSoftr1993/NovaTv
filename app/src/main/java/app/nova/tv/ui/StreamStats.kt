package app.nova.tv.ui

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** What we know about the stream that's playing right now. */
data class StreamStats(
    val width: Int = 0,
    val height: Int = 0,
    val fps: Float = 0f,
    val fpsMeasured: Boolean = false,
    val videoCodec: String? = null,
    val hdr: String? = null,
    val videoKbps: Int = 0,
    val audioCodec: String? = null,
    val channels: Int = 0,
    val sampleRate: Int = 0,
    val audioKbps: Int = 0,
    val networkKbps: Int = 0,
    val dropped: Int = 0,
    val bufferMs: Long = 0,
) {
    val known get() = height > 0 || audioCodec != null

    val resolution: String? get() = when {
        height <= 0 -> null
        height >= 2000 -> "4K"
        height >= 1400 -> "1440p"
        height >= 1000 -> "1080p"
        height >= 700 -> "720p"
        else -> "${height}p"
    }
    val resolutionName: String? get() = when {
        height <= 0 -> null
        height >= 2000 -> "Ultra HD"
        height >= 1000 -> "Full HD"
        height >= 700 -> "HD"
        else -> "SD"
    }
    val fpsLabel: String? get() = fps.takeIf { it > 1f }?.let { f ->
        val nice = listOf(23.976f, 24f, 25f, 29.97f, 30f, 50f, 59.94f, 60f).minByOrNull { abs(it - f) }!!
        val v = if (abs(nice - f) < (if (fpsMeasured) 1.5f else 0.05f)) nice else f
        (if (v % 1f == 0f) v.roundToInt().toString() else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')) + " fps"
    }
    val channelLabel: String? get() = when (channels) {
        0 -> null
        1 -> "Mono"
        2 -> "Stereo"
        6 -> "5.1"
        8 -> "7.1"
        else -> "$channels ch"
    }

    /** Short pills for the control bar. */
    fun badges(): List<String> = listOfNotNull(
        resolution, fpsLabel, hdr, videoCodec,
        listOfNotNull(channelLabel, audioCodec).joinToString(" ").ifBlank { null },
    )

    /** Compact text stored per channel and shown in lists, e.g. "1080p · 50 fps · 5.1". */
    fun shortBadge(): String = listOfNotNull(resolution, fpsLabel, hdr, channelLabel).joinToString(" · ")

    /** Simple verdicts so non-technical users can read the numbers. */
    val pictureVerdict: String get() = when {
        height <= 0 -> "Unknown"
        height >= 2000 -> "Excellent"
        height >= 1000 && fps >= 49f -> "Excellent"
        height >= 1000 -> "Very good"
        height >= 700 -> "Good"
        else -> "Basic"
    }
    val soundVerdict: String get() = when {
        audioCodec == null -> "Unknown"
        channels >= 6 -> "Surround"
        audioKbps in 1..95 -> "Basic"
        else -> "Good"
    }
}

fun videoCodecName(mime: String?): String? = when (mime) {
    null -> null
    "video/avc" -> "H.264"
    "video/hevc" -> "HEVC"
    "video/av01" -> "AV1"
    "video/x-vnd.on2.vp9" -> "VP9"
    "video/mpeg2" -> "MPEG-2"
    "video/mp4v-es" -> "MPEG-4"
    else -> mime.substringAfter('/').uppercase()
}

fun audioCodecName(mime: String?): String? = when (mime) {
    null -> null
    "audio/mp4a-latm" -> "AAC"
    "audio/ac3" -> "Dolby Digital"
    "audio/eac3" -> "Dolby Digital+"
    "audio/eac3-joc" -> "Dolby Atmos"
    "audio/ac4" -> "AC-4"
    "audio/mpeg" -> "MP3"
    "audio/mpeg-L2" -> "MP2"
    "audio/opus" -> "Opus"
    "audio/true-hd" -> "Dolby TrueHD"
    "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
    else -> mime.substringAfter('/').uppercase()
}

private fun kbps(f: Format?): Int {
    if (f == null) return 0
    val b = listOf(f.averageBitrate, f.bitrate, f.peakBitrate).firstOrNull { it != Format.NO_VALUE && it > 0 } ?: return 0
    return b / 1000
}

/**
 * Reads the formats ExoPlayer reports. When the stream doesn't declare its frame
 * rate (common for MPEG-TS), [measuredFps] from rendered frames is used instead.
 */
@OptIn(UnstableApi::class)
fun readStats(player: ExoPlayer, measuredFps: Float, networkKbps: Int): StreamStats {
    val v = player.videoFormat
    val a = player.audioFormat
    val declared = v?.frameRate?.takeIf { it != Format.NO_VALUE.toFloat() && it > 0f }
    val hdr = when (v?.colorInfo?.colorTransfer) {
        C.COLOR_TRANSFER_ST2084 -> "HDR10"
        C.COLOR_TRANSFER_HLG -> "HLG"
        else -> null
    }
    val counters = player.videoDecoderCounters
    counters?.ensureUpdated()
    return StreamStats(
        width = v?.width?.takeIf { it > 0 } ?: 0,
        height = v?.height?.takeIf { it > 0 } ?: 0,
        fps = declared ?: measuredFps,
        fpsMeasured = declared == null,
        videoCodec = videoCodecName(v?.sampleMimeType),
        hdr = hdr,
        videoKbps = kbps(v),
        audioCodec = audioCodecName(a?.sampleMimeType),
        channels = a?.channelCount?.takeIf { it > 0 } ?: 0,
        sampleRate = a?.sampleRate?.takeIf { it > 0 } ?: 0,
        audioKbps = kbps(a),
        networkKbps = networkKbps,
        dropped = counters?.droppedBufferCount ?: 0,
        bufferMs = player.totalBufferedDuration,
    )
}
