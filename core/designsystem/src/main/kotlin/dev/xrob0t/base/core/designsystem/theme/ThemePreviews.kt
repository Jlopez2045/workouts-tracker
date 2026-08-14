package dev.xrob0t.base.core.designsystem.theme

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/**
 * Annotate a preview with `@ThemePreviews` to render it in light and dark at
 * once. Catches contrast bugs before they reach a device.
 */
@Preview(name = "light", showBackground = true)
@Preview(name = "dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
annotation class ThemePreviews
