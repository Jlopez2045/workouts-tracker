package dev.xrob0t.base.feature.notes.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.feature.notes.R
import dev.xrob0t.base.feature.notes.rememberMarkdownTransformation

/**
 * The title, styled as a headline rather than boxed as a field.
 *
 * A note is a page, and a page's title is not a form input. Removing the outline
 * is what makes the screen read as somewhere to write rather than somewhere to
 * fill in.
 */
@Composable
internal fun TitleField(title: String, onChange: (String) -> Unit) {
    BasicTextField(
        value = title,
        onValueChange = onChange,
        textStyle = MaterialTheme.typography.headlineSmall.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
            .testTag("noteEdit:title"),
        decorationBox = { field ->
            if (title.isEmpty()) {
                Text(
                    text = stringResource(R.string.note_edit_title_hint),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = HINT_ALPHA),
                )
            }
            field()
        },
    )
}

/**
 * The note itself, with a formatting bar above the keyboard.
 *
 * Markdown rather than a WYSIWYG surface. Rich text needs a document model, a
 * selection model and a serialisation format before the first bold word appears;
 * marks in the text need none of those, survive a backup as the plain string
 * they are, and paste into anything else. The toolbar means nobody has to know
 * that — it wraps the selection, and typing the marks by hand works identically.
 */
@Composable
internal fun BodyEditor(body: String, onChange: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(body)) }

    // The field owns the selection, the caller owns the text. When the text
    // arrives from outside — a note loading, or an undo — the old selection can
    // point past the end of the new string, which is a crash rather than a
    // cosmetic problem, so it is clamped rather than carried over.
    if (value.text != body) {
        value = TextFieldValue(body, TextRange(value.selection.start.coerceIn(0, body.length)))
    }

    Column {
        BasicTextField(
            value = value,
            onValueChange = {
                value = it
                onChange(it.text)
            },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            // Formatted as it is typed. The marks stay on screen, dimmed — see
            // the transformation for why hiding them is not worth what it costs.
            visualTransformation = rememberMarkdownTransformation(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = BODY_MIN_HEIGHT.dp)
                .testTag("noteEdit:body"),
            decorationBox = { field ->
                if (body.isEmpty()) {
                    Text(
                        text = stringResource(R.string.note_edit_body_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = HINT_ALPHA),
                    )
                }
                field()
            },
        )

        FormatBar { mark -> value = value.apply(mark).also { onChange(it.text) } }
    }
}

/**
 * Wraps the selection, or opens an empty pair for the cursor to sit inside.
 *
 * Line marks (`#`, `- `, `> `) go at the start of the line instead, because that
 * is what they mean — and toggling one off again is what stops the bar being a
 * one-way door.
 */
private fun TextFieldValue.apply(mark: Mark): TextFieldValue = when (mark.kind) {
    Mark.Kind.WRAP -> wrap(mark.token)
    Mark.Kind.LINE -> prefixLine(mark.token)
}

private fun TextFieldValue.wrap(token: String): TextFieldValue {
    val start = selection.min
    val end = selection.max
    val selected = text.substring(start, end)
    val replacement = "$token$selected$token"

    return TextFieldValue(
        text = text.replaceRange(start, end, replacement),
        selection =
        if (selected.isEmpty()) {
            TextRange(start + token.length)
        } else {
            TextRange(start, start + replacement.length)
        },
    )
}

private fun TextFieldValue.prefixLine(token: String): TextFieldValue {
    val lineStart = text.lastIndexOf('\n', (selection.min - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
    val existing = text.drop(lineStart).takeWhile { it != '\n' }

    return if (existing.startsWith(token)) {
        TextFieldValue(
            text = text.removeRange(lineStart, lineStart + token.length),
            selection = TextRange((selection.min - token.length).coerceAtLeast(lineStart)),
        )
    } else {
        TextFieldValue(
            text = text.replaceRange(lineStart, lineStart, token),
            selection = TextRange(selection.min + token.length),
        )
    }
}

@Composable
private fun FormatBar(onMark: (Mark) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("noteEdit:formatBar"),
    ) {
        MARKS.forEach { mark ->
            Text(
                text = mark.label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { onMark(mark) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

private data class Mark(val label: String, val token: String, val kind: Kind) {
    enum class Kind { WRAP, LINE }
}

private val MARKS = listOf(
    Mark("B", "**", Mark.Kind.WRAP),
    Mark("I", "*", Mark.Kind.WRAP),
    Mark("S", "~~", Mark.Kind.WRAP),
    Mark("H", "# ", Mark.Kind.LINE),
    Mark("•", "- ", Mark.Kind.LINE),
    Mark("❞", "> ", Mark.Kind.LINE),
)

/**
 * Tags, with the vocabulary offered rather than remembered.
 *
 * Suggestions are the defaults plus whatever is already in use, so tagging stays
 * consistent without anyone having to recall last month's spelling — and a new
 * tag is still one line of typing away.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagSection(
    tags: Set<String>,
    suggestions: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var typed by remember { mutableStateOf("") }

    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(stringResource(R.string.note_edit_tags))

        if (tags.isNotEmpty()) {
            ChipFlow {
                tags.sorted().forEach { tag ->
                    RemovableChip(
                        label = tag,
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                        removeDescription = stringResource(R.string.note_edit_remove_tag),
                        onRemove = { onRemove(tag) },
                    )
                }
            }
        }

        TagInput(typed, onTyped = { typed = it }, onSubmit = {
            onAdd(typed)
            typed = ""
        })

        if (suggestions.isNotEmpty()) {
            ChipFlow {
                suggestions.take(MAX_SUGGESTIONS).forEach { tag ->
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onAdd(tag) }
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

/** The exercises this note is about, as removable chips plus one way in. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseSection(selected: List<Exercise>, onOpenPicker: () -> Unit, onRemove: (ExerciseId) -> Unit) {
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(stringResource(R.string.note_edit_exercises))

        ChipFlow {
            selected.forEach { exercise ->
                RemovableChip(
                    label = exercise.name,
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurfaceVariant,
                    removeDescription = stringResource(R.string.note_edit_remove_exercise),
                    onRemove = { onRemove(exercise.id) },
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenPicker)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("noteEdit:addExercise"),
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(CHIP_ICON.dp),
                )
                Text(
                    text = stringResource(R.string.note_edit_add_exercise),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

/** Enter adds the tag and clears the field, so several go in without leaving it. */
@Composable
private fun TagInput(value: String, onTyped: (String) -> Unit, onSubmit: () -> Unit) {
    BasicTextField(
        value = value,
        onValueChange = onTyped,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("noteEdit:tagInput"),
        decorationBox = { field ->
            if (value.isEmpty()) {
                Text(
                    text = stringResource(R.string.note_edit_tag_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = HINT_ALPHA),
                )
            }
            field()
        },
    )
}

/** One shape for every chip row here, so tags and exercises sit on the same grid. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlow(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/** A chip with its own remove target, big enough to hit without hitting the chip. */
@Composable
private fun RemovableChip(
    label: String,
    container: Color,
    content: Color,
    removeDescription: String,
    onRemove: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(container, RoundedCornerShape(8.dp))
            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = content)
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = removeDescription,
            tint = content,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onRemove)
                .padding(4.dp)
                .size(CHIP_ICON.dp),
        )
    }
}

private const val HINT_ALPHA = 0.6f
private const val BODY_MIN_HEIGHT = 180
private const val CHIP_ICON = 14
private const val MAX_SUGGESTIONS = 8
