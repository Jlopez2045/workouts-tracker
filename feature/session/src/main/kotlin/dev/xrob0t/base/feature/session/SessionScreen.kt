package dev.xrob0t.base.feature.session

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.theme.LocalSetTypeAccents
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.ProgressionReadiness
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.model.SetPosition
import dev.xrob0t.base.core.model.WorkSetType

/**
 * Logging a workout.
 *
 * The whole screen is built around one number: **taps per set.** Every roundup
 * of what lifters complain about lands on the same thing — people want a set
 * logged in two or three seconds and to get back under the bar. So the
 * prescription is already prefilled from the last time this exercise was
 * actually performed, and the common case is a single tap on the check.
 *
 * The cursor is a plain index into the session's steps, which is only possible
 * because rest is a step and rounds were unrolled at snapshot time. Nothing here
 * has to work out "which round am I on" or "which half of the superset is next".
 */
@Composable
internal fun SessionScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SessionViewModel = hiltViewModel(),
    alarm: RestAlarmViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isAlarmRinging by alarm.isRinging.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isClosed) {
        if (uiState.isClosed) onDone()
    }

    AskToShowRestAlarm(isLive = uiState.session?.isFinished == false)

    SessionContent(
        uiState = uiState,
        isAlarmRinging = isAlarmRinging,
        actions = SessionActions(
            onLog = viewModel::onLogSet,
            onDraft = viewModel::onDraft,
            onSkip = viewModel::onSkip,
            onKeepPreviousWeight = viewModel::onKeepPreviousWeight,
            onRestDone = viewModel::onRestDone,
            onSelectStep = viewModel::onSelectStep,
            onEditStep = viewModel::onEditStep,
            onDismissEdit = viewModel::onDismissEdit,
            onEditDraft = viewModel::onEditDraft,
            onSaveEdit = viewModel::onSaveEdit,
            onClearEdit = viewModel::onClearEdit,
            onOpenSwap = viewModel::onOpenSwap,
            onSwap = viewModel::onSwap,
            onFinish = viewModel::onFinish,
            onDiscard = viewModel::onDiscard,
            onSilenceAlarm = alarm::onSilence,
            onBack = onDone,
        ),
        modifier = modifier,
    )
}

/**
 * Asks, once a workout is under way, to show the rest alarm on the lock screen.
 *
 * Asked here rather than at launch: this is the moment the question makes sense,
 * and the one place a "no" is understood — the alarm still rings, it just has no
 * card to stop it from. Android 12 and below need no asking.
 */
