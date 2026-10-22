package dev.xrob0t.base.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.model.Pattern

/**
 * A finding's tone, the same on every screen that raises one.
 *
 * Red only for "bad": those are the findings that mean stop and look, and red is
 * the one colour nobody reads past. Never the colour alone — every finding is a
 * sentence beside its dot.
 */
@Composable
fun Pattern.Tone.colour(): Color {
    val accents = LocalTrainingAccents.current
    return when (this) {
        Pattern.Tone.GOOD -> accents.within
        Pattern.Tone.WATCH -> accents.over
        Pattern.Tone.BAD -> MaterialTheme.colorScheme.error
    }
}

/** A finding's tone as a dot, set beside the sentence that says it. */
@Composable
fun ToneDot(tone: Pattern.Tone, modifier: Modifier = Modifier) {
    Box(modifier.size(TONE_DOT.dp).clip(CircleShape).background(tone.colour()))
}

private const val TONE_DOT = 10
