package app.nova.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import app.nova.tv.data.SecureStore
import app.nova.tv.ui.HomeScreen
import app.nova.tv.ui.LoadingScreen
import app.nova.tv.ui.LoginScreen
import app.nova.tv.ui.Nova
import app.nova.tv.ui.PinMode
import app.nova.tv.ui.PinScreen
import app.nova.tv.ui.PlayerScreen
import app.nova.tv.ui.SettingsScreen

class MainActivity : ComponentActivity() {

    private lateinit var state: AppState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Blocks screenshots, screen recording and the recent-apps thumbnail,
        // so the sign-in details and PIN never end up in an image.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        state = AppState(SecureStore(this))
        state.start()

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Nova.Bg, surface = Nova.Surface)) {
                Box(Modifier.fillMaxSize().background(Nova.Bg)) {
                    App(state)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        state.onBackgrounded()
    }
}

@Composable
private fun App(state: AppState) {
    when (state.screen) {
        Screen.Login -> LoginScreen(state)
        Screen.Locked -> PinScreen(state, PinMode.Unlock)
        Screen.SetPin -> PinScreen(state, PinMode.Set)
        Screen.Loading -> LoadingScreen(state)
        Screen.Home -> HomeScreen(state)
        Screen.Player -> PlayerScreen(state)
        Screen.Settings -> SettingsScreen(state)
    }
}
