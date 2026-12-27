package com.sirelon.marsroverphotos.presentation.screens.dig

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.window.core.layout.WindowSizeClass.Companion.HEIGHT_DP_MEDIUM_LOWER_BOUND
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sirelon.marsroverphotos.data.paging.usesPageFeed
import com.sirelon.marsroverphotos.presentation.theme.AppMotion
import com.sirelon.marsroverphotos.presentation.theme.AppSize
import com.sirelon.marsroverphotos.presentation.theme.AppSpacing
import com.sirelon.marsroverphotos.presentation.theme.MarsRoverPhotosTheme
import com.sirelon.marsroverphotos.presentation.ui.AppButton
import com.sirelon.marsroverphotos.presentation.ui.AppCard
import com.sirelon.marsroverphotos.presentation.ui.AppEmptyState
import com.sirelon.marsroverphotos.presentation.ui.AppOutlinedButton
import com.sirelon.marsroverphotos.presentation.ui.AppTopBar
import com.sirelon.marsroverphotos.presentation.ui.CenteredProgress
import com.sirelon.marsroverphotos.presentation.ui.ImageLoadState
import com.sirelon.marsroverphotos.presentation.ui.MarsSnackbar
import com.sirelon.marsroverphotos.presentation.ui.MaterialSymbol
import com.sirelon.marsroverphotos.presentation.ui.MaterialSymbolIcon
import com.sirelon.marsroverphotos.presentation.ui.NetworkImage
import com.sirelon.marsroverphotos.presentation.ui.appContentWidth
import com.sirelon.marsroverphotos.presentation.ui.excludeFromSystemGestures
import com.sirelon.marsroverphotos.presentation.ui.photoContentDescription
import com.sirelon.marsroverphotos.presentation.ui.sharedPhoto
import com.sirelon.marsroverphotos.presentation.viewmodels.DigUiState
import com.sirelon.marsroverphotos.presentation.viewmodels.DigViewModel
import com.sirelon.marsroverphotos.shared.resources.Res
import com.sirelon.marsroverphotos.shared.resources.no_connection_title
import com.sirelon.marsroverphotos.shared.resources.retry
import com.sirelon.marsroverphotos.utils.formatDisplayDate
import com.sirelon.marsroverphotos.utils.formatThousands
import com.sirelon.marsroverphotos.utils.nasaImageLargeFallbackUrls
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.abs
import kotlin.math.roundToInt

/** Share of the card width a drag must pass to count as a swipe. */
private const val SWIPE_THRESHOLD = 0.3f

/** A release this fast, in card widths per second, swipes even when the drag was short. */
private const val FLING_WIDTHS_PER_SECOND = 1.5f

/** How far, in card widths, a swiped card travels before it is gone. */
private const val FLY_OFF_WIDTHS = 1.5f

/** Rotation of the top card at a full card width of drag, in degrees. */
private const val MAX_ROTATION = 12f

/** Width over height of a card whose photo has not loaded yet. */
private const val PLACEHOLDER_ASPECT = 4f / 3f

/** How far the shape of the photo area may be from its photo before it counts as letterboxed. */
private const val LETTERBOX_TOLERANCE = 1.02f

/** Darkens the blurred copy behind a photo so the photo stands out from it. */
private const val BACKDROP_SCRIM_ALPHA = 0.45f

/** How much the Keep or Skip button grows when the drag toward it reaches the swipe threshold. */
private const val CUE_GROWTH = 0.06f

/** How much the Keep or Skip button fades when the drag reaches the threshold of the other one. */
private const val CUE_DIM = 0.4f

/** Share of the deck width the wash on a screen edge covers. */
private const val EDGE_GLOW_SPAN = 0.3f

/** Opacity of the edge wash at its edge, for a drag at the swipe threshold. */
private const val EDGE_GLOW_ALPHA = 0.4f

/** How far the swipe hint leans the top card, as a share of the swipe threshold: short of a swipe. */
private const val HINT_LEAN = 0.75f

/** How long the card rests before the swipe hint moves it, so the photo is seen first. */
private const val HINT_REST_MS = 1_500L

