package dev.xrob0t.base.feature.notes

import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * Wraps [content] so a two-finger pinch inside it grows and shrinks the words.
 *
 * It works by overriding `fontScale` on the local [Density] and nothing else, so
 * text — all of it, in every style, in the editor as well as the reader — scales
 * while margins, icons and touch targets stay the size a thumb expects. The
 * alternative, multiplying a size into every `TextStyle` on the page, is the
 * same feature written once per style and wrong the first time one is added.
 *
 * The scale multiplies the *system* font scale rather than replacing it, so it
 * composes with the accessibility setting instead of overruling it.
 *
 * The size lives in snapshot state here rather than in the ViewModel: a pinch
 * moves it on every frame of the gesture, and a round trip through a flow and
 * the disk behind it would make the text lag the fingers.
 *
 * @param onScaleSettled called when the fingers lift, not while they move.
 */
@Composable
internal fun PinchToZoomText(
    initialScale: Float,
    onScaleSettled: (Float) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val limits = NoteReadingPreferences.MIN_SCALE..NoteReadingPreferences.MAX_SCALE
    var scale by remember { mutableFloatStateOf(initialScale.coerceIn(limits)) }
    val settle by rememberUpdatedState(onScaleSettled)
    val density = LocalDensity.current

    val zoomable = modifier.pinchToZoom(
        onZoom = { factor -> scale = (scale * factor).coerceIn(limits) },
        onSettled = { settle(scale) },
    )

    Box(zoomable) {
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, density.fontScale * scale),
            content = content,
        )
    }
}

/**
 * Two fingers zoom; one finger is left entirely alone.
 *
 * The events are watched on the [PointerEventPass.Initial] pass — ahead of the
 * children — and consumed only once a second finger is down. That is what lets
 * this sit above a scrolling list without stealing from it: a one-finger drag
 * scrolls and a one-finger tap still places the caret, because neither is ever
 * seen as a gesture here, while a pinch does not scroll the page out from under
 * itself as it resizes.
 */
private fun Modifier.pinchToZoom(onZoom: (Float) -> Unit, onSettled: () -> Unit): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            var zoomed = false

            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)

                if (event.changes.size >= MIN_POINTERS) {
                    val zoom = event.calculateZoom()
                    if (zoom != 1f) {
                        onZoom(zoom)
                        zoomed = true
                    }
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })

            if (zoomed) onSettled()
        }
    }
}

/** A pinch, by definition. One finger is a scroll and belongs to the list below. */
private const val MIN_POINTERS = 2
