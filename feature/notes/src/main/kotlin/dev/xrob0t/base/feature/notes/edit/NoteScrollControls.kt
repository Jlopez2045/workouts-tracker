package dev.xrob0t.base.feature.notes.edit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.xrob0t.base.feature.notes.NoteRow
import dev.xrob0t.base.feature.notes.R
import dev.xrob0t.base.feature.notes.SectionMark
import dev.xrob0t.base.feature.notes.markAt
import dev.xrob0t.base.feature.notes.sectionMarks
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * Two ways to cover ground in a long note, sitting over the text rather than in
 * a bar: the note is what the screen is for, and chrome that is always there is
 * chrome that is never needed at the moment it appears.
 *
 * @param headings the rows that are section headings, which is what "next" and
 *   "previous" step through.
 */
@Composable
internal fun BoxScope.NoteScrollControls(
    listState: LazyListState,
    rows: List<NoteRow>,
    isAllOpen: Boolean,
    onToggleAll: () -> Unit,
) {
    // Shown while the note is moving and for a moment after, then out of the
    // way. Controls parked permanently over a page of prose cover the words at
    // the end of every line they cross — and these are wanted at the moment of
    // travelling, which is exactly when a scroll has just happened. They appear
    // on the way in, too, so the feature is discovered rather than remembered.
    var used by remember { mutableIntStateOf(0) }
    var showing by remember { mutableStateOf(true) }

    // Unless there is nothing to scroll. A scroll is how they are summoned back,
    // so hiding them on a note that fits the screen — a long one with every
    // section closed is exactly that — would hide "open everything" behind the
    // one gesture the page cannot perform.
    val movable = listState.canScrollForward || listState.canScrollBackward

    LaunchedEffect(listState.isScrollInProgress, used, movable) {
        showing = true
        if (movable && !listState.isScrollInProgress) {
            delay(IDLE_MILLIS)
            showing = false
        }
    }

    ScrollIndex(listState, rows)

    AnimatedVisibility(
        visible = showing,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 24.dp),
    ) {
        JumpButtons(
            listState = listState,
            rows = rows,
            isAllOpen = isAllOpen,
            onToggleAll = {
                used++
                onToggleAll()
            },
            onUse = { used++ },
        )
    }
}

/**
 * The three controls, in the order a thumb reaches them.
 *
 * "Open everything" is furthest from the thumb because it is the one you press
 * once; the two that move the page are nearest, and the one that goes *down* —
 * which is where reading goes — is nearest of all.
 */
@Composable
private fun JumpButtons(
    listState: LazyListState,
    rows: List<NoteRow>,
    isAllOpen: Boolean,
    onToggleAll: () -> Unit,
    onUse: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // With the top bar out of the way while reading, "open everything" has
        // to live where the thumb already is rather than in a bar that is not on
        // screen when it is wanted.
        JumpButton(
            icon = Icons.AutoMirrored.Filled.List,
            description = stringResource(if (isAllOpen) R.string.note_collapse_all else R.string.note_expand_all),
            tag = "note:toggleAll",
            onJump = onToggleAll,
            onHold = { onToggleAll() },
        )

        JumpButton(
            icon = Icons.Default.KeyboardArrowUp,
            description = stringResource(R.string.note_scroll_up),
            tag = "note:jumpUp",
            onJump = {
                onUse()
                scope.launch { listState.jumpToHeading(rows, forward = false) }
            },
            onHold = {
                onUse()
                listState.driftTo(up = true)
            },
        )

        JumpButton(
            icon = Icons.Default.KeyboardArrowDown,
            description = stringResource(R.string.note_scroll_down),
            tag = "note:jumpDown",
            onJump = {
                onUse()
                scope.launch { listState.jumpToHeading(rows, forward = true) }
            },
            onHold = {
                onUse()
                listState.driftTo(up = false)
            },
        )
    }
}

/**
 * A tap steps one section; holding runs the whole way and stops when you let go.
 *
 * Two gestures on one control, which works because they are the same intent at
 * two scales — and because holding *keeps* moving rather than teleporting, so a
 * finger lifted halfway leaves you halfway rather than somewhere you did not ask
 * for. The haptic tick when the drift starts is what tells you the hold took,
 * with no second control to look at.
 */
