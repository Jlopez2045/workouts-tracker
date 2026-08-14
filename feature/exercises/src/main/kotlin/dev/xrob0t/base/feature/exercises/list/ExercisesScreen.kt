package dev.xrob0t.base.feature.exercises.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.data.repository.ExerciseTree
import dev.xrob0t.base.core.designsystem.component.EmptyState
import dev.xrob0t.base.core.designsystem.theme.AppTheme
import dev.xrob0t.base.core.designsystem.theme.ThemePreviews
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.feature.exercises.R
import dev.xrob0t.base.feature.exercises.messageRes

/** Stateful entry point — the only composable here that knows a ViewModel exists. */
@Composable
internal fun ExercisesScreen(
    onCreateExercise: () -> Unit,
    onEditExercise: (ExerciseId) -> Unit,
    onAddVariant: (ExerciseId) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExercisesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ExercisesContent(
        uiState = uiState,
        actions =
        ExerciseListActions(
            onQueryChange = viewModel::onQueryChange,
            onToggleArchived = viewModel::onToggleArchived,
            onCreateExercise = onCreateExercise,
            onEditExercise = onEditExercise,
            onAddVariant = onAddVariant,
            onSetArchived = viewModel::onSetArchived,
        ),
        modifier = modifier,
    )
}

/**
 * The screen's callbacks, bundled.
 *
 * Six `() -> Unit` parameters threaded through three composables is where call
 * sites start passing them in the wrong order; one named holder cannot be
 * misordered.
 */
internal data class ExerciseListActions(
    val onQueryChange: (String) -> Unit,
    val onToggleArchived: () -> Unit,
    val onCreateExercise: () -> Unit,
    val onEditExercise: (ExerciseId) -> Unit,
    val onAddVariant: (ExerciseId) -> Unit,
    val onSetArchived: (ExerciseId, Boolean) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExercisesContent(uiState: ExercisesUiState, actions: ExerciseListActions, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.exercises_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                },
                actions = {
                    // Also shown when the list is Empty: archiving the last
                    // exercise lands there, and hiding the toggle would strand it.
                    uiState.archivedToggle()?.let { showArchived ->
                        ShowArchivedToggle(showArchived, actions.onToggleArchived)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = actions.onCreateExercise,
                modifier = Modifier.testTag("exercises:create"),
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.exercises_create))
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            ExercisesBody(uiState, actions)
        }
    }
}

@Composable
private fun ExercisesBody(uiState: ExercisesUiState, actions: ExerciseListActions) {
    when (uiState) {
        ExercisesUiState.Loading -> CenteredProgress()

        is ExercisesUiState.Empty ->
            EmptyState(
                headline = stringResource(R.string.exercises_empty_headline),
                action = stringResource(R.string.exercises_empty_action),
                modifier = Modifier.testTag("exercises:empty"),
            )

        is ExercisesUiState.Error ->
            CenteredMessage(
                text = stringResource(uiState.error.messageRes()),
                testTag = "exercises:error",
                color = MaterialTheme.colorScheme.error,
            )

        is ExercisesUiState.Content -> ExerciseList(uiState, actions)
    }
}

@Composable
private fun ShowArchivedToggle(showArchived: Boolean, onToggle: () -> Unit) {
    val label =
        if (showArchived) R.string.exercises_hide_archived else R.string.exercises_show_archived
    IconButton(onClick = onToggle, modifier = Modifier.testTag("exercises:toggleArchived")) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = stringResource(label),
            tint =
            if (showArchived) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun ExerciseList(uiState: ExercisesUiState.Content, actions: ExerciseListActions) {
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = uiState.query,
            onValueChange = actions.onQueryChange,
            label = { Text(stringResource(R.string.exercises_search)) },
            singleLine = true,
            modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("exercises:search"),
        )

        if (uiState.trees.isEmpty()) {
            CenteredMessage(stringResource(R.string.exercises_none_match), "exercises:noMatch")
            return@Column
        }

        LazyColumn(modifier = Modifier.fillMaxSize().testTag("exercises:list")) {
            items(items = uiState.trees, key = { it.root.id.value }) { tree ->
                ExerciseTreeItem(tree, actions)
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun ExerciseTreeItem(tree: ExerciseTree, actions: ExerciseListActions) {
    Column(Modifier.fillMaxWidth()) {
        ExerciseRow(exercise = tree.root, indent = 0.dp, canAddVariant = true, actions = actions)
        // Variants are indented under their parent rather than listed flat, so
        // the one-level hierarchy is visible at a glance.
        tree.variants.forEach { variant ->
            ExerciseRow(exercise = variant, indent = 24.dp, canAddVariant = false, actions = actions)
        }
    }
}

@Composable
private fun CenteredProgress() {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        CircularProgressIndicator(Modifier.testTag("exercises:loading"))
    }
}

@Composable
private fun CenteredMessage(
    text: String,
    testTag: String,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            modifier = Modifier.testTag(testTag),
        )
    }
}

private class ExercisesUiStateProvider : PreviewParameterProvider<ExercisesUiState> {
    override val values =
        sequenceOf(
            ExercisesUiState.Empty(showArchived = false),
            ExercisesUiState.Error(DataError.Conflict),
            ExercisesUiState.Content(
                trees =
                listOf(
                    ExerciseTree(
                        root =
                        previewExercise(
                            id = 1,
                            name = "Barbell Bench Press",
                            primary = setOf(Muscle.MID_CHEST),
                            secondary = setOf(Muscle.TRICEPS),
                        ),
                        variants =
                        listOf(
                            previewExercise(
                                id = 2,
                                name = "Incline Barbell Bench",
                                primary = setOf(Muscle.UPPER_CHEST),
                                secondary = setOf(Muscle.FRONT_DELT),
                                parent = 1,
                            ),
                        ),
                    ),
                    ExerciseTree(
                        root =
                        previewExercise(
                            id = 3,
                            name = "Deadlift",
                            primary = setOf(Muscle.ERECTOR_SPINAE, Muscle.GLUTES),
                            secondary = setOf(Muscle.LATS),
                            archived = true,
                        ),
                        variants = emptyList(),
                    ),
                ),
                query = "",
                showArchived = true,
            ),
        )
}

private fun previewExercise(
    id: Long,
    name: String,
    primary: Set<Muscle>,
    secondary: Set<Muscle>,
    parent: Long? = null,
    archived: Boolean = false,
): Exercise = Exercise.fromStorage(
    id = ExerciseId(id),
    parentId = parent?.let(::ExerciseId),
    name = name,
    primaryMuscles = primary,
    secondaryMuscles = secondary,
    notes = "",
    isArchived = archived,
)

@ThemePreviews
@Composable
private fun ExercisesContentPreview(@PreviewParameter(ExercisesUiStateProvider::class) uiState: ExercisesUiState) {
    AppTheme {
        ExercisesContent(
            uiState = uiState,
            actions =
            ExerciseListActions(
                onQueryChange = {},
                onToggleArchived = {},
                onCreateExercise = {},
                onEditExercise = {},
                onAddVariant = {},
                onSetArchived = { _, _ -> },
            ),
        )
    }
}
