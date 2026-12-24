package com.sirelon.marsroverphotos.presentation.theme

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Centralized motion tokens (durations + easing) for the app's transitions.
 *
 * Why this exists: the cross-screen container fade and the shared-element bounds morph must share
 * one timing curve, otherwise the fade (a tween) and the bounds (a default spring) desync and the
 * photo "open" looks disconnected. Keeping the durations here also lets the Photos↔viewer open
 * (declared on the Images nav entry) and pop (declared on the NavDisplay) stay in lockstep.
 *
 * See docs/DESIGN_SYSTEM.md › Motion.
 */
object AppMotion {

    /** Standard screen-to-screen (slide) navigation — snappier than the previous 600 ms. */
    const val ScreenEnterMs = 400

    /** Fade applied to the outgoing screen on a standard slide nav. */
    const val ScreenExitFadeMs = 250

    /**
     * Shared-element container transform (photo grid/list ↔ fullscreen viewer). The NavDisplay
     * transition window (the container fade) and the shared-bounds spec below share this single
     * duration so the element morph and the cross-screen fade move together.
     */
    const val SharedContainerMs = 400

    /** 10s — What's New story: how long one page's progress segment takes to fill before advancing. */
    const val StoryPageMs = 10_000

    /**
     * 250ms — What's New story: how long the current segment takes to run out its remaining fill
     * when the user skips ahead, instead of snapping it.
     */
    const val StoryCatchUpMs = 250

    /** 420ms — What's New story: one-shot fade/scale of the whole story when the screen appears. */
    const val StoryEnterMs = 420

    /**
     * 250ms — a swiped card flying off the deck from rest, and flying back in on Undo. A card thrown
     * harder than that keeps the speed of the finger and takes less, down to [CardSwipeMinMs].
     */
    const val CardSwipeMs = 250

    /** 120ms — the shortest flight of a thrown card, however fast the finger was. */
    const val CardSwipeMinMs = 120

    /** 500ms — one leg of the swipe hint: the top card leaning to one side, or coming back from it. */
    const val SwipeHintMs = 500

    /** 120ms — a cue that a drag has passed its threshold (the ring on a deck card) fading in or out. */
    const val ThresholdCueMs = 120

    /**
     * A dragged card returning to rest when it is released short of its threshold. A spring, so it
     * starts at the speed the finger let go with; it overshoots its rest place slightly.
     */
    val CardSettle: SpringSpec<Float> = spring(dampingRatio = 0.8f, stiffness = 800f)

    /** Material 3 "emphasized" easing (reused from the segmented-control indicator). */
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Bounds spec for the photo container transform — matches [SharedContainerMs] + [Emphasized]. */
    @OptIn(ExperimentalSharedTransitionApi::class)
    val PhotoBoundsTransform = BoundsTransform { _, _ -> tween(SharedContainerMs, easing = Emphasized) }

    /** Bounds spec for the favorite heart shared element — same curve as the photo. */
    @OptIn(ExperimentalSharedTransitionApi::class)
    val FavoriteBoundsTransform = BoundsTransform { _, _ -> tween(SharedContainerMs, easing = Emphasized) }

    /** Bounds spec for text/badge elements — linear tween avoids spring overshoot on text bounds. */
    @OptIn(ExperimentalSharedTransitionApi::class)
    val TextBoundsTransform = BoundsTransform { _, _ -> tween(SharedContainerMs, easing = FastOutSlowInEasing) }
}