@Composable
fun DigScreen(
    onOpenPhoto: (photoId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DigViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.keepNotices.collect { snackbarHostState.showSnackbar("Saved to Favorites") }
    }
    val currentOnOpenPhoto by rememberUpdatedState(onOpenPhoto)
    LaunchedEffect(viewModel) {
        viewModel.openPhoto.collect { currentOnOpenPhoto(it) }
    }

    DigContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onKeep = viewModel::keep,
        onSkip = viewModel::skip,
        onUndo = viewModel::undo,
        onOpen = viewModel::open,
        onRetry = viewModel::retry,
        onSwipeHintShown = viewModel::onSwipeHintShown,
        modifier = modifier,
    )
}

@Composable
private fun DigContent(
    state: DigUiState,
    snackbarHostState: SnackbarHostState,
    onKeep: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onOpen: (DigUiState.Card) -> Unit,
    onRetry: () -> Unit,
    onSwipeHintShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppTopBar(
                title = {
                    // The count shares the line of the title, not the action slot: an action
                    // narrows the whole title area, and the subtitle then wraps and is clipped.
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "Dig", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.weight(1f))
                        if (state.keptCount > 0) {
                            // The title area ends closer to the edge than the deck does.
                            DigKeptCount(count = state.keptCount, modifier = Modifier.padding(end = AppSpacing.sm))
                        }
                    }
                },
                subtitle = {
                    Text(
                        "Dig through raw photos. Keep the good ones.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding).fillMaxSize()
        when {
            state.cards.isNotEmpty() -> DigDeck(
                cards = state.cards,
                canUndo = state.canUndo,
                showSwipeHint = state.showSwipeHint,
                snackbarHostState = snackbarHostState,
                onKeep = onKeep,
                onSkip = onSkip,
                onUndo = onUndo,
                onOpen = onOpen,
                onSwipeHintShown = onSwipeHintShown,
                modifier = contentModifier,
            )

            state.loadFailed -> AppEmptyState(
                title = stringResource(Res.string.no_connection_title),
                modifier = contentModifier,
                action = { AppButton(onClick = onRetry) { Text(stringResource(Res.string.retry)) } },
            )

            else -> Box(contentModifier) { CenteredProgress() }
        }
    }
}