@Composable
private fun AskToShowRestAlarm(isLive: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LaunchedEffect(isLive) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (isLive && !granted) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

internal data class SessionActions(
    val onLog: () -> Unit,
    val onDraft: ((SetDraft) -> SetDraft) -> Unit,
    val onSkip: () -> Unit,
    val onKeepPreviousWeight: () -> Unit,
    val onRestDone: (Int) -> Unit,
    val onSelectStep: (SessionStepId) -> Unit,
    val onEditStep: (SessionStepId) -> Unit,
    val onDismissEdit: () -> Unit,
    val onEditDraft: ((SetDraft) -> SetDraft) -> Unit,
    val onSaveEdit: () -> Unit,
    val onClearEdit: () -> Unit,
    val onOpenSwap: (Boolean) -> Unit,
    val onSwap: (ExerciseId) -> Unit,
    val onFinish: () -> Unit,
    val onDiscard: () -> Unit,
    val onSilenceAlarm: () -> Unit,
    val onBack: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionContent(
    uiState: SessionUiState,
    actions: SessionActions,
    modifier: Modifier = Modifier,
    isAlarmRinging: Boolean = false,
) {
    var confirmingFinish by remember { mutableStateOf(false) }
    val session = uiState.session

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = session?.routineName.orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (!uiState.isFinished) {
                        TextButton(
                            onClick = { confirmingFinish = true },
                            modifier = Modifier.testTag("session:finish"),
                        ) {
                            Text(stringResource(R.string.session_finish))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                uiState.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                session == null -> Unit
                else -> SessionBody(uiState, session, isAlarmRinging, actions)
            }
        }
    }

    SessionOverlays(
        uiState = uiState,
        actions = actions,
        confirmingFinish = confirmingFinish,
        onConfirmingFinish = { confirmingFinish = it },
    )
}

/** The dialogs and sheets, lifted out so the screen itself stays readable. */
@Composable
private fun SessionOverlays(
    uiState: SessionUiState,
    actions: SessionActions,
    confirmingFinish: Boolean,
    onConfirmingFinish: (Boolean) -> Unit,
) {
    if (confirmingFinish) {
        FinishDialog(
            onFinish = {
                onConfirmingFinish(false)
                actions.onFinish()
            },
            onDiscard = {
                onConfirmingFinish(false)
                actions.onDiscard()
            },
            onDismiss = { onConfirmingFinish(false) },
        )
    }

    if (uiState.isSwapping) {
        SwapSheet(uiState, onPick = actions.onSwap, onDismiss = { actions.onOpenSwap(false) })
    }

    uiState.editingStep?.let { step ->
        EditStepSheet(step = step, uiState = uiState, actions = actions)
    }
}

@Composable
private fun SessionBody(
    uiState: SessionUiState,
    session: dev.xrob0t.base.core.model.WorkoutSession,
    isAlarmRinging: Boolean,
    actions: SessionActions,
) {
    Column(Modifier.fillMaxSize()) {
        Progress(session.completedSets, session.plannedSets)

        // The "now" card sits above the list, always in the same place, so the
        // thumb never hunts for the button that logs the set. A finished session
        // has no "now" — it is a record, so the list is the whole screen.
        if (uiState.isFinished) {
            FinishedSummary(session)
        } else {
            when (val step = uiState.current) {
                is SessionStep.Work -> WorkCard(uiState, step, actions)
                is SessionStep.Rest -> RestCard(step, uiState.restStartedAtUtcMillis, isAlarmRinging, actions)
                null -> AllDoneCard(actions)
            }
        }

        StepList(uiState, session.steps, actions)
    }
}

@Composable
private fun Progress(done: Int, total: Int) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else done.toFloat() / total },
            modifier = Modifier.fillMaxWidth().height(3.dp),
        )
        Text(
            text = pluralStringResource(R.plurals.session_progress, total, done, total),
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/**
 * The plan, grouped the way it was written.
 *
 * A flat list of eighteen rows is a wall; the blocks are the structure the user
 * already has in their head, so the list shows them — which also makes a
 * superset's two exercises visibly one thing rather than two adjacent rows.
 */
@Composable
private fun StepList(uiState: SessionUiState, steps: List<SessionStep>, actions: SessionActions) {
    val currentId = uiState.current?.id
    // Once per session, not once per row: the answer is the same for every row
    // and working it out per row walks the whole plan each time.
    val positions = remember(steps) { uiState.session?.setPositions().orEmpty() }
    // What each finished exercise asks of next time, per block: the same lift in two blocks is two questions.
    val plans = remember(steps, uiState.exerciseSteps) { steps.plansByBlock(uiState.exerciseSteps) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("session:list"),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        steps.groupBy(SessionStep::blockIndex).forEach { (_, blockSteps) ->
            item(key = "header-${blockSteps.first().id.value}") {
                BlockHeader(
                    blockSteps.blockTitle(uiState),
                    plans[blockSteps.first().blockIndex].orEmpty(),
                    uiState.exerciseNames,
                )
            }

            items(blockSteps, key = { it.id.value }) { step ->
                StepRow(
                    step = step,
                    name = (step as? SessionStep.Work)?.let { uiState.nameOf(it.exerciseId) }.orEmpty(),
                    position = positions[step.position],
                    isCurrent = step.id == currentId,
                    onClick = {
                        // A live session edits through the card, so a tap just
                        // moves the card here. A finished one has no card.
                        if (uiState.isFinished) actions.onEditStep(step.id) else actions.onSelectStep(step.id)
                    },
                )
            }
        }
    }
}

/**
 * A dot plus its name, in the set type's own accent.
 *
 * The dot alone would need a legend; the word alone would be four grey labels
 * down the column. Together the colour does the scanning and the word removes
 * the ambiguity.
 */
@Composable
private fun SetTypeTag(type: WorkSetType) {
    val accents = LocalSetTypeAccents.current
    val accent = when (type) {
        WorkSetType.WARMUP -> accents.warmup
        WorkSetType.WORKING -> accents.working
        WorkSetType.BACKOFF -> accents.backoff
        WorkSetType.DROP -> accents.drop
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 10.dp)) {
        Box(Modifier.size(SET_TYPE_DOT.dp).background(accent, CircleShape))
        Text(
            text = stringResource(type.labelRes()),
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(start = 6.dp).width(SET_TYPE_LABEL.dp),
        )
    }
}

private fun WorkSetType.labelRes(): Int = when (this) {
    WorkSetType.WARMUP -> R.string.set_type_warmup
    WorkSetType.WORKING -> R.string.set_type_working
    WorkSetType.BACKOFF -> R.string.set_type_backoff
    WorkSetType.DROP -> R.string.set_type_drop
}

/**
 * A block's name, and once its sets are done, what they ask of next time — named
 * per exercise only in a superset, where there is more than one to tell apart.
 */
