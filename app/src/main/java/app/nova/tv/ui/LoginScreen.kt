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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nova.tv.AppState
import app.nova.tv.data.Credentials
import app.nova.tv.data.XtreamException
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(state: AppState) {
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var cleartext by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.width(440.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Nova TV", style = Nova.Title.copy(fontSize = 30.sp))
            Text("Sign in with the Xtream Codes details from your provider.", style = Nova.Small.copy(fontSize = 14.sp))
            Spacer(Modifier.height(4.dp))

            Field("Server address", server, { server = it }, Modifier.focusRequester(first),
                placeholder = "https://provider.example:8080", type = KeyboardType.Uri)
            Field("Username", user, { user = it }, type = KeyboardType.Text)
            Field("Password", pass, { pass = it }, type = KeyboardType.Password, secret = true, last = true)

            ToggleRow(
                checked = cleartext,
                title = "Allow unencrypted connection",
                subtitle = "Only for providers without an https:// address. Your password is sent in plain text.",
                onToggle = { cleartext = !cleartext },
            )

            error?.let { Text(it, style = Nova.Body.copy(color = Nova.Accent)) }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TvButton(
                    text = if (busy) "Signing in…" else "Sign in",
                    selected = true,
                    onClick = {
                        if (busy) return@TvButton
                        if (server.isBlank() || user.isBlank() || pass.isBlank()) {
                            error = "Fill in all three fields."
                            return@TvButton
                        }
                        busy = true; error = null
                        scope.launch {
                            try {
                                state.signIn(Credentials(server.trim(), user.trim(), pass, cleartext))
                                pass = ""
                            } catch (e: XtreamException) {
                                error = e.message
                            } catch (e: Exception) {
                                error = "Sign-in failed. Try again."
                            } finally {
                                busy = false
                            }
                        }
                    },
                )
            }
            Text(
                "Your details are encrypted on this TV and only sent to your provider.",
                style = Nova.Small,
            )
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    type: KeyboardType,
    secret: Boolean = false,
    last: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        placeholder = { if (placeholder.isNotEmpty()) Text(placeholder, color = Nova.Dim) },
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = type,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color.White,
            unfocusedBorderColor = Nova.Line,
            focusedLabelColor = Color.White,
            unfocusedLabelColor = Nova.Muted,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            cursorColor = Color.White,
        ),
    )
}

@Composable
fun ToggleRow(checked: Boolean, title: String, subtitle: String?, onToggle: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) Nova.Surface2 else Color.Transparent)
            .border(1.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(interactionSource = source, indication = null, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 36.dp, height = 20.dp)
                .clip(RoundedCornerShape(50))
                .background(if (checked) Color.White else Nova.Line),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                Modifier.padding(2.dp).size(16.dp).clip(RoundedCornerShape(50))
                    .background(if (checked) Color.Black else Nova.Muted)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = Nova.Body.copy(fontWeight = FontWeight.Medium))
            if (subtitle != null) Text(subtitle, style = Nova.Small)
        }
    }
}

@Composable
fun LoadingScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { state.load() }
    val retry = remember { FocusRequester() }
    val err = state.loadError
    LaunchedEffect(err) { if (err != null) runCatching { retry.requestFocus() } }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (err == null) {
                Text("Loading your channels…", style = Nova.Title)
                Text("Large playlists can take a few seconds.", style = Nova.Small)
            } else {
                Text("Couldn't load channels", style = Nova.Title)
                Text(err, style = Nova.Body.copy(color = Nova.Muted))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton("Try again", { scope.launch { state.load() } }, Modifier.focusRequester(retry), selected = true)
                    TvButton("Sign out", { state.signOut() }, danger = true)
                }
            }
        }
    }
}
