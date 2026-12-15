package app.nova.tv.ui

import android.view.KeyEvent as AndroidKey
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import app.nova.tv.AppState
import app.nova.tv.Screen

enum class PinMode { Unlock, Set }

private const val PIN_LENGTH = 4

@Composable
fun PinScreen(state: AppState, mode: PinMode) {
    var digits by remember { mutableStateOf("") }
    var firstEntry by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmWipe by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    if (mode == PinMode.Set) BackHandler { state.section = app.nova.tv.Section.Settings; state.screen = Screen.Home }

    fun submit(pin: String) {
        when (mode) {
            PinMode.Unlock -> {
                val wait = state.store.pinLockRemainingMs()
                if (wait > 0) {
                    error = "Too many wrong tries. Wait ${(wait / 1000) + 1} s."
                } else if (state.store.checkPin(pin)) {
                    val target = state.unlockTarget
                    state.unlockTarget = null
                    state.screen = when {
                        state.channels.isEmpty() -> Screen.Loading
                        target != null -> target
                        state.profile == null -> Screen.Profiles
                        else -> Screen.Home
                    }
                } else {
                    val w = state.store.pinLockRemainingMs()
                    error = if (w > 0) "Wrong PIN. Locked for ${(w / 1000) + 1} s." else "Wrong PIN."
                }
            }
            PinMode.Set -> {
                val first = firstEntry
                if (first == null) {
                    firstEntry = pin; error = null
                } else if (first == pin) {
                    state.store.setPin(pin)
                    state.section = app.nova.tv.Section.Settings
                    state.screen = Screen.Home
                } else {
                    firstEntry = null; error = "The PINs didn't match. Start again."
                }
            }
        }
        digits = ""
    }

    fun press(d: String) {
        if (digits.length >= PIN_LENGTH) return
        digits += d
        if (digits.length == PIN_LENGTH) submit(digits)
    }

    val title = when {
        mode == PinMode.Unlock -> "Enter your PIN"
        firstEntry == null -> "Choose a 4-digit PIN"
        else -> "Enter the PIN again"
    }

    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val code = e.nativeKeyEvent.keyCode
            when (code) {
                in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9 -> { press((code - AndroidKey.KEYCODE_0).toString()); true }
                AndroidKey.KEYCODE_DEL -> { digits = digits.dropLast(1); true }
                else -> false
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = Nova.Title)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(PIN_LENGTH) { i ->
                    Box(
                        Modifier.size(14.dp).clip(CircleShape)
                            .background(if (i < digits.length) Nova.Text else Nova.Line)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(error ?: " ", style = Nova.Body.copy(color = Nova.Accent))
            Spacer(Modifier.height(14.dp))

            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", ""))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { key ->
                            val m = Modifier.width(76.dp).let { if (key == "5") it.focusRequester(focus) else it }
                            when (key) {
                                "" -> Spacer(Modifier.width(76.dp))
                                "⌫" -> TvButton(key, { digits = digits.dropLast(1) }, m)
                                else -> TvButton(key, { press(key) }, m)
                            }
                        }
                    }
                }
            }

            if (mode == PinMode.Unlock) {
                Spacer(Modifier.height(26.dp))
                TvButton(
                    if (confirmWipe) "Press again to sign out and erase everything" else "Forgot PIN? Sign out",
                    {
                        if (confirmWipe) state.signOut() else confirmWipe = true
                    },
                    danger = true,
                )
            }
        }
    }
}