@Composable
private fun JumpButton(
    icon: ImageVector,
    description: String,
    tag: String,
    onJump: () -> Unit,
    onHold: suspend () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val presses = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()

    // The hold is a job rather than a call, because the finger lifting has to be
    // able to end it. Without that, holding is not "keep going while I hold" but
    // "commit to the far end of the note", and a note is long.
    var drift by remember { mutableStateOf<Job?>(null) }

    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = CONTROL_ALPHA),
        tonalElevation = 3.dp,
        modifier = Modifier
            .size(TOUCH_TARGET.dp)
            .testTag(tag)
            // Described once, on the control as a whole: a screen reader
            // announces one button with one action, not an icon and a surface.
            .semantics(mergeDescendants = true) {
                contentDescription = description
                onClick {
                    onJump()
                    true
                }
            }
            .indication(presses, ripple())
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        val press = PressInteraction.Press(offset)
                        scope.launch { presses.emit(press) }
                        val released = tryAwaitRelease()
                        drift?.cancel()
                        drift = null
                        scope.launch {
                            presses.emit(
                                if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                            )
                        }
                    },
                    onTap = { onJump() },
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        drift = scope.launch { onHold() }
                    },
                )
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

/**
 * The rail down the side, and the label that says where a drag has got to.
 *
 * The part that *listens* is a narrow strip at each edge — both edges, because
 * which thumb is free is not something an app gets to decide. The part that
 * *draws* is the whole overlay: a label constrained to the width of the strip it
 * belongs to would be a bubble nobody can read.
 *
 * Dragging it is a coarse instrument — the whole note in one screen height —
 * which is why the label names the section rather than the percentage:
 * "Programming" is a place, "62%" is a number.
 */
@Composable
private fun BoxScope.ScrollIndex(listState: LazyListState, rows: List<NoteRow>) {
    val itemCount = listState.layoutInfo.totalItemsCount
    if (itemCount < MIN_ROWS_FOR_INDEX) return

    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var labelRow by remember { mutableIntStateOf(0) }
    val marks = remember(rows) { rows.sectionMarks() }

    val railAlpha by animateFloatAsState(
        targetValue = if (isDragging || listState.isScrollInProgress) RAIL_ALPHA else 0f,
        label = "rail",
    )

    val seekTo: (Float) -> Unit = { fraction ->
        dragFraction = fraction.coerceIn(0f, 1f)
        scope.launch { seek(listState, rows, dragFraction, itemCount) { labelRow = it } }
    }

    val grab: () -> Unit = {
        isDragging = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    BoxWithConstraints(Modifier.matchParentSize()) {
        val height = constraints.maxHeight.toFloat()

        Edge(Alignment.CenterEnd, itemCount, grab, seekTo) { isDragging = false }
        Edge(Alignment.CenterStart, itemCount, grab, seekTo) { isDragging = false }

        Rail(
            alpha = railAlpha,
            position = if (isDragging) dragFraction else listState.progress(),
            modifier = Modifier.align(Alignment.CenterEnd),
        )

        val rulerAlpha by animateFloatAsState(if (isDragging) 1f else 0f, label = "ruler")

        if (rulerAlpha > 0f) {
            SectionRuler(
                marks = marks,
                here = marks.markAt(labelRow),
                detail = rows.getOrNull(labelRow)?.section?.title.orEmpty(),
                position = dragFraction,
                height = height,
                modifier = Modifier.matchParentSize().alpha(rulerAlpha),
            )
        }
    }
}

/**
 * The index itself: the note's chapters, laid out where they actually are.
 *
 * Showing only the section under the finger answers "where am I" and nothing
 * else. Showing the ones around it answers the question a fast scroll is really
 * asking — *how far to the part I want* — because the names above and below are
 * the distance, and the one under the thumb is the position.
 *
 * It draws its own [Box] rather than borrowing the caller's: alignment inside a
 * box is parent data, and parent data handed to something that is not that box
 * is quietly ignored — which is an index that lands on top of the words instead
 * of down the edge.
 *
 * Each name carries its own backing, because this is drawn over prose and text
 * on text is text nobody can read.
 */
@Composable
private fun SectionRuler(
    marks: List<SectionMark>,
    here: SectionMark?,
    detail: String,
    position: Float,
    height: Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        marks.forEach { mark ->
            Mark(
                mark = mark,
                isHere = mark.row == here?.row,
                detail = detail,
                // Nearness to the thumb, not position in the list: the names
                // being reached for grow and steady, the rest stand back. It is
                // the same idea as a magnifier — the index stays one glance
                // wide however many chapters are in it.
                nearness = (1f - (mark.fraction - position).absoluteValue / FALLOFF).coerceIn(0f, 1f),
                height = height,
            )
        }
    }
}

