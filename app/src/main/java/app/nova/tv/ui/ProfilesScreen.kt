package app.nova.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nova.tv.AppState
import app.nova.tv.Screen
import app.nova.tv.data.Profile
import kotlinx.coroutines.delay

private val AVATARS = listOf(
    listOf(Color(0xFF6E6E78), Color(0xFF3A3A40)),
    listOf(Color(0xFF8E5CF7), Color(0xFF5B2DC9)),
    listOf(Color(0xFF55C2E0), Color(0xFF1E6F9C)),
    listOf(Color(0xFF2B3A67), Color(0xFF151C36)),
    listOf(Color(0xFFF2994A), Color(0xFFC0392B)),
    listOf(Color(0xFF3CC48A), Color(0xFF1A7A55)),
)

@Composable
fun Avatar(p: Profile, size: Dp, focused: Boolean = false) {
    val colors = AVATARS[p.color.mod(AVATARS.size)]
    Box(
        Modifier
            .size(size)
            .border(if (focused) 4.dp else 0.dp, if (focused) Color.White else Color.Transparent, CircleShape)
            .padding(if (focused) 6.dp else 0.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            p.name.trim().take(1).uppercase().ifEmpty { "?" },
            style = Nova.Title.copy(fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.ExtraBold),
        )
    }
}

@Composable
fun ProfilesScreen(state: AppState) {
    var remember by remember { mutableStateOf(state.store.rememberedProfile != null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Who's watching?", style = Nova.Title.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold))
            Spacer(Modifier.height(32.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                state.profiles.forEachIndexed { i, p ->
                    ProfileTile(p, if (i == 0) Modifier.focusRequester(first) else Modifier) {
                        state.store.rememberedProfile = if (remember) p.id else null
                        state.selectProfile(p)
                        state.screen = Screen.Home
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
            Box(Modifier.width(360.dp)) {
                ToggleRow(remember, "Remember on this TV", "Skip this screen next time.") { remember = !remember }
            }
        }
    }
}

@Composable
private fun ProfileTile(p: Profile, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(
        modifier.clickable(interactionSource = source, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Avatar(p, 104.dp, focused)
        Spacer(Modifier.height(10.dp))
        Text(p.name, style = Nova.Body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (focused) Color.White else Nova.Muted))
        if (p.kids) {
            Box(
                Modifier.padding(top = 4.dp).clip(RoundedCornerShape(4.dp)).background(Nova.Surface2)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            ) { Text("KIDS", style = Nova.Small.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold)) }
        }
    }
}
