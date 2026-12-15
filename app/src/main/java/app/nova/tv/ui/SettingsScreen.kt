package app.nova.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nova.tv.AppState
import app.nova.tv.Screen
import app.nova.tv.Section
import app.nova.tv.data.Profile
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(state: AppState) {
    BackHandler { state.openSection(Section.Home) }
    var hasPin by remember { mutableStateOf(state.store.hasPin) }
    var confirmSignOut by remember { mutableStateOf(false) }
    // Profile editor: null = closed, id 0 = new profile.
    var editing by remember { mutableStateOf<Profile?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val kids = state.isKids

    fun switchProfile() {
        if (kids && state.store.hasPin) {
            state.unlockTarget = Screen.Profiles
            state.screen = Screen.Locked
        } else {
            state.screen = Screen.Profiles
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 64.dp, top = 32.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Settings", style = Nova.Title.copy(fontSize = 28.sp)) }

        // ---------- profile ----------
        item {
            val p = state.profile
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (p != null) Avatar(p, 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p?.name ?: "", style = Nova.Title.copy(fontSize = 20.sp))
                    Text(if (kids) "Kids profile: only children's categories are shown." else "Your favorites, history, list and progress are kept per profile.", style = Nova.Small)
                }
                TvButton("Switch profile", { switchProfile() }, selected = true)
            }
        }

        if (!kids) {
            item { SectionTitle("Profiles  ${state.profiles.size} of ${AppState.MAX_PROFILES}") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.profiles.forEach { p ->
                        TvButton(p.name + if (p.kids) " · kids" else "", { editing = p; confirmDelete = false }, selected = editing?.id == p.id)
                    }
                    if (state.profiles.size < AppState.MAX_PROFILES) {
                        TvButton("+ Add profile", { editing = Profile(0, "", 0, false); confirmDelete = false }, selected = editing?.id == 0)
                    }
                }
            }
            editing?.let { e ->
                item { ProfileEditor(state, e, confirmDelete, onConfirmDelete = { confirmDelete = it }) { editing = null } }
            }
        }

        if (!kids) {
            // ---------- security ----------
            item { SectionTitle("Security") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton(if (hasPin) "Change PIN" else "Set a PIN", { state.screen = Screen.SetPin }, selected = true)
                    if (hasPin) TvButton("Remove PIN", { state.store.clearPin(); hasPin = false })
                }
            }
            item {
                Text(
                    "With a PIN, the app asks for it every time it opens or comes back from the background, " +
                        "and kids profiles can't leave their profile without it.",
                    style = Nova.Small,
                )
            }

            // ---------- account ----------
            item { SectionTitle("Account") }
            item {
                val acc = state.account
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Server  ${state.api?.baseUrl?.host ?: "—"}", style = Nova.Body)
                    if (acc != null) {
                        val exp = acc.expiresAtMs?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) } ?: "No expiry"
                        Text(
                            "Subscription  ${acc.status} · expires $exp" + (acc.maxConnections?.let { " · $it connection(s)" } ?: ""),
                            style = Nova.Body,
                        )
                    }
                    Text(
                        "${state.channels.size} channels" +
                            (if (state.mediaLoaded) " · ${state.vod.size} movies · ${state.series.size} series" else "") +
                            " · ${state.favorites.size} favorites",
                        style = Nova.Body,
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton("Reload channel list", { state.screen = Screen.Loading })
                    TvButton(
                        if (confirmSignOut) "Press again to sign out and erase everything" else "Sign out",
                        { if (confirmSignOut) state.signOut() else confirmSignOut = true },
                        danger = true,
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
        item {
            Text(
                "Your server, username, password, profiles, favorites and history are encrypted with a key kept in this " +
                    "TV's secure hardware. Nothing is backed up or sent anywhere except to your provider. No ads, no tracking.",
                style = Nova.Small,
                modifier = Modifier.width(720.dp),
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, style = Nova.Small.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun ProfileEditor(
    state: AppState,
    profile: Profile,
    confirmDelete: Boolean,
    onConfirmDelete: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    var name by remember(profile.id) { mutableStateOf(profile.name) }
    var kids by remember(profile.id) { mutableStateOf(profile.kids) }
    val isNew = profile.id == 0

    Column(
        Modifier.padding(top = 4.dp).width(520.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(20) },
            singleLine = true,
            label = { Text("Name") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.White, unfocusedBorderColor = Nova.Line,
                focusedLabelColor = Color.White, unfocusedLabelColor = Nova.Muted,
                focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Color.White,
            ),
        )
        ToggleRow(kids, "Kids profile", "Shows only children's channels, movies and series.") { kids = !kids }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvButton(if (isNew) "Create profile" else "Save", {
                if (isNew) state.addProfile(name, kids)
                else state.updateProfile(profile.copy(name = name.trim().ifEmpty { profile.name }, kids = kids))
                onClose()
            }, selected = true)
            TvButton("Cancel", onClose)
            if (!isNew && state.profiles.size > 1) {
                TvButton(
                    if (confirmDelete) "Press again to delete ${profile.name}" else "Delete",
                    { if (confirmDelete) { state.deleteProfile(profile); onClose() } else onConfirmDelete(true) },
                    danger = true,
                )
            }
        }
    }
}
