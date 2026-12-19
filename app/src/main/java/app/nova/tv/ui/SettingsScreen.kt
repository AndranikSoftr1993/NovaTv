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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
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

        // ---------- appearance (every profile can pick its own look) ----------
        item { SectionTitle("Layout") }
        item {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(UiStyle.entries.size) { i ->
                    val st = UiStyle.entries[i]
                    LayoutCard(st, Nova.style == st) { Nova.style = st; state.saveTheme() }
                }
            }
        }
        item { SectionTitle("Theme") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Themes.presets.forEach { p ->
                    PresetChip(p, Nova.tone == p.tone && Nova.accent == p.accent) {
                        Nova.tone = p.tone; Nova.accent = p.accent; state.saveTheme()
                    }
                }
            }
        }
        item { SectionTitle("Accent color") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Themes.accents.forEachIndexed { i, a ->
                    Swatch(a.color, a.name, Nova.accent == i) { Nova.accent = i; state.saveTheme() }
                }
            }
        }
        item { SectionTitle("Background") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Themes.tones.forEachIndexed { i, t ->
                    ToneChip(t, Nova.tone == i) { Nova.tone = i; state.saveTheme() }
                }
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

@Composable
private fun LayoutCard(style: UiStyle, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale = focusScale(focused, 1.05f)
    Column(
        Modifier
            .width(210.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) Color.White else Nova.Surface)
            .border(2.dp, if (selected && !focused) Nova.Accent else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(12.dp),
    ) {
        LayoutSketch(style, focused)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(style.title, style = Nova.Body.copy(fontWeight = FontWeight.Bold, color = if (focused) Color.Black else Color.White))
            if (selected) Text("  ✓", style = Nova.Body.copy(color = if (focused) Color.Black else Nova.Accent, fontWeight = FontWeight.Bold))
        }
        Text(style.blurb, style = Nova.Small.copy(fontSize = 11.sp, color = if (focused) Color.DarkGray else Nova.Muted), maxLines = 2)
    }
}

/** A tiny drawing of each layout so the choice is easy to understand. */
@Composable
private fun LayoutSketch(style: UiStyle, focused: Boolean) {
    val ink = if (focused) Color(0xFF222222) else Color(0xFF3A3A42)
    val hi = Nova.Accent
    Canvas(Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(8.dp)).background(if (focused) Color(0xFFE6E6EA) else Nova.Bg)) {
        val w = size.width
        val h = size.height
        fun r(x: Float, y: Float, ww: Float, hh: Float, c: Color = ink) =
            drawRoundRect(c, Offset(x * w, y * h), Size(ww * w, hh * h), CornerRadius(3f, 3f))
        when (style) {
            UiStyle.Classic -> {
                for (i in 0..4) r(0.04f, 0.2f + i * 0.13f, 0.05f, 0.08f, if (i == 2) hi else ink)
                for (i in 0..5) r(0.15f, 0.1f + i * 0.14f, 0.45f, 0.1f, if (i == 1) hi else ink)
                r(0.66f, 0.1f, 0.3f, 0.35f)
                r(0.66f, 0.52f, 0.25f, 0.06f); r(0.66f, 0.62f, 0.18f, 0.05f)
            }
            UiStyle.Cinema -> {
                for (i in 0..4) r(0.05f + i * 0.13f, 0.07f, 0.1f, 0.07f, if (i == 2) hi else ink)
                for (row in 0..1) for (col in 0..3) r(0.05f + col * 0.235f, 0.25f + row * 0.37f, 0.2f, 0.3f, if (row == 0 && col == 1) hi else ink)
            }
            UiStyle.Compact -> {
                r(0.0f, 0.0f, 0.24f, 1f, if (focused) Color(0xFFD0D0D6) else Nova.Surface)
                for (i in 0..5) r(0.03f, 0.08f + i * 0.13f, 0.17f, 0.07f, if (i == 2) hi else ink)
                for (i in 0..8) r(0.28f, 0.06f + i * 0.1f, 0.44f, 0.07f, if (i == 3) hi else ink)
                r(0.76f, 0.06f, 0.2f, 0.25f)
            }
            UiStyle.Theater -> {
                r(0.03f, 0.05f, 0.12f, 0.06f)
                for (i in 0..3) r(0.3f + i * 0.1f, 0.05f, 0.07f, 0.06f, if (i == 1) hi else ink)
                r(0.78f, 0.04f, 0.16f, 0.08f)
                for (i in 0..5) r(0.03f, 0.2f + i * 0.12f, 0.18f, 0.08f, if (i == 2) hi else ink)
                for (row in 0..2) for (col in 0..4) r(0.25f + col * 0.14f, 0.2f + row * 0.26f, 0.12f, 0.22f)
                for (i in 0..7) r(0.95f, 0.2f + i * 0.09f, 0.025f, 0.05f)
            }
            UiStyle.Studio -> {
                r(0.0f, 0.0f, 0.2f, 1f, if (focused) Color(0xFFD0D0D6) else Nova.Surface)
                r(0.03f, 0.05f, 0.06f, 0.06f, hi); r(0.1f, 0.05f, 0.07f, 0.06f)
                for (i in 0..5) r(0.03f, 0.2f + i * 0.11f, 0.14f, 0.06f, if (i == 2) hi else ink)
                for (i in 0..7) r(0.24f, 0.08f + i * 0.11f, 0.4f, 0.08f, if (i == 1) hi else ink)
                r(0.68f, 0.08f, 0.29f, 0.36f, hi.copy(alpha = 0.5f))
                r(0.68f, 0.5f, 0.2f, 0.06f); r(0.68f, 0.6f, 0.26f, 0.04f)
            }
        }
    }
}

@Composable
private fun PresetChip(p: Preset, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale = focusScale(focused, 1.06f)
    val tone = Themes.tones[p.tone]
    val accent = Themes.accents[p.accent].color
    Row(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(50))
            .background(if (focused) Color.White else tone.surface2)
            .border(2.dp, if (selected && !focused) accent else Color.Transparent, RoundedCornerShape(50))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(Brush.linearGradient(listOf(accent, tone.bg))))
        Spacer(Modifier.width(8.dp))
        Text(p.name, style = Nova.Body.copy(color = if (focused) Color.Black else Color.White, fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun Swatch(color: Color, name: String, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale = focusScale(focused, 1.18f)
    Box(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(36.dp)
            .border(3.dp, if (focused) Color.White else if (selected) Color(0x99FFFFFF) else Color.Transparent, CircleShape)
            .padding(5.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Text("✓", style = Nova.Body.copy(color = Color.White, fontWeight = FontWeight.Bold))
    }
    if (focused) Text(name, style = Nova.Small.copy(color = Color.White))
}

@Composable
private fun ToneChip(t: Tone, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale = focusScale(focused, 1.06f)
    Column(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .width(110.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) Color.White else Nova.Surface)
            .border(2.dp, if (selected && !focused) Nova.Accent else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(8.dp)).background(t.bg)) {
            Box(Modifier.padding(6.dp).fillMaxWidth(0.6f).height(10.dp).clip(RoundedCornerShape(3.dp)).background(t.surface2))
        }
        Spacer(Modifier.height(6.dp))
        Text(t.name, style = Nova.Small.copy(color = if (focused) Color.Black else Color.White, fontWeight = FontWeight.Medium))
    }
}
