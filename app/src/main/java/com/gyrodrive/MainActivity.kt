package com.gyrodrive

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gyrodrive.ui.ConnectionScreen
import com.gyrodrive.ui.ControllerScreen
import com.gyrodrive.ui.ControllerViewModel
import com.gyrodrive.ui.GyroDriveTheme
import com.gyrodrive.ui.HomeScreen
import com.gyrodrive.ui.SettingsScreen

private enum class Screen { HOME, CONTROLLER, CONNECTION, SETTINGS }

class MainActivity : ComponentActivity() {
    private val viewModel: ControllerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            GyroDriveTheme { GyroDriveApp(viewModel) }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.startSensors()
    }

    override fun onPause() {
        viewModel.releaseAll()
        viewModel.stopSensors()
        super.onPause()
    }
}

@Composable
private fun GyroDriveApp(vm: ControllerViewModel) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }

    when (screen) {
        Screen.HOME -> HomeScreen(
            vm,
            onDrive = { screen = Screen.CONTROLLER },
            onConnection = { screen = Screen.CONNECTION },
            onSettings = { screen = Screen.SETTINGS },
        )
        Screen.CONTROLLER -> ControllerScreen(
            vm,
            onBack = { screen = Screen.HOME },
            onOpenConnection = { screen = Screen.CONNECTION },
        )
        Screen.CONNECTION -> ConnectionScreen(vm, onBack = { screen = Screen.HOME })
        Screen.SETTINGS -> SettingsScreen(vm, onBack = { screen = Screen.HOME })
    }
}