/** "3 kept": how many photos this deck has kept since it opened, with the Keep heart beside it. */
@Composable
private fun DigKeptCount(count: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        MaterialSymbolIcon(
            symbol = MaterialSymbol.Favorite,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            size = AppSize.iconInline,
            filled = true,
        )
        Text(
            text = "$count kept",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * The top card and the ones under it, with the Undo / Skip / Keep row below. Each card is as tall
 * as its photo needs, so the cards differ in height and sit centred in the deck. The cards under
 * the top one are there so their photos load; they are invisible at rest, and the one right under
 * the top card fades in as the top card moves away. The top card follows a horizontal drag anywhere
 * below the top bar and tilts with it; past [SWIPE_THRESHOLD] (or on a quick fling) it flies off and
 * the swipe is reported, otherwise it springs back. The buttons and the arrow keys fly it off the
 * same way, so every path looks alike. Undo flies the card back in from the side it left.
 *
 * A drag shows where it is heading: the matching button grows and the other one fades, and a wash
 * comes up on that edge of the screen. Once the drag is past the threshold the card gets a ring and
 * the device ticks, so the user knows a release now swipes.
 *
 * While [showSwipeHint] is on, the top card carries a line that names the gesture and leans to each
 * side by itself, short of a swipe, so the cues above play without a finger. A drag takes the card
 * over from wherever the hint has it.
 *
 * In a window of compact height the card has no caption and takes the left half; the caption of
 * the top card and the buttons take the right half.
 */
@Composable
private fun DigDeck(
    cards: List<DigUiState.Card>,
    canUndo: Boolean,
    showSwipeHint: Boolean,
    snackbarHostState: SnackbarHostState,
    onKeep: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onOpen: (DigUiState.Card) -> Unit,
    onSwipeHintShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val top = cards.first()
    // The last card that flew off and where it stopped; Undo flies it back in from there.
    var lastSwipe by remember { mutableStateOf<DeckSwipe?>(null) }
    var returning by remember { mutableStateOf<DeckSwipe?>(null) }
    val offset = remember(top.photo.id) {
        Animatable(returning?.takeIf { it.photoId == top.photo.id }?.offset ?: 0f)
    }
    var flying by remember(top.photo.id) { mutableStateOf(false) }
    // True while Undo flies the card back in: it is far from its place, but nothing is being decided.
    var arriving by remember(top.photo.id) { mutableStateOf(returning?.photoId == top.photo.id) }
    var dragging by remember { mutableStateOf(false) }
    var deckWidth by remember { mutableFloatStateOf(0f) }
    var actionsFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    // What the last swipe or Undo did, until the card it leaves on top is there to be named with it.
    var pendingAction by remember { mutableStateOf<String?>(null) }
    // Read out by a screen reader: what just happened and which photo is on top now.
    var announcement by remember { mutableStateOf("") }
    // Photos of this deck that did not load. Such a card can be skipped, not kept.
    var failedPhotoIds by remember { mutableStateOf(emptySet<String>()) }
    val topFailed = top.photo.id in failedPhotoIds
    var loadedPhotoIds by remember { mutableStateOf(emptySet<String>()) }
    // Held back until there is a photo to decide about.
    val hinting = showSwipeHint && top.photo.id in loadedPhotoIds

    // The drag toward Keep (positive) or Skip (negative), 1 at the swipe threshold. A card that
    // cannot be kept shows no progress toward Keep, so it never reads as about to be kept.
    val dragProgress = remember(top.photo.id) {
        {
            val progress = if (arriving) 0f else offset.value / (deckWidth * SWIPE_THRESHOLD).coerceAtLeast(1f)
            if (top.photo.id in failedPhotoIds) progress.coerceAtMost(0f) else progress
        }
    }
    // The side a release would swipe to: 1 for Keep, -1 for Skip, 0 while the drag is short of both.
    val armed by remember(top.photo.id) {
        derivedStateOf {
            val progress = dragProgress()
            when {
                progress >= 1f -> 1
                progress <= -1f -> -1
                else -> 0
            }
        }
    }
    val ringAlpha = remember(top.photo.id) { Animatable(0f) }
    // Lets the button and edge cues go while a decided card flies off, so they are at rest when
    // the next card takes over.
    val cueStrength = remember { Animatable(1f) }
    val cueProgress = remember(top.photo.id) { { dragProgress() * cueStrength.value } }

    LaunchedEffect(top.photo.id) {
        pendingAction?.let { announcement = "$it. ${top.spokenLabel()}" }
        pendingAction = null
        cueStrength.snapTo(1f)
        if (returning?.photoId != top.photo.id) return@LaunchedEffect
        returning = null
        offset.animateTo(0f, tween(AppMotion.CardSwipeMs, easing = AppMotion.Emphasized))
        arriving = false
    }

    LaunchedEffect(top.photo.id) {
        snapshotFlow { armed }.collectLatest { side ->
            // The buttons and the arrow keys decide at once; only a drag has a threshold to feel.
            if (side != 0 && dragging) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            ringAlpha.animateTo(if (side != 0) 1f else 0f, tween(AppMotion.ThresholdCueMs))
        }
    }

    val currentOnSwipeHintShown by rememberUpdatedState(onSwipeHintShown)
    LaunchedEffect(top.photo.id, hinting) {
        if (!hinting) return@LaunchedEffect
        currentOnSwipeHintShown()
        delay(HINT_REST_MS)
        // The user has the card: a drag or a decision is not to be pulled out of their hand.
        if (dragging || flying) return@LaunchedEffect
        val lean = deckWidth * SWIPE_THRESHOLD * HINT_LEAN
        // A drag or a button interrupts these through the Animatable, which ends the hint.
        for (stop in listOf(lean, 0f, -lean, 0f)) {
            offset.animateTo(stop, tween(AppMotion.SwipeHintMs, easing = AppMotion.Emphasized))
        }
    }

    /** [velocity] is the speed the finger let go with, in px/s; 0 for a button or a key. */
    fun swipe(keep: Boolean, velocity: Float = 0f) {
        if (flying || deckWidth == 0f) return
        if (keep && top.photo.id in failedPhotoIds) return
        flying = true
        scope.launch {
            val side = if (keep) 1f else -1f
            val target = deckWidth * FLY_OFF_WIDTHS * side
            val flightMs = flightMs(distance = abs(target - offset.value), speed = velocity * side)
            launch { cueStrength.animateTo(0f, tween(flightMs)) }
            // A thrown card keeps the speed of the finger; any other starts from rest.
            val easing = if (flightMs < AppMotion.CardSwipeMs) LinearEasing else AppMotion.Emphasized
            offset.animateTo(target, tween(flightMs, easing = easing))
            lastSwipe = DeckSwipe(top.photo.id, target)
            pendingAction = if (keep) "Kept" else "Skipped"
            if (keep) onKeep() else onSkip()
        }
    }

    fun settle(velocity: Float = 0f) {
        scope.launch { offset.animateTo(0f, AppMotion.CardSettle, initialVelocity = velocity) }
    }

    fun undo() {
        // A card still flying off has not been reported yet; undoing now would restore the swipe
        // before it, and then the pending Keep or Skip would land on the restored card.
        if (flying) return
        returning = lastSwipe
        lastSwipe = null
        pendingAction = "Brought back"
        onUndo()
    }

    // One detector serves every card, so a flick that starts while the last card is still flying off
    // moves the next one. These read the card that is on top now.
    val onDrag by rememberUpdatedState { amount: Float ->
        // Undispatched: a quick flick can end before a dispatched move has run, and the release
        // would then read a card that is short of the threshold.
        if (!flying) scope.launch(start = CoroutineStart.UNDISPATCHED) { offset.snapTo(offset.value + amount) }
    }
    val onRelease by rememberUpdatedState { speed: Float ->
        val flingSpeed = deckWidth * FLING_WIDTHS_PER_SECOND
        val keep = !topFailed && (armed == 1 || speed > flingSpeed)
        when {
            flying -> Unit
            keep || armed == -1 || speed < -flingSpeed -> {
                // A flick decides on release, short of the threshold.
                if (armed == 0) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                swipe(keep = keep, velocity = speed)
            }
            else -> settle(velocity = speed)
        }
    }

    val onCancel by rememberUpdatedState { if (!flying) settle() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    // A window too short to stack the card on the buttons puts the caption and the buttons beside it.
    val sideBySide = !currentWindowAdaptiveInfo().windowSizeClass
        .isHeightAtLeastBreakpoint(HEIGHT_DP_MEDIUM_LOWER_BOUND)

    val deck: @Composable (Modifier) -> Unit = { deckModifier ->
        Box(
            modifier = deckModifier.onSizeChanged { deckWidth = it.width.toFloat() },
            contentAlignment = Alignment.Center,
        ) {
            // Drawn under-card first. Keyed by photo, so the card under the top one keeps its
            // loaded image when it moves up.
            cards.asReversed().forEach { card ->
                key(card.photo.id) {
                    val isTop = card.photo.id == top.photo.id
                    DigCard(
                        card = card,
                        // Only the top card opens: the ones under it are covered.
                        onOpen = if (isTop) {
                            { if (!flying) onOpen(card) }
                        } else {
                            null
                        },
                        dragProgress = if (isTop) dragProgress else NoDrag,
                        ringAlpha = { if (isTop) ringAlpha.value else 0f },
                        showSwipeHint = isTop && hinting,
                        onLoaded = { loadedPhotoIds = loadedPhotoIds + card.photo.id },
                        onLoadFailed = { failedPhotoIds = failedPhotoIds + card.photo.id },
                        captioned = !sideBySide,
                        modifier = if (isTop) {
                            Modifier
                                // A swipe may start at the edge of the screen, where Android's
                                // "back" gesture would take it.
                                .excludeFromSystemGestures()
                                .graphicsLayer {
                                    translationX = offset.value
                                    rotationZ = offset.value / size.width.coerceAtLeast(1f) * MAX_ROTATION
                                }
                        } else {
                            // Waiting under the top card: not something to read out yet.
                            val isNext = card.photo.id == cards.getOrNull(1)?.photo?.id
                            // Faded, not scaled: a blurred backdrop is drawn again for every
                            // size, so a card that grows with the drag flickers. Invisible at
                            // rest, because a taller card would show around a shorter top one.
                            Modifier.clearAndSetSemantics {}.graphicsLayer {
                                alpha = if (isNext) {
                                    (abs(offset.value) / (deckWidth * SWIPE_THRESHOLD).coerceAtLeast(1f)).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            }
                        },
                    )
                }
            }
            if (announcement.isNotEmpty()) {
                // For a screen reader only: a swipe changes the screen without moving its focus.
                Text(
                    text = announcement,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .graphicsLayer { alpha = 0f }
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    maxLines = 1,
                )
            }
            // Inside the deck, so it never covers Skip and Keep.
            MarsSnackbar(
                snackbarHostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
    val actions: @Composable () -> Unit = {
        DigActions(
            canUndo = canUndo,
            canKeep = !topFailed,
            dragProgress = cueProgress,
            onKeep = { swipe(keep = true) },
            onSkip = { swipe(keep = false) },
            onUndo = ::undo,
            modifier = Modifier.onFocusChanged { actionsFocused = it.hasFocus },
        )
    }

    Box(
        modifier = modifier
            // On the whole area, not on the card: a card is only as tall as its photo, and a swipe
            // beside a short one counts too. A tap still reaches the card and the buttons.
            .pointerInput(Unit) {
                val velocity = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = {
                        velocity.resetTracking()
                        dragging = true
                    },
                    onDragEnd = {
                        dragging = false
                        onRelease(velocity.calculateVelocity().x)
                    },
                    onDragCancel = {
                        dragging = false
                        onCancel()
                    },
                ) { change, dragAmount ->
                    change.consume()
                    // With the moves batched into this event: a quick flick has few events.
                    velocity.addPointerInputChange(change)
                    onDrag(dragAmount)
                }
            }
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { event ->
                // On a focused button the arrow keys move the focus, as they do everywhere else.
                if (actionsFocused || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight -> { swipe(keep = true); true }
                    Key.DirectionLeft -> { swipe(keep = false); true }
                    else -> false
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        val contentModifier = Modifier
            .appContentWidth()
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md)
        if (sideBySide) {
            Row(
                modifier = contentModifier,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Above the column beside it, so a card flying off to the right passes over it.
                deck(Modifier.weight(1f).fillMaxHeight().zIndex(1f))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
                ) {
                    DigCardCaption(card = top)
                    actions()
                }
            }
        } else {
            Column(modifier = contentModifier) {
                deck(Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(AppSpacing.lg))
                actions()
            }
        }
        DigEdgeGlow(progress = cueProgress, modifier = Modifier.matchParentSize())
    }
}

/** The drag of a card that is not being dragged: the ones waiting under the top card. */
private val NoDrag: () -> Float = { 0f }

/**
 * How long a swiped card takes to fly [distance] px. One thrown faster than the standard flight
 * keeps the [speed] of the finger (px/s toward the side it leaves by); any other takes
 * [AppMotion.CardSwipeMs].
 */
private fun flightMs(distance: Float, speed: Float): Int {
    if (speed <= 0f) return AppMotion.CardSwipeMs
    return (distance / speed * 1000f).toInt().coerceIn(AppMotion.CardSwipeMinMs, AppMotion.CardSwipeMs)
}

/**
 * A wash on the screen edge the top card is heading for: coral on the right for Keep, neutral on
 * the left for Skip, as strong as the drag is far. Drawn over the deck and takes no input.
 * [progress] is the drag toward Keep (positive) or Skip (negative), 1 at the swipe threshold.
 */
@Composable
private fun DigEdgeGlow(progress: () -> Float, modifier: Modifier = Modifier) {
    val keep = MaterialTheme.colorScheme.secondary
    val skip = MaterialTheme.colorScheme.outline
    Spacer(
        modifier.drawBehind {
            val drag = progress()
            val strength = abs(drag).coerceIn(0f, 1f)
            if (strength == 0f) return@drawBehind
            val span = size.width * EDGE_GLOW_SPAN
            val color = if (drag > 0f) keep else skip
            val edge = if (drag > 0f) size.width else 0f
            val inner = if (drag > 0f) size.width - span else span
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(color.copy(alpha = EDGE_GLOW_ALPHA), color.copy(alpha = 0f)),
                    startX = edge,
                    endX = inner,
                ),
                topLeft = Offset(minOf(edge, inner), 0f),
                size = Size(span, size.height),
                alpha = strength,
            )
        },
    )
}

/** A card that left the deck: which photo, and the offset it flew off to. */
private data class DeckSwipe(val photoId: String, val offset: Float)

/**
 * One photo of the deck, with what it is under it when [captioned]. The photo area takes the shape of the photo:
 * the full card width, and the height the photo needs at that width. Only when the deck has less
 * room than that, or the photo is so wide that the labels over it would not fit
 * ([AppSize.deckPhotoMinSide]), is it letterboxed over a blurred copy of itself. Until the photo has
 * loaded the area has the shape of [PLACEHOLDER_ASPECT] and shows a spinner; when the photo does
 * not load, the area says so and [onLoadFailed] is called; when it does, [onLoaded] is.
 * [showSwipeHint] puts the line that explains the swipe over the photo.
 *
 * A tap calls [onOpen], which shows the photo full screen; null for the cards under the top one.
 * [dragProgress] is the drag toward Keep (positive) or Skip (negative), 1 at the swipe threshold;
 * it fades in the matching label. [ringAlpha] is 1 once a release would swipe the card; it shows
 * a ring in the colour of that side. Both are read only in the draw phase.
 */
@Composable
private fun DigCard(
    card: DigUiState.Card,
    onOpen: (() -> Unit)?,
    dragProgress: () -> Float,
    ringAlpha: () -> Float,
    showSwipeHint: Boolean,
    onLoaded: () -> Unit,
    onLoadFailed: () -> Unit,
    captioned: Boolean,
    modifier: Modifier = Modifier,
) {
    val keepRing = MaterialTheme.colorScheme.secondary
    val skipRing = MaterialTheme.colorScheme.outline
    // How the load of the photo ended; null while it runs. It stays with the card as the card
    // moves up the deck, so the top card has its shape from its first frame.
    var load by remember { mutableStateOf<ImageLoadState?>(null) }
    val aspectRatio = (load as? ImageLoadState.Loaded)?.aspectRatio ?: PLACEHOLDER_ASPECT
    AppCard(
        modifier = modifier
            // With its caption the card is as wide as the deck. Without one it is the photo, as
            // large as the deck lets it be, but wide enough for the hint while that is up.
            .then(
                if (captioned) {
                    Modifier.fillMaxWidth()
                } else {
                    val minWidth = if (showSwipeHint) AppSize.deckHintMinWidth else AppSize.deckPhotoMinSide
                    Modifier.photoFit(aspectRatio, minWidth = minWidth)
                },
            )
            .thresholdRing(
                shape = MaterialTheme.shapes.large,
                width = AppSize.cardStateOutline,
                alpha = ringAlpha,
                color = { if (dragProgress() >= 0f) keepRing else skipRing },
            ),
        onClick = onOpen,
        onClickLabel = "Open full screen",
    ) {
        // A photo with labels over it: a permanently dark region, see DESIGN_SYSTEM.md › Color.
        MarsRoverPhotosTheme(darkTheme = true) {
            // True when the photo area does not have the shape of the photo, so bars show around it.
            var areaRatio by remember { mutableFloatStateOf(0f) }
            val letterboxed = areaRatio > 0f &&
                maxOf(areaRatio / aspectRatio, aspectRatio / areaRatio) > LETTERBOX_TOLERANCE
            Box(
                modifier = Modifier
                    .then(
                        if (captioned) Modifier.weight(1f, fill = false).photoHeight(aspectRatio) else Modifier.fillMaxSize(),
                    )
                    .onSizeChanged { areaRatio = if (it.height > 0) it.width.toFloat() / it.height else 0f }
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.background),
            ) {
                val photo = card.photo
                val chain = remember(photo.imageUrl) { nasaImageLargeFallbackUrls(photo.imageUrl) }
                // The key the photo grids write too, so the viewer opens on this bitmap.
                val cacheKey = "photo_${photo.id}"
                if (letterboxed && load is ImageLoadState.Loaded) {
                    // Fills the bars around the photo; reads the photo's own bitmap as its placeholder.
                    NetworkImage(
                        modifier = Modifier.fillMaxSize().blur(AppSize.photoBackdropBlur),
                        contentScale = ContentScale.Crop,
                        showPlaceholder = false,
                        imageUrl = chain.first(),
                        fallbackUrls = chain.drop(1),
                        roverId = null,
                        placeholderCacheKey = cacheKey,
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = BACKDROP_SCRIM_ALPHA)),
                    )
                }
                NetworkImage(
                    // Grows into the full-screen viewer; only the top card can be opened.
                    modifier = Modifier.fillMaxSize().sharedPhoto(photo.id, enabled = onOpen != null),
                    contentScale = ContentScale.Fit,
                    showPlaceholder = false,
                    imageUrl = chain.first(),
                    fallbackUrls = chain.drop(1),
                    roverId = photo.roverId,
                    contentDescription = photo.photoContentDescription(),
                    cacheKey = cacheKey,
                    onLoadState = {
                        load = it
                        when (it) {
                            is ImageLoadState.Loaded -> onLoaded()
                            is ImageLoadState.Failed -> onLoadFailed()
                        }
                    },
                )
                if (load is ImageLoadState.Failed) {
                    AppEmptyState(title = "This photo did not load.", modifier = Modifier.fillMaxSize())
                }
                DragLabel(
                    text = "Keep",
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    alpha = { dragProgress().coerceIn(0f, 1f) },
                    alignment = Alignment.TopStart,
                )
                DragLabel(
                    text = "Skip",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    alpha = { (-dragProgress()).coerceIn(0f, 1f) },
                    alignment = Alignment.TopEnd,
                )
                if (showSwipeHint) {
                    SwipeHint(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            // Gives way to the Keep and Skip labels, which meet it on a short photo.
                            .graphicsLayer { alpha = (1f - abs(dragProgress()) * 2f).coerceIn(0f, 1f) },
                    )
                }
            }
        }
        if (captioned) {
            DigCardCaption(
                card = card,
                modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            )
        }
    }
}

/** "Swipe right to keep, left to skip", over the bottom of the photo until the first swipe. */
@Composable
private fun SwipeHint(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            // A screen reader takes over the swipe gesture; the buttons carry Keep and Skip there.
            .clearAndSetSemantics {}
            .padding(AppSpacing.md)
            // Not a full pill: the line wraps on a narrow card and at a large font size.
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.large)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        MaterialSymbolIcon(
            symbol = MaterialSymbol.Swipe,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            size = AppSize.icon,
        )
        Text(
            text = "Swipe right to keep, left to skip",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** The mission that took the photo, and under it the camera, the sol and the date. */
@Composable
private fun DigCardCaption(card: DigUiState.Card, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Text(
            text = card.missionName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        DigCardDetails(camera = card.cameraLabel(), taken = card.takenLabel())
    }
}

/**
 * Takes the full width, and the height a photo of [aspectRatio] (width over height) needs at that
 * width: at least [AppSize.deckPhotoMinSide], and never more than there is.
 */
private fun Modifier.photoHeight(aspectRatio: Float): Modifier = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = (width / aspectRatio).roundToInt()
        .coerceAtLeast(AppSize.deckPhotoMinSide.roundToPx())
        .coerceIn(constraints.minHeight, constraints.maxHeight)
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(width, height) { placeable.place(0, 0) }
}

/**
 * The largest size of a photo of [aspectRatio] (width over height) that fits the room there is,
 * at least [minWidth] wide and [AppSize.deckPhotoMinSide] tall while there is room for that.
 */
private fun Modifier.photoFit(aspectRatio: Float, minWidth: Dp): Modifier = layout { measurable, constraints ->
    val minHeight = AppSize.deckPhotoMinSide.roundToPx()
    val fitWidth = minOf(constraints.maxWidth.toFloat(), constraints.maxHeight * aspectRatio)
    val width = fitWidth.roundToInt().coerceAtLeast(minWidth.roundToPx()).coerceAtMost(constraints.maxWidth)
    val height = (fitWidth / aspectRatio).roundToInt().coerceAtLeast(minHeight).coerceAtMost(constraints.maxHeight)
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(width, height) { placeable.place(0, 0) }
}

/**
 * "MAST RIGHT · Sol 1,234 · May 26, 2016" on one line. When the line is too long the camera name
 * gives way first, so the sol and the date stay whole.
 */
@Composable
private fun DigCardDetails(camera: String?, taken: String, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.bodyMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier = modifier) {
        if (camera != null) {
            Text(
                text = camera,
                modifier = Modifier.weight(1f, fill = false),
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Always there, even when empty, so every card has a caption of the same height.
        Text(
            text = if (camera != null && taken.isNotEmpty()) " · $taken" else taken,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "MAST RIGHT": the full name of the camera, or its short one; null when the photo names none. */
private fun DigUiState.Card.cameraLabel(): String? =
    (photo.camera?.fullName?.takeIf { it.isNotBlank() } ?: photo.camera?.name)
        ?.replace('_', ' ')
        ?.takeIf { it.isNotBlank() }

/** "Curiosity, MAST RIGHT, Sol 1,234, May 26, 2016": the caption of the card as one spoken phrase. */
private fun DigUiState.Card.spokenLabel(): String =
    listOfNotNull(missionName, cameraLabel(), takenLabel().replace(" · ", ", ").takeIf { it.isNotEmpty() })
        .joinToString(", ")

/** "Sol 1,234 · May 26, 2016"; each part only when the photo has it. */
private fun DigUiState.Card.takenLabel(): String {
    // Spirit and Opportunity come from images.nasa.gov, which has no sol (stored as 0). A sol-keyed
    // mission shows sol 0 — Viking's first photo from the surface was taken on it.
    val sol = if (photo.sol != 0L || !photo.roverId.usesPageFeed()) "Sol ${formatThousands(photo.sol)}" else null
    val date = photo.earthDate.takeIf { it.isNotBlank() }?.let(::formatDisplayDate)
    return listOfNotNull(sol, date).joinToString(" · ")
}

/**
 * Outlines a card of [shape] with a ring of [width] drawn just inside its edge. [alpha] and
 * [color] are read in the draw phase, so the ring can fade and change side without recomposing.
 */
private fun Modifier.thresholdRing(
    shape: CornerBasedShape,
    width: Dp,
    alpha: () -> Float,
    color: () -> Color,
): Modifier = drawWithContent {
    drawContent()
    val ringAlpha = alpha()
    if (ringAlpha <= 0f) return@drawWithContent
    val stroke = width.toPx()
    drawRoundRect(
        color = color(),
        topLeft = Offset(stroke / 2, stroke / 2),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius((shape.topStart.toPx(size, this) - stroke / 2).coerceAtLeast(0f)),
        style = Stroke(stroke),
        alpha = ringAlpha,
    )
}

@Composable
private fun BoxScope.DragLabel(
    text: String,
    containerColor: Color,
    contentColor: Color,
    alpha: () -> Float,
    alignment: Alignment,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = contentColor,
        modifier = Modifier
            .align(alignment)
            // The buttons carry Keep and Skip for screen readers; the label only teaches the drag.
            .clearAndSetSemantics {}
            .padding(AppSpacing.lg)
            .graphicsLayer { this.alpha = alpha() }
            .background(containerColor, CircleShape)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
    )
}

/**
 * Undo, then Skip and Keep side by side, on the sides their swipes go to. [dragProgress] is the
 * drag toward Keep (positive) or Skip (negative), 1 at the swipe threshold: the button the drag is
 * heading for grows and the other one fades. Keep is off ([canKeep]) for a photo that did not load.
 */
@Composable
private fun DigActions(
    canUndo: Boolean,
    canKeep: Boolean,
    dragProgress: () -> Float,
    onKeep: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        IconButton(onClick = onUndo, enabled = canUndo) {
            MaterialSymbolIcon(symbol = MaterialSymbol.Undo, contentDescription = "Undo")
        }
        AppOutlinedButton(
            onClick = onSkip,
            modifier = Modifier.weight(1f).swipeCue { -dragProgress() },
        ) {
            MaterialSymbolIcon(symbol = MaterialSymbol.Close, contentDescription = null, size = AppSize.icon)
            Spacer(Modifier.width(AppSpacing.sm))
            Text("Skip")
        }
        AppButton(
            onClick = onKeep,
            enabled = canKeep,
            modifier = Modifier.weight(1f).swipeCue(dragProgress),
            // The Mars accent: on this screen it means Keep, on the button, the drag label and the ring.
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        ) {
            MaterialSymbolIcon(
                symbol = MaterialSymbol.Favorite,
                contentDescription = null,
                size = AppSize.icon,
                filled = true,
            )
            Spacer(Modifier.width(AppSpacing.sm))
            Text("Keep")
        }
    }
}

/**
 * Grows a button by [CUE_GROWTH] as the drag heads its way and fades it by [CUE_DIM] as the drag
 * heads the other way. [toward] is 1 when the drag reaches this button's swipe threshold and -1
 * at the other one's; it is read in the draw phase.
 */
private fun Modifier.swipeCue(toward: () -> Float): Modifier = graphicsLayer {
    val drag = toward()
    val scale = 1f + drag.coerceIn(0f, 1f) * CUE_GROWTH
    scaleX = scale
    scaleY = scale
    alpha = 1f - (-drag).coerceIn(0f, 1f) * CUE_DIM
}
