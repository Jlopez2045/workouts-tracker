package dev.xrob0t.base.core.designsystem.component

import java.io.File

/**
 * A link preview as a screen needs it: the image already resolved to a local
 * file, so drawing it is a decode rather than a request.
 */
data class LinkPreviewUi(val title: String, val siteName: String, val image: File?)
