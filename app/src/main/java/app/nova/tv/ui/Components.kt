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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "btn")
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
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

/** Focus "lift": a small, animated zoom used on cards and rows. */
@Composable
fun focusScale(focused: Boolean, amount: Float = 1.05f): Float {
    val s by animateFloatAsState(if (focused) amount else 1f, label = "lift")
    return s
}
