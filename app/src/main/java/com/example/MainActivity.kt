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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainViewModel
import com.example.ui.components.GlassAmbientBackdrop
import com.example.ui.glass.LocalAppBackdrop
import com.example.ui.glass.backdrop.backdrops.layerBackdrop
import com.example.ui.glass.backdrop.backdrops.rememberLayerBackdrop
import com.example.ui.navigation.AgentStudioAppRoot
import com.example.ui.theme.AgentStudioTheme
import com.example.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val systemIsDark = isSystemInDarkTheme()
            val resolvedDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemIsDark
                else -> settings.themeMode.isDark
            }

            DisposableEffect(resolvedDark) {
                if (resolvedDark) {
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

            // One backdrop layer feeds every liquid-glass surface (Square-style
            // refraction samples what the app itself draws behind the glass).
            val pageBackdrop = rememberLayerBackdrop()

            AgentStudioTheme(
                themeMode = settings.themeMode,
                glassBlurEnabled = settings.glassBlurEnabled,
                glassTranslucency = settings.glassTranslucency
            ) {
                CompositionLocalProvider(LocalAppBackdrop provides pageBackdrop) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // The ground the glass refracts: soft colour orbs recorded into
                        // the backdrop layer. Content sits above it.
                        GlassAmbientBackdrop(
                            modifier = Modifier
                                .fillMaxSize()
                                .layerBackdrop(pageBackdrop),
                            showAmbientOrbs = true
                        ) {}
                        GlassAmbientBackdrop(
                            modifier = Modifier.fillMaxSize(),
                            showAmbientOrbs = false
                        ) {
                            AgentStudioAppRoot(viewModel = viewModel)
                        }
                    }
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
