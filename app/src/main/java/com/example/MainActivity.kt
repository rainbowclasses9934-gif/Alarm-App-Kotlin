package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AlarmViewModel
import com.example.ui.MainScreen
import com.example.ui.theme.PrabhatTheme
import com.example.ui.theme.shouldUseDarkTheme
import com.example.voice.SilentWakeListener

class MainActivity : ComponentActivity() {
    private val viewModel: AlarmViewModel by viewModels()
    private lateinit var silentWakeListener: SilentWakeListener

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        silentWakeListener = SilentWakeListener(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge()
        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val useDark = shouldUseDarkTheme(preferences.themeMode)
            val view = LocalView.current

            // Dynamically sync status bar & navigation bar icon colors with Light/Dark Mode
            SideEffect {
                val controller = WindowInsetsControllerCompat(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
                enableEdgeToEdge(
                    statusBarStyle = if (useDark) {
                        SystemBarStyle.dark(Color.parseColor("#0B1020"))
                    } else {
                        SystemBarStyle.light(Color.WHITE, Color.WHITE)
                    },
                    navigationBarStyle = if (useDark) {
                        SystemBarStyle.dark(Color.parseColor("#131B31"))
                    } else {
                        SystemBarStyle.light(Color.WHITE, Color.WHITE)
                    }
                )
            }

            val notifLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { /* Handled gracefully via Settings health card */ }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            PrabhatTheme(themeMode = preferences.themeMode) {
                MainScreen(
                    viewModel = viewModel,
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onPauseSilentListener = { silentWakeListener.stop() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        silentWakeListener.startIfEligible()
    }

    override fun onPause() {
        silentWakeListener.stop()
        super.onPause()
    }

    override fun onDestroy() {
        silentWakeListener.stop()
        super.onDestroy()
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        // Immediately stop silent listening if user touches, taps, or scrolls anywhere
        if (ev?.actionMasked == MotionEvent.ACTION_DOWN) {
            silentWakeListener.stop()
        }
        return super.dispatchTouchEvent(ev)
    }
}
