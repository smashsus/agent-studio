package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.authentication.ProviderMode
import com.example.ui.MainViewModel
import com.example.ui.components.GlassAmbientBackdrop
import com.example.ui.components.SplashScreenOverlay
import com.example.ui.navigation.AgentStudioAppRoot
import com.example.ui.theme.AgentStudioTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val preferredMode by viewModel.preferredMode.collectAsStateWithLifecycle()
            var showSplash by rememberSaveable { mutableStateOf(true) }

            DisposableEffect(settings.themeMode) {
                if (settings.themeMode.isDark) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    )
                }
                onDispose {}
            }

            LaunchedEffect(Unit) {
                delay(850L)
                showSplash = false
            }

            AgentStudioTheme(
                themeMode = settings.themeMode,
                glassBlurEnabled = settings.glassBlurEnabled,
                glassTranslucency = settings.glassTranslucency
            ) {
                GlassAmbientBackdrop(modifier = Modifier.fillMaxSize()) {
                    AgentStudioAppRoot(viewModel = viewModel)
                    SplashScreenOverlay(
                        visible = showSplash,
                        modelLabel = if (preferredMode == ProviderMode.WEB_SESSION) {
                            "Embedded Web Session"
                        } else {
                            settings.modelId.ifBlank { "Raw Chat · Ready" }
                        },
                        onDismiss = { showSplash = false }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
        val sharedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (!sharedText.isNullOrBlank() || sharedUri != null) {
            viewModel.handleIncomingShare(sharedText, sharedUri)
        }
    }
}
