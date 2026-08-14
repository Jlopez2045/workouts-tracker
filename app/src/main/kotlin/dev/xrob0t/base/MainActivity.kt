package dev.xrob0t.base

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import dev.xrob0t.base.core.designsystem.theme.AppTheme
import dev.xrob0t.base.ui.AppScaffold

/**
 * The single Activity. Screens are Compose destinations, not Activities —
 * one Activity means one back stack, one lifecycle, and no Intent plumbing
 * between screens.
 *
 * `@AndroidEntryPoint` lets Hilt inject here and into the ViewModels of every
 * composable hosted below.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Must be called before super.onCreate for the insets to apply on the
        // very first frame. Edge-to-edge is mandatory on Android 15+.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            AppTheme {
                AppScaffold()
            }
        }
    }
}
