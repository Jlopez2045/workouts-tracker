package dev.xrob0t.base.core.designsystem.component

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * What the page at a link says it is.
 *
 * Shown wherever a URL was written, so a pasted link confirms itself: you can
 * see you grabbed the right video without leaving what you were doing. Nothing
 * is drawn until there is something to draw — a spinner would flicker on every
 * keystroke and say less than the blank space does.
 *
 * A strip rather than a card with a banner. These stack, several to a note, and
 * a column of full-width images would bury the writing they belong to. A
 * thumbnail at reading height is enough to recognise a video by.
 *
 * Tapping hands the URL to the browser rather than opening anything in-app.
 * Rendering somebody else's page inside a training log is a browser's job, and a
 * WebView here would be a second, worse one.
 */
@Composable
fun LinkPreviewStrip(preview: LinkPreviewUi, url: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable {
                // A malformed or unhandleable URL must not crash a form; the
                // link simply does not open.
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
            }
            .testTag("linkPreview"),
    ) {
        preview.image?.let { Thumbnail(it) }

        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = preview.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (preview.siteName.isNotBlank()) {
                Text(
                    text = preview.siteName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Decoded off the main thread, and downsampled on the way in.
 *
 * An `og:image` is routinely 1200×630; holding one of those per row at full size
 * costs megabytes for no visible gain, so it is sampled down to roughly what is
 * actually drawn.
 */
@Composable
private fun Thumbnail(file: File) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, file.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)

                val options = BitmapFactory.Options().apply {
                    inSampleSize = (bounds.outWidth / TARGET_WIDTH).coerceAtLeast(1)
                }
                BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
            }.getOrNull()
        }
    }

    // The slot keeps its size before the bitmap arrives, so the text beside it
    // does not jump sideways when it does.
    Box(Modifier.size(width = THUMBNAIL_WIDTH.dp, height = THUMBNAIL_HEIGHT.dp)) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Asks for a preview once the URL has stopped changing.
 *
 * A request per keystroke would put a half-typed address in front of a stranger's
 * server a dozen times over; waiting for a pause means one link, one request.
 */
@Composable
fun RequestPreview(url: String, onRequest: (String) -> Unit) {
    LaunchedEffect(url) {
        delay(SETTLE_MILLIS)
        onRequest(url)
    }
}

/** Enough for a strip at any density the app runs at, without holding a poster. */
private const val TARGET_WIDTH = 400

/** Roughly 16:9, and roughly two lines of text tall — the height of the strip. */
private const val THUMBNAIL_WIDTH = 84
private const val THUMBNAIL_HEIGHT = 56

/** Long enough to outlast typing, short enough to feel like it reacted. */
private const val SETTLE_MILLIS = 700L
