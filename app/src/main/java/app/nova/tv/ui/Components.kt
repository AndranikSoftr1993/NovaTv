package app.nova.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Nova {
    val Bg = Color(0xFF000000)
    val Surface = Color(0xFF141416)
    val Surface2 = Color(0xFF1F1F23)
    val Line = Color(0xFF2C2C31)
    val Text = Color(0xFFFFFFFF)
    val Muted = Color(0xFF8E8E95)
    val Dim = Color(0xFF5E5E66)
    val Accent = Color(0xFFE5484D)
    val Star = Color(0xFFFFC53D)
    val FocusBg = Color(0xFFFFFFFF)
    val FocusText = Color(0xFF000000)

    val Title = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Text)
    val Body = TextStyle(fontSize = 14.sp, color = Text)
    val Small = TextStyle(fontSize = 12.sp, color = Muted)
}

/** A pill button that turns white when the remote focuses it. */
@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    danger: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val bg = when {
        focused -> Nova.FocusBg
        selected -> Nova.Surface2
        else -> Color.Transparent
    }
    val fg = when {
        focused -> if (danger) Nova.Accent else Nova.FocusText
        selected -> Nova.Text
        danger -> Nova.Accent
        else -> Nova.Muted
    }
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, if (focused || selected) Color.Transparent else Nova.Line, RoundedCornerShape(50))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Nova.Body.copy(color = fg, fontWeight = FontWeight.Medium))
    }
}

/** Small key-cap hint like the "OK  Watch" labels in the design. */
@Composable
fun KeyHint(key: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .border(1.dp, Nova.Dim, RoundedCornerShape(5.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) { Text(key, style = Nova.Small.copy(color = Nova.Text, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)) }
        Text("  $label", style = Nova.Small)
        Box(Modifier.size(14.dp))
    }
}