/** One name on the index: how close the thumb is decides how present it is. */
@Composable
private fun BoxScope.Mark(mark: SectionMark, isHere: Boolean, detail: String, nearness: Float, height: Float) {
    val emphasis by animateFloatAsState(nearness, spring(stiffness = Spring.StiffnessMediumLow), label = "near")

    val faded = lerp(MARK_MIN_ALPHA, 1f, emphasis)
    val scale = lerp(MARK_MIN_SCALE, 1f, emphasis)
    val slide = lerp(MARK_SLIDE, 0f, emphasis)

    Box(
        Modifier
            .align(Alignment.TopEnd)
            .offset {
                // Kept clear of both ends, so the first and last names are
                // readable rather than half under a system bar.
                val y = (mark.fraction * height).roundToInt()
                IntOffset(x = 0, y = y.coerceIn(MARK_EDGE, (height - MARK_EDGE).roundToInt()))
            }
            .graphicsLayer {
                alpha = faded
                scaleX = scale
                scaleY = scale
                translationX = slide * density
                transformOrigin = TransformOrigin(pivotFractionX = 1f, pivotFractionY = 0.5f)
            }
            .padding(end = MARK_INSET.dp),
    ) {
        if (isHere) {
            SectionLabel(mark.title, detail.takeIf { it != mark.title }.orEmpty())
        } else {
            Text(
                text = mark.title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .widthIn(max = MARK_WIDTH.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = MARK_BACKING))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

/**
 * The rail, and the thumb riding it.
 *
 * Present whenever the note is moving — by finger, by button, by index — so
 * there is always something saying how far through it you are, and gone the
 * moment it stops so that reading is reading. The thumb springs to where it
 * belongs rather than jumping there, which is what makes a fast scroll read as
 * one continuous movement instead of a sequence of positions.
 */
@Composable
private fun Rail(alpha: Float, position: Float, modifier: Modifier = Modifier) {
    val glide by animateFloatAsState(position, spring(stiffness = Spring.StiffnessLow), label = "thumb")

    BoxWithConstraints(
        modifier
            .padding(end = 3.dp)
            .width(RAIL_WIDTH.dp)
            .fillMaxHeight(RAIL_HEIGHT)
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = RAIL_ALPHA)),
    ) {
        val travel = constraints.maxHeight - with(LocalDensity.current) { THUMB_HEIGHT.dp.roundToPx() }

        Box(
            Modifier
                .offset { IntOffset(x = 0, y = (glide.coerceIn(0f, 1f) * travel).roundToInt()) }
                .width(RAIL_WIDTH.dp)
                .height(THUMB_HEIGHT.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

/** How far through the note the list has scrolled, near enough for a rail. */
private fun LazyListState.progress(): Float {
    val total = (layoutInfo.totalItemsCount - 1).coerceAtLeast(1)
    return (firstVisibleItemIndex.toFloat() / total).coerceIn(0f, 1f)
}

/** One edge's worth of listening: narrow, invisible, and nothing but a gesture. */
@Composable
private fun BoxScope.Edge(
    side: Alignment,
    itemCount: Int,
    onGrab: () -> Unit,
    onSeek: (Float) -> Unit,
    onRelease: () -> Unit,
) {
    Box(
        Modifier
            .align(side)
            .width(EDGE_WIDTH.dp)
            .fillMaxHeight()
            .pointerInput(itemCount) {
                detectVerticalDragGestures(
                    onDragStart = { start ->
                        onGrab()
                        onSeek(start.y / size.height)
                    },
                    onDragEnd = onRelease,
                    onDragCancel = onRelease,
                ) { change, _ -> onSeek(change.position.y / size.height) }
            },
    )
}

/** The bubble under the finger: the chapter, and the part of it being passed. */
@Composable
private fun SectionLabel(title: String, detail: String) {
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.testTag("note:scrollLabel"),
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.widthIn(max = LABEL_WIDTH.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )

            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = DETAIL_ALPHA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/**
 * Where a fraction of the way down the rail lands, and what to call it.
 *
 * The label names the section the row belongs to rather than the row itself, so
 * dragging past a paragraph in the middle of a chapter still says which chapter.
 */
private suspend fun seek(
    listState: LazyListState,
    rows: List<NoteRow>,
    fraction: Float,
    itemCount: Int,
    onRow: (Int) -> Unit,
) {
    val item = (fraction.coerceIn(0f, 1f) * (itemCount - 1)).roundToInt()
    onRow((item - LEADING_ROWS).coerceIn(0, (rows.size - 1).coerceAtLeast(0)))
    listState.scrollToItem(item)
}

/** The next heading in the direction of travel, or the end of the note. */
private suspend fun LazyListState.jumpToHeading(rows: List<NoteRow>, forward: Boolean) {
    val here = firstVisibleItemIndex
    val heads = rows.mapIndexedNotNull { index, row -> (index + LEADING_ROWS).takeIf { row is NoteRow.Head } }

    val target = if (forward) {
        heads.firstOrNull { it > here } ?: (layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
    } else {
        heads.lastOrNull { it < here } ?: 0
    }

    animateScrollToItem(target)
}

/**
 * Keeps moving for as long as the finger is down, accelerating into it.
 *
 * A frame at a time rather than one animation to the end, because the point of
 * holding is to watch the note go past and stop when you see the part you
 * wanted — the caller cancels this the moment the finger lifts. It also ends by
 * itself at the top or the bottom.
 */
private suspend fun LazyListState.driftTo(up: Boolean) {
    var speed = DRIFT_START

    while (if (up) canScrollBackward else canScrollForward) {
        withFrameNanos { }
        speed = (speed * DRIFT_ACCELERATION).coerceAtMost(DRIFT_MAX)
        scrollBy(if (up) -speed else speed)
    }
}

/** The note's title, which sits above the first row. */
private const val LEADING_ROWS = 1

private const val TOUCH_TARGET = 48
private const val CONTROL_ALPHA = 0.92f
private const val EDGE_WIDTH = 28
private const val RAIL_WIDTH = 4
private const val RAIL_HEIGHT = 0.9f
private const val RAIL_ALPHA = 0.8f

/** Clear of the rail, and near enough the edge to read as an index. */
private const val MARK_INSET = 14
private const val MARK_WIDTH = 190
private const val MARK_BACKING = 0.93f

/** How near the top or bottom edge a name may be drawn. */
private const val MARK_EDGE = 24

/** Past this much of the note away from the thumb, a name is at its quietest. */
private const val FALLOFF = 0.28f
private const val MARK_MIN_ALPHA = 0.5f
private const val MARK_MIN_SCALE = 0.88f
private const val MARK_SLIDE = 10f
private const val THUMB_HEIGHT = 56
private const val LABEL_WIDTH = 220
private const val DETAIL_ALPHA = 0.75f

/** How long the controls linger once the note has stopped moving. */
private const val IDLE_MILLIS = 2000L

/** Below this there is nothing to fast-scroll through, and a rail would be clutter. */
private const val MIN_ROWS_FOR_INDEX = 12

private const val DRIFT_START = 6f
private const val DRIFT_ACCELERATION = 1.06f
private const val DRIFT_MAX = 90f
