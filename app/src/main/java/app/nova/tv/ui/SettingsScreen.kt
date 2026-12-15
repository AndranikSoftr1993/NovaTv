package app.nova.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nova.tv.AppState
import app.nova.tv.Screen
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(state: AppState) {
    BackHandler { state.screen = Screen.Home }
    var hasPin by remember { mutableStateOf(state.store.hasPin) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = Nova.Title.copy(fontSize = 28.sp))
        Spacer(Modifier.height(4.dp))

        // Account
        Text("Account", style = Nova.Small.copy(fontSize = 13.sp))
        val acc = state.account
        val host = state.api?.baseUrl?.host ?: "—"
        Text("Server  $host", style = Nova.Body)
        if (acc != null) {
            val exp = acc.expiresAtMs?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) } ?: "No expiry"
            Text("Subscription  ${acc.status} · expires $exp" +
                (acc.maxConnections?.let { " · $it connection(s)" } ?: ""), style = Nova.Body)
        }
        Text("${state.channels.size} channels · ${state.favorites.size} favorites", style = Nova.Body)

        Spacer(Modifier.height(10.dp))
        Text("Security", style = Nova.Small.copy(fontSize = 13.sp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvButton(
                if (hasPin) "Change PIN" else "Set a PIN",
                { state.screen = Screen.SetPin },
                Modifier.focusRequester(first),
                selected = true,
            )
            if (hasPin) {
                TvButton("Remove PIN", { state.store.clearPin(); hasPin = false })
            }
        }
        Text(
            "With a PIN, the app asks for it every time it opens or comes back from the background.",
            style = Nova.Small,
        )

        Spacer(Modifier.height(10.dp))
        Text("Channels", style = Nova.Small.copy(fontSize = 13.sp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvButton("Reload channel list", { state.screen = Screen.Loading })
            TvButton(
                if (confirmSignOut) "Press again to sign out and erase everything" else "Sign out",
                { if (confirmSignOut) state.signOut() else confirmSignOut = true },
                danger = true,
            )
        }

        Spacer(Modifier.weight(1f))
        Text(
            "Your server, username, password and favorites are encrypted with a key kept in this TV's secure hardware. " +
                "Nothing is backed up or sent anywhere except to your provider. No ads, no tracking.",
            style = Nova.Small,
            modifier = Modifier.width(720.dp),
        )
    }
}
