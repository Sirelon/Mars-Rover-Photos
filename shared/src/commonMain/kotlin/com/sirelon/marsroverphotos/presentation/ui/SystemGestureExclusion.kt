package com.sirelon.marsroverphotos.presentation.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Keeps the system's edge gestures off this element, so a horizontal drag that starts at the edge
 * of the screen reaches it. For something the user swipes sideways close to the screen edge, such
 * as a deck card.
 *
 * Platform implementations:
 * - **Android**: a swipe in from the left or right edge is the system "back". The element asks the
 *   system to leave alone a band that runs the width of the window at the element's vertical
 *   middle: the finger lands in the margin beside the element, and that is where the system
 *   decides. Android takes at most 200dp of vertical extent into account, so beside a taller
 *   element the edge above and below the band still answers to "back".
 * - **iOS**, **Desktop**: no-op; there is no such gesture over a top-level screen.
 */
@Composable
expect fun Modifier.excludeFromSystemGestures(): Modifier
