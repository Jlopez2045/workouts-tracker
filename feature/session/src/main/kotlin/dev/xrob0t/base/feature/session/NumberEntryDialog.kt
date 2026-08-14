package dev.xrob0t.base.feature.session

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Typing a number outright, instead of stepping to it.
 *
 * The escape hatch that makes the increment a convenience rather than a limit:
 * whatever the arrows move by, any value is one tap and a keypad away. That is
 * what lets the default step be the *common* adjustment instead of the finest
 * one the equipment could theoretically make.
 *
 * Opens with the current value **selected**, so the first keypress replaces it —
 * the usual intent is "make it 80", not "edit the 6 in 60".
 */
@Composable
internal fun NumberEntryDialog(labelRes: Int, initial: String, onDismiss: () -> Unit, onConfirm: (Double) -> Unit) {
    var field by remember {
        mutableStateOf(TextFieldValue(text = initial, selection = TextRange(0, initial.length)))
    }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { focus.requestFocus() }

    val parsed = field.text.replace(',', '.').toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(labelRes)) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                singleLine = true,
                // Decimal for every field: reps are whole, but one keyboard that
                // never changes shape is faster to hit than two that do.
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.focusRequester(focus).testTag("session:numberField"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let(onConfirm) },
                // Nothing to confirm until it parses, so the button cannot
                // commit a blank field over a good value.
                enabled = parsed != null,
                modifier = Modifier.testTag("session:numberOk"),
            ) {
                Text(stringResource(R.string.session_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.session_cancel)) } },
    )
}
