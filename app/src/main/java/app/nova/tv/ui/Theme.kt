package app.nova.tv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The three ways the app can be laid out. */
enum class UiStyle(val title: String, val blurb: String) {
    Classic("Classic", "Side menu, channel list with a preview on the right."),
    Cinema("Cinema", "Menu across the top, big channel tiles and artwork."),
    Compact("Compact", "Side menu with labels, dense list that fits more channels."),
    Theater("Theater", "Top bar with search, category sidebar, channel cards, docked player."),
    Studio("Live & Media", "Live and Media modes, your own lists, live previews, full guide."),
}

class Tone(val name: String, val bg: Color, val surface: Color, val surface2: Color, val line: Color)
class Accent(val name: String, val color: Color)
class Preset(val name: String, val tone: Int, val accent: Int)

object Themes {
    val tones = listOf(
        Tone("OLED black", Color(0xFF000000), Color(0xFF141416), Color(0xFF1F1F23), Color(0xFF2C2C31)),
        Tone("Graphite", Color(0xFF0F1013), Color(0xFF191A1F), Color(0xFF24262C), Color(0xFF33353D)),
        Tone("Midnight", Color(0xFF060A14), Color(0xFF0F1626), Color(0xFF182136), Color(0xFF243049)),
        Tone("Forest", Color(0xFF050E0A), Color(0xFF0D1A14), Color(0xFF15261E), Color(0xFF20372B)),
        Tone("Plum", Color(0xFF0C0711), Color(0xFF181020), Color(0xFF23182E), Color(0xFF33243F)),
    )
    val accents = listOf(
        Accent("Red", Color(0xFFE5484D)),
        Accent("Orange", Color(0xFFF76B15)),
        Accent("Amber", Color(0xFFFFB224)),
        Accent("Green", Color(0xFF30A46C)),
        Accent("Teal", Color(0xFF12A594)),
        Accent("Blue", Color(0xFF3E63DD)),
        Accent("Violet", Color(0xFF8E4EC6)),
        Accent("Pink", Color(0xFFD6409F)),
    )
    val presets = listOf(
        Preset("Classic red", 0, 0),
        Preset("Ocean", 2, 4),
        Preset("Forest", 3, 3),
        Preset("Sunset", 1, 1),
        Preset("Royal", 4, 6),
        Preset("Electric", 0, 5),
    )
}

/** Current look. Everything reads these getters, so changing them restyles the app instantly. */
object Nova {
    var tone by mutableStateOf(0)
    var accent by mutableStateOf(0)
    var style by mutableStateOf(UiStyle.Classic)

    private val t get() = Themes.tones[tone.coerceIn(0, Themes.tones.lastIndex)]

    val Bg get() = t.bg
    val Surface get() = t.surface
    val Surface2 get() = t.surface2
    val Line get() = t.line
    val Text = Color(0xFFFFFFFF)
    val Muted = Color(0xFF9A9AA2)
    val Dim = Color(0xFF64646D)
    val Accent get() = Themes.accents[accent.coerceIn(0, Themes.accents.lastIndex)].color
    /** Dark wash of the accent for hero backgrounds. */
    val Hero get() = lerp(Bg, Accent, 0.30f)
    val Star = Color(0xFFFFC53D)
    val FocusBg = Color(0xFFFFFFFF)
    val FocusText = Color(0xFF000000)

    /** Corner radius for cards: rounder in Cinema. */
    val Radius: Dp get() = when (style) { UiStyle.Cinema -> 16.dp; UiStyle.Compact -> 8.dp; else -> 12.dp }

    val Title get() = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Text, letterSpacing = (-0.3).sp)
    val Body get() = TextStyle(fontSize = 14.sp, color = Text)
    val Small get() = TextStyle(fontSize = 12.sp, color = Muted)

    fun encode() = "$tone,$accent,${style.name}"

    fun decode(s: String?) {
        val parts = s?.split(',') ?: return
        parts.getOrNull(0)?.toIntOrNull()?.let { tone = it.coerceIn(0, Themes.tones.lastIndex) }
        parts.getOrNull(1)?.toIntOrNull()?.let { accent = it.coerceIn(0, Themes.accents.lastIndex) }
        parts.getOrNull(2)?.let { n -> UiStyle.entries.firstOrNull { it.name == n }?.let { style = it } }
    }
}