@Composable
private fun BlockHeader(title: String, plans: List<ProgressionReadiness>, names: Map<ExerciseId, String>) {
    val lines = plans.mapNotNull { plan ->
        plan.nextTime()?.let { line ->
            if (plans.size >
                1
            ) {
                stringResource(R.string.coach_next_named, names[plan.exerciseId].orEmpty(), line)
            } else {
                line
            }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Eyebrow(title)
        lines.forEach { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("session:nextTime"),
            )
        }
    }
}

/** Each block's finished working groups, judged for next time — one per exercise and prescription. */
private fun List<SessionStep>.plansByBlock(steps: Map<ExerciseId, Grams>): Map<Int, List<ProgressionReadiness>> =
    filterIsInstance<SessionStep.Work>()
        .filter { it.type == WorkSetType.WORKING }
        .groupBy { Triple(it.blockIndex, it.exerciseId, it.effort) }
        .mapNotNull { (key, group) ->
            val (block, exercise, _) = key
            ProgressionReadiness.of(
                group.sortedBy(SessionStep.Work::position),
                steps[exercise] ?: Exercise.DEFAULT_WEIGHT_STEP,
            )
                ?.let { block to it }
        }
        .groupBy({ it.first }, { it.second })

/** Names the block by its exercises, the same way the routine editor titles it. */
@Composable
private fun List<SessionStep>.blockTitle(uiState: SessionUiState): String = filterIsInstance<SessionStep.Work>()
    .map { uiState.nameOf(it.exerciseId) }
    .distinct()
    .joinToString(" + ")
    .ifBlank { stringResource(R.string.session_rest) }

@Composable
private fun StepRow(step: SessionStep, name: String, position: SetPosition?, isCurrent: Boolean, onClick: () -> Unit) {
    val done = step.isSettled
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            )
            // Every row is tappable, settled or not: correcting a mistyped
            // weight is the most common thing anyone wants from a log.
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        // The set type as a colour, not a word repeated down the column: the
        // dot carries it at a glance and the label spells it out for the kinds
        // that change how the set is performed.
        (step as? SessionStep.Work)?.let { SetTypeTag(it.type) }

        Text(
            text = step.rowLabel(name, position),
            style = MaterialTheme.typography.bodyMedium,
            color =
            if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = step.resultLabel(),
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Reached only once every step is settled — the session's own empty state. */
@Composable
private fun AllDoneCard(actions: SessionActions) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.session_all_done), style = MaterialTheme.typography.titleLarge)
        Button(
            onClick = actions.onFinish,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("session:finishAll"),
        ) {
            Text(stringResource(R.string.session_finish))
        }
    }
}

@Composable
private fun FinishDialog(onFinish: () -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.session_finish_title)) },
        text = { Text(stringResource(R.string.session_finish_body)) },
        confirmButton = {
            TextButton(onClick = onFinish, modifier = Modifier.testTag("session:confirmFinish")) {
                Text(stringResource(R.string.session_finish))
            }
        },
        dismissButton = {
            // Discarding is the only delete in the app, and only while live —
            // an abandoned warm-up is not history worth keeping.
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.session_discard)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwapSheet(uiState: SessionUiState, onPick: (ExerciseId) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Eyebrow(stringResource(R.string.session_swap_title), Modifier.padding(bottom = 8.dp))
            LazyColumn(Modifier.fillMaxWidth().height(SWAP_SHEET_HEIGHT.dp)) {
                itemsIndexed(uiState.swapChoices, key = { _, e -> e.id.value }) { _, exercise ->
                    Text(
                        text = exercise.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(exercise.id) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        }
    }
}

/** A big, unmissable circle: the one control that matters during a set. */
@Composable
internal fun LogButton(onClick: () -> Unit, modifier: Modifier = Modifier, labelRes: Int = R.string.session_log) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        modifier = modifier.height(56.dp).testTag("session:log"),
    ) {
        Icon(Icons.Default.Check, contentDescription = stringResource(labelRes))
        Text(stringResource(labelRes), Modifier.padding(start = 8.dp))
    }
}

@Composable
internal fun StepperButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: Int,
    onClick: () -> Unit,
) {
    // 44 dp, not 36: these are pressed mid-set with tired, often chalked hands,
    // and Material's minimum touch target exists for exactly that case.
    IconButton(onClick = onClick, modifier = Modifier.size(STEPPER_TARGET.dp)) {
        Icon(icon, contentDescription = stringResource(description), modifier = Modifier.size(STEPPER_ICON.dp))
    }
}

internal val AddIcon = Icons.Default.Add
internal val RemoveIcon = Icons.Default.Close

private const val SWAP_SHEET_HEIGHT = 420

/** Fixed label width so the exercise names below still line up in a column. */
private const val SET_TYPE_LABEL = 52
private const val SET_TYPE_DOT = 8
private const val STEPPER_TARGET = 44
private const val STEPPER_ICON = 20
