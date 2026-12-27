package com.sirelon.marsroverphotos.presentation.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Mars Rover Photos size scale — component dimensions and corner radii.
 *
 * Distinct from [AppSpacing] (gaps / padding on the 8dp grid): [AppSize] holds the fixed
 * measurements of design-system components — icon-box size, badge dot, card radius, hero
 * illustration sizes, content max width, etc. Reach for [AppSpacing] for spacing between things
 * and [AppSize] for how big a thing is, so neither leaves bare `.dp` literals at the call site.
 */
object AppSize {
    /** 1dp — hairline borders and dividers. */
    val hairline: Dp = 1.dp

    /** 12dp — micro glyph inside a view-count pill. */
    val iconMicro: Dp = 12.dp

    /** 14dp — small glyph beside caption text (badge icons, stat-strip icons). */
    val iconSmall: Dp = 14.dp

    /** 18dp — inline icon glyph (e.g. a paragraph's leading icon). */
    val iconInline: Dp = 18.dp

    /** 20dp — standard icon glyph inside a tinted box, or a row's trailing chevron. */
    val icon: Dp = 20.dp

    /** 24dp — standard Material icon size; the default for [com.sirelon.marsroverphotos.presentation.ui.MaterialSymbolIcon]. */
    val iconDefault: Dp = 24.dp

    /** 38dp — tinted icon-box square ([com.sirelon.marsroverphotos.presentation.ui.AppIconBox]). */
    val iconBox: Dp = 38.dp

    /** 11dp — tinted icon-box corner radius. */
    val iconBoxRadius: Dp = 11.dp

    /** 6dp — status-badge status dot. */
    val badgeDot: Dp = 6.dp

    /** 3dp — segmented-control inner inset between the pill border and its segments. */
    val segmentedControlPadding: Dp = 3.dp

    /** 2dp — gap between adjacent segments in a segmented control. */
    val segmentedControlGap: Dp = 2.dp

    /** 16dp — grouped / outlined card corner radius. */
    val cardRadius: Dp = 16.dp

    /** 2dp — resting card elevation (matches the M3 elevated [AppCard] default). */
    val cardElevationResting: Dp = 2.dp

    /** 6dp — raised card elevation on desktop hover (the subtle lift on a rover row). */
    val cardElevationHover: Dp = 6.dp

    /** 3dp — outline a card draws on itself to show a state it is in (a deck card past its swipe threshold). */
    val cardStateOutline: Dp = 3.dp

    /** 112dp — fixed width of the full-height portrait thumbnail in a rover row. */
    val roverThumbWidth: Dp = 112.dp

    /** 360dp — narrowest a rover row lays out without truncating; the Missions grid adds a column
     *  only when each column gets this much. */
    val roverRowMinWidth: Dp = 360.dp

    /** 40dp — trailing space reserved on a rover row's title line so the name/chip never
     *  collide with the overlaid top-end info button. */
    val roverInfoReserve: Dp = 40.dp

    /** 13dp — settings-row top/bottom padding. */
    val rowVerticalPadding: Dp = 13.dp

    /** 14dp — gap between a settings row's icon-box and its text. */
    val rowIconGap: Dp = 14.dp

    /** 3dp — story-screen segmented progress track height. */
    val progressTrack: Dp = 3.dp

    /** 180dp — story-screen feature image height. */
    val storyImage: Dp = 180.dp

    /** 840dp — max settings-content width; the column caps and centers only in the EXPANDED width class. */
    val contentMaxWidth: Dp = 840.dp

    /** 40dp — hero top breathing room above the mascot. */
    val heroTopPadding: Dp = 40.dp

    /** 100dp — hero mascot image. */
    val heroMascot: Dp = 100.dp

    /** 110dp — hero coral ring around the mascot. */
    val heroRing: Dp = 110.dp

    /** 140dp — hero coral radial glow. */
    val heroGlow: Dp = 140.dp

    /** 16dp — hero mascot drop-shadow elevation. */
    val heroShadow: Dp = 16.dp

    /** 56dp — large icon tile introducing a screen (e.g. the Support screen header). */
    val iconBoxHero: Dp = 56.dp

    /** 2dp — stroke of a small inline circular progress indicator sized to an icon. */
    val inlineProgressStroke: Dp = 2.dp

    /** 200dp — height of a full-width photo card with text over it (the "Today on Mars" card). */
    val photoCardHeight: Dp = 200.dp

    /** 120dp — shortest side of a deck card's photo area, so the labels over the photo fit on it. */
    val deckPhotoMinSide: Dp = 120.dp

    /** 240dp — narrowest deck card that carries the swipe hint, so its line wraps to two at most. */
    val deckHintMinWidth: Dp = 240.dp

    /** 32dp — blur radius of a photo's own copy filling the space around it when shown uncropped. */
    val photoBackdropBlur: Dp = 32.dp

    /** 44dp — circular favorite button on a photo tile (touch target, regular tile). */
    val favoriteButton: Dp = 44.dp

    /** 36dp — circular favorite button on a compact photo tile (grid cells). */
    val favoriteButtonCompact: Dp = 36.dp

    /** 56dp — minimum height of a bottom sheet's action button (Apply, Go to Sol, Cancel). */
    val sheetButtonHeight: Dp = 56.dp
}
