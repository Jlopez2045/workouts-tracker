package dev.xrob0t.base

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import dev.xrob0t.base.core.designsystem.theme.AppTheme
import dev.xrob0t.base.feature.notes.NoteEditRoute
import dev.xrob0t.base.navigation.toNoteImport
import dev.xrob0t.base.ui.AppScaffold
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * The single Activity. Screens are Compose destinations, not Activities —
 * one Activity means one back stack, one lifecycle, and no Intent plumbing
 * between screens.
 *
 * `@AndroidEntryPoint` lets Hilt inject here and into the ViewModels of every
 * composable hosted below.
 *
 * It is also the app's front door for files and text arriving from elsewhere
 * (see the intent filters in the manifest and `Intent.toNoteImport`). Those turn
 * into one destination each, delivered through a channel: an import is an event
 * that happens once, and state would replay it on every recomposition.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val imports = Channel<NoteEditRoute>(Channel.BUFFERED)

    // Built once, not inside setContent: a flow rebuilt on recomposition would
    // restart the collector, and an element already taken from the channel by
    // the cancelled one is simply gone.
    private val importRoutes = imports.receiveAsFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must be called before super.onCreate for the insets to apply on the
        // very first frame. Edge-to-edge is mandatory on Android 15+.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            AppTheme {
                AppScaffold(imports = importRoutes)
            }
        }

        // Only on a genuinely new launch. The launching Intent is redelivered on
        // every recreation, so without this guard a rotation would open a second
        // copy of the same shared file on top of the first.
        if (savedInstanceState == null) receive(intent)
    }

    /** `singleTop` in the manifest: a second share arrives here, not in a second Activity. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) {
        intent.toNoteImport()?.let(imports::trySend)
    }
}
