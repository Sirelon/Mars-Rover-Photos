# Design System — Mars Rover Photos

**Living document.** Update it whenever you add a reusable UI component, a token, or learn a
non-obvious UI/UX fact about this codebase. It exists so future sessions don't re-derive the
conventions or reinvent components under new names. Keep entries short and prescriptive, and write
each one as a statement of what exists: a component goes into the **Component index**, a token into
the section it belongs to, a gotcha under **Insights**. Words like "new", "renamed" or "no longer"
date an entry the day after it lands.

The app is **Compose Multiplatform** for Android / iOS / Desktop. The repo also contains an
experimental `webApp/` WASM shell, but the shared `:shared` UI target is still disabled there. All
shared UI lives in `shared/src/commonMain/kotlin/com/sirelon/marsroverphotos/presentation/`:
- `theme/` — color scheme, tokens (spacing, sizes, typography)
- `ui/` — reusable design-system components (the `App*` family)
- `navigation/` — the adaptive nav shell
- `screens/` — feature screens (compose tokens + `ui/` components; do not put reusable widgets here)

Signature look: near-black **M3 dark theme** (`#121212`), steel-blue **primary** (`#385C8A`),
coral **accent/secondary** (`#FC6C4B`, "the Mars accent"). Light theme is white-based.

---

## Rules (prescriptive — follow these)

### Tokens, never raw literals
- **Spacing / padding / gaps** → `AppSpacing` (`theme/AppSpacing.kt`, 8dp grid: `xs`4 `sm`8 `md`12
  `lg`16 `xl`24 `xxl`32 `x3l`48). New layout spacing should use tokens; a few older reusable
  helpers still contain inline `dp` literals and should be normalized when touched.
- **Component dimensions & corner radii** → `AppSize` (`theme/AppSize.kt`). Add a token here rather
  than inlining a size literal. If a needed value is neither a grid spacing nor a clear size, prefer
  extending `AppSize` over leaving a magic number.
- **Type** → `AppTypography` (`theme/AppTypography.kt`) semantic aliases over the M3 type scale, or
  `MaterialTheme.typography.*` directly (they resolve identically). Do **not** bake colors into type.
- **Color** → always `MaterialTheme.colorScheme.*`. **No hardcoded theme colors.** The only allowed
  exceptions are documented per-theme helpers that fill a missing M3 slot (see Insights). Apply text
  color at the call site so light/dark both work.
  - A screen that must stay dark regardless of theme (fullscreen story / viewer) is **not** an
    exception — wrap its content in `MarsRoverPhotosTheme(darkTheme = true)` and keep reading
    `MaterialTheme.colorScheme.*` inside (`screens/whatsnew/WhatsNewStoryScreen.kt`). Force the
    *theme*, not the palette: a bare `MaterialTheme(colorScheme = DarkColorPalette)` skips
    `withBrandOverrides` + dynamic color, so the screen drifts from every other surface on
    Android 12+. A file-level `private val StoryBackground = Color(0xFF0A0908)` is the wrong
    answer to this problem too.
  - The same applies to a dark **region** inside an otherwise themed screen — a photo with text laid
    over it. Wrap the photo *and* its overlay in `MarsRoverPhotosTheme(darkTheme = true)`
    (`MissionHeroSection` in `screens/MissionInfoSections.kt`) instead of hardcoding `Color.White`
    on each child: shared components (`AppBadge`, `activeStatusColor()`) then resolve their
    on-dark colors by themselves.
  - A forced-dark **fullscreen** screen also owns the system bars: pair it with
    `DisposableEffect { setStatusBarAppearance(lightIcons = true); onDispose { …false } }`, or a
    device on a light system theme draws dark status icons on your black background.
  - Scrims painted **over photography** (`Color(0x7A000000)` in `PopularScreen`/`FavoriteScreen`) are
    the standing literal exception: they darken an image for text legibility, not the theme.
  - Draw lambdas (`Canvas`, `drawBehind`) don't run in composable scope — read the colors into locals
    in the composable and capture them, rather than reaching for a constant.
- **Motion (durations / easing / shared-element specs)** → `AppMotion` (`theme/AppMotion.kt`). No raw
  `tween(600)`/`spring()` in screens or nav specs — route through `AppMotion` so the cross-screen fade
  and the shared-element bounds share one timing curve. See **Motion** below.
- **Reuse an existing token before adding one.** Scan the scale first; a new token is for when nothing
  fits, not when nothing matches exactly — a 48dp travel distance that could be `AppSpacing.x3l` does
  not need its own entry. Two things this rule does *not* ask for: don't reuse a token whose name
  belongs to another component just because the number matches (`segmentedControlPadding` is a
  segmented-control inset, not "3dp"), and don't reach for a spacing token to size a component. When
  you do add one, name it for what it is app-wide, not for the screen that needed it first.

### Components
- Reuse the `App*` family in `presentation/ui/` before writing new UI. If you need a variant, prefer a
  new design-system component over a one-off in a screen file.
- **Cards:** `AppCard` = elevated (2dp), no border. The grouped/outlined card = hairline outline +
  `surfaceContainerHigh` fill, 16dp radius, **no elevation** — a *separate* component, never a flag on
  `AppCard`.
- **Naming:** design-system components are general and `App*`-prefixed (e.g. `AppCard`, `AppChip`,
  `AppButton`). Do **not** name an app-wide reusable component after the screen it first appeared in
  (no `Settings*`, `About*` for shared pieces). Screens own only screen-specific composition.
- **Icons:** `MaterialSymbolIcon` + the `MaterialSymbol` enum (`ui/MaterialSymbolIcon.kt`). Render via
  font ligatures. The glyph's name is cleared from semantics; a screen reader hears only the
  `contentDescription`. Pass a description for an icon that stands alone (an `IconButton`), and
  `null` for one beside its own text label, which then stays silent. To add an icon, add an enum entry — the bundled font is the **full variable Material
  Symbols Outlined set**, so standard glyphs are present (verify the ligature name if unsure).

### Adaptive layout & navigation
- The **navigation** chrome (compact = bottom bar, medium/expanded = nav rail) is owned by
  **`MarsNavigationSuite`** (`navigation/MarsBottomBar.kt`). Don't add your own bottom bar / nav rail.
- A screen **does** own its own `Scaffold` + **`AppTopBar`** (title / subtitle / actions, with
  `TopAppBarDefaults.enterAlwaysScrollBehavior()` via `nestedScroll`) — that's the title bar, distinct
  from the nav chrome above. See `FavoriteScreen.kt`, `PopularScreen.kt`, `RoversScreen.kt`. Use
  `contentWindowInsets = WindowInsets()` and consume `innerPadding` in the content.
- For content that shouldn't stretch on wide windows, apply `Modifier.appContentWidth()` to the content
  container (`ui/AppContentWidth.kt`) inside a parent that centers it, rather than filling or
  re-deriving the width class by hand.
- **Don't pad for the ad slot or the navigation bar.** `MarsNavigationSuite` puts the content area in
  a `weight(1f)` box and lays `bottomChrome` (the `AdSlot`) + the `BottomAppBar` *below* it, and the
  `BottomAppBar` consumes the navigation-bar inset itself — so nothing overlaps a screen's content
  and a screen adding its own `navigationBarsPadding()`/ad-height padding just double-pads. Trailing
  `contentPadding` on a screen's list is breathing room, nothing more.
- **The banner outlives the ad slot.** `AdSlot` leaves composition every time a fullscreen
  destination collapses the chrome, so the platform ad views are retained across that on purpose:
  Android parks the `AdView` in `RetainedBanner` (`AdSlot.android.kt`), iOS parks the `BannerView`
  in `BannerAdFactoryImpl`, both paused and detached while off screen and re-attached with the ad
  still loaded. A banner destroyed with the composable discards an impression that has already been
  paid for and costs a fresh request — and an empty slot — every time a photo closes.

### Process
- There is **no Compose UI-test infra** in `shared`. A styling-only change is verified by the verify
  pair (`AGENTS.md` § Commands) plus a visual check on the desktop app
  ([DESKTOP_HOT_RELOAD.md](DESKTOP_HOT_RELOAD.md)), not by unit tests.
- **If a UI fix took more than a couple of rounds, write down what you learned** as a short note in
  **Insights / gotchas** below — descriptive, not a new rule. Lead with the symptom as it was
  reported ("laggy", "bounces back", "small pause"), then the cause, so the next reader matches on the
  behavior they're seeing rather than on a diagnosis they don't have yet. One tight bullet each; the
  goal is that the same trap costs one round next time, not four.

### Motion & shared-element transitions
- **Tokens:** `AppMotion` (`theme/AppMotion.kt`) — `ScreenEnterMs`/`ScreenExitFadeMs` (standard slide
  nav), `SharedContainerMs` (photo grid/list ↔ fullscreen viewer), `Emphasized` easing, and
  `PhotoBoundsTransform`/`FavoriteBoundsTransform`/`TextBoundsTransform`. The container fade and the
  shared-bounds morph **must share one duration** (`SharedContainerMs`) or they desync.
- **Photo ↔ viewer container transform:** apply `Modifier.sharedPhoto(id)` (grid/list item) and
  `Modifier.sharedFavorite(id)` (corner heart) from `ui/SharedPhotoTransition.kt` — the single source of
  truth for keys (`photo_<id>` / `photo_favorite_<id>`), resize mode (`scaleToBounds(Fit)` — the two ends
  are different crops, so it crossfades rather than morphs), bounds spec, and overlay clip. They no-op
  outside a `SharedTransitionLayout`+`NavDisplay`, so previews don't crash.
  - The pager applies them only to the **settled page** (`enabled = pagerState.settledPage == page`).
  - The heart flies only where a source exists (the rover Photos grid). Elsewhere
    (Favorite/Popular/deep-link) use `Modifier.navFadeEnter()` so it fades instead of popping under the
    viewer's `EnterTransition.None`.
- **Instant placeholder (no blank flash):** the source screen **writes** its thumbnail under a shared
  Coil key via `NetworkImage(cacheKey = "photo_<id>")`; the viewer **reads** it via `placeholderCacheKey`.
  Writer and reader are **separate params** (`cacheKey` vs `placeholderCacheKey`) — never the same key on
  both ends, or the thumb/full-res entries ping-pong while both are composed during the transition.
- **Progressive res:** the viewer loads `~large` first (first entry of `nasaImageLargeFallbackUrls`)
  and upgrades to `~orig` (`nasaImageOrigUrl`) only on zoom; `~large` is cached under
  `photo_large_<id>` so the upgrade is flash-free. NASA doesn't generate every size variant for
  every NASA Image Library asset (Spirit/Opportunity) — a missing one 403s — so `NetworkImage`
  walks the rest of the chain (`~medium`, then `~orig`) on a load error; the grid thumbnail does
  the same via `nasaImageSmallFallbackUrls` (`~small` → `~thumb` → `~orig`). See `NasaImageUrl.kt`.
- **Where the nav specs live:** the Photos→viewer **open** fade is on the `Images` nav entry
  (`di/NavigationModule.kt`); the **close / predictive-pop** fade is on the `NavDisplay`
  (`navigation/AppNavigation.kt`). Both use `AppMotion.SharedContainerMs`; standard slide nav uses
  `ANIM_DURATION`/`ANIM_DURATION_2` (sourced from `AppMotion`).
- **Caveats:** the placeholder only hits while the thumbnail is memory-resident (far-scrolled returns
  may miss → drawable fallback). An explicit `memoryCacheKey` decouples the cache entry from size — watch
  the **adaptive Favorite staggered grid** (variable width) for a re-decode loop. Compose shared
  transitions don't honor system **reduced-motion**.

---

## Insights / gotchas (the expensive-to-rediscover stuff)

- **A card inserted at the top of a keyed lazy list is there, but above the screen.** The list holds
  on to its first visible key, so a list resting at the top scrolls down by the new card's height.
  When a header item can arrive after the list is drawn, call `KeepGridAtTop` (Rovers, Favorites).
- **Back from the viewer, a paged grid stops short of the last viewed photo.** `scrollToItem` clamps
  to the rows the grid has, and a paged grid without placeholders has only the loaded pages. Favorites
  scrolls to a database index, so its pager keeps `enablePlaceholders = true` and the grid draws a
  square tile for a row that is not loaded. A photo in the bottom row can still end up behind the nav
  bar and the ad, which slide back in after the scroll and shrink the grid: follow the scroll with
  `keepAboveReturningChrome`.
- **Dark `surface` == `background` (`#121212`).** A card filled with `colorScheme.surface` is invisible
  against the screen in dark mode. Use a raised role (**`surfaceContainerHigh`**) for cards that must
  lift off the background. (`surfaceColorAtElevation` is **not** available in the M3 version pinned
  here — use the `surfaceContainer*` role family.)
- **No green slot in the M3 palette.** The "live/connected" green is resolved per applied theme via the
  documented luminance-based helper **`activeStatusColor()`** (`theme/AppColors.kt`; `#5BBF86` dark /
  `#2E9E63` light), not a palette token. Use the helper — never a literal green.
- **Theme-aware hero tint.** The About hero gradient top must be resolved per theme (deep navy in dark,
  soft light-blue `#DCE8F6` in light) — a fixed navy looks wrong in light. Same luminance-helper pattern.
- **Material Symbols font is the full ~10MB variable file**, not a subset — all standard glyphs render;
  no need to fall back to vector paths for common icons.
- **Brand color overrides survive dynamic color.** `Theme.kt` re-applies brand-critical slots
  (secondary/coral, secondaryContainer, tertiary, primaryContainer) on top of Material You so
  design-system components stay on-brand. The overrides are read from `DarkColorPalette` /
  `LightColorPalette`, so a brand slot is edited in the palette only. Read `Theme.kt` before touching colors.
- **`./gradlew detekt` does NOT lint `shared/commonMain`.** It only sources `androidApp` + root, so
  shared-module style violations (raw `.dp`, hardcoded theme colors) are **not** caught automatically.
  Verify shared UI by reading the diff for those rules (the `compose-design-system` skill has the
  greps) — a clean detekt run is not evidence the shared code is clean.
- **Android in-app review silently no-ops in debug.** `AppReview.requestReview()` returns `true` even
  when nothing renders (Play throttling), so any "rate" flow needs a guaranteed store-listing fallback;
  ensure each platform shell passes a store URL.

- **"Why is this screen dark/washed out?" — a screen-level theme wrapper is almost never the answer.**
  A Mission Info pass added a private `MissionInfoTheme` (a bare `MaterialTheme` with a copied
  `DarkColorPalette` + a shrunken `Typography`) to hit a dark-only design spec. It bypassed the app's
  theme selector *and* `withBrandOverrides`/dynamic color, and silently re-scaled the type on the
  tablet layout too. Every screen is already wrapped by `MarsRoverPhotosTheme` at the root — if a
  screen genuinely must stay dark, force the *theme* (`MarsRoverPhotosTheme(darkTheme = true)`, see
  **Color** above); otherwise fix the colors you're actually reading.
- **"The white hero text looks awful in light theme" — wrap the dark region, don't repaint its
  contents.** The Mission Info hero faded the photo into `colorScheme.background` (white in light
  theme) with white text over it. Two fixes look reasonable and are both wrong: re-coloring the text
  to `onBackground` (the photo washes out to white and the type follows the page instead of the
  image), and hardcoding a black scrim + `Color.White` text (every child then needs a literal —
  `AppBadge` still draws `onSurfaceVariant`, `activeStatusColor()` still returns the light-theme
  green, and the next widget added there starts the argument again). The answer is the standing
  forced-dark rule applied to a **region** rather than a screen: wrap the photo *and the content laid
  over it* in `MarsRoverPhotosTheme(darkTheme = true)`, then everything inside — scrim, title,
  badges, `activeStatusColor()` — reads `colorScheme` normally and is correct in both app themes,
  with brand overrides and dynamic color intact.

- **"Opening a rover's photos freezes, then the app dies" — the lazy-grid cache window, not the
  shared elements.** Profiles point at `SharedTransitionScopeImpl` bookkeeping, but that is only
  expensive because hundreds of cells are composed with four on screen. The default grid prefetcher
  in Compose 1.13 (the cache window) keeps composed every line from the window's start to the first
  visible one. When the sol feed prepends a page, the grid holds its place, the first visible index
  jumps ~100 while the window start stays, every prepended cell composes and reads its item, and
  Paging prepends again until OutOfMemoryError. `App()` sets
  `ComposeFoundationFlags.isPreferDefaultCacheWindowOverPrefetchStrategyLazyGrid = false`, and
  `isPreferDefaultCacheWindowOverPrefetchStrategyLazyList` with it so lists and grids behave alike,
  to use the classic prefetcher. The flags are temporary upstream (`TODO: b/536884365`); when a
  Compose bump removes them, re-test opening Curiosity's feed before reaching for another workaround.

- **"The blurred area flickers while I drag, and stops at a certain point" — a `Modifier.blur`
  inside a layer whose scale changes every frame.** On the Dig deck the card under the top one grew
  from 94% to 100% with the drag, and its blurred backdrop shimmered on iOS until the drag reached
  the threshold, where the scale stopped changing. A blur is rendered again for each size it is
  drawn at, and each result differs a little. Translation and rotation of the top card do not show
  it. Keep the size of a blurred layer fixed during a gesture and show depth another way: the card
  under the top one fades in instead (`screens/dig/DigScreen.kt`). It is not recomposition — the
  scale was already read in the draw phase.

- **"In landscape the photo is a thin strip" — a `weight(1f)` content area between fixed chrome.**
  The top bar, the caption and the button row keep their heights, so in an 860×400dp window the
  Dig photo was left 66dp. The width class does not see this; read the **height** class
  (`isHeightAtLeastBreakpoint(HEIGHT_DP_MEDIUM_LOWER_BOUND)`) and move what sits under the content
  beside it, as the Dig deck does.

**Driven progress / pager timers** — notes from four rounds on the What's New story bar
(`screens/whatsnew/WhatsNewStoryScreen.kt`), each symptom looked like a different bug:

- **"Laggy" usually means the animation is read in composition.** Reading `Animatable.value` where the
  segments are *declared* recomposed the whole screen — pager and page content included — every frame,
  plus a relayout per segment from `fillMaxWidth(fraction)`. Passing `() -> Float` and reading it inside
  `Canvas`/`graphicsLayer` drops the frame cost to one repaint of the strip.
- **"Bounces to the end, then back" = two values that disagree for one frame.** With `(index, fraction)`
  as separate state, the index flips on settle while the fraction still holds the previous page's `1f`;
  the reset lands a frame later. One continuous value over all segments (`2.4f` = segment 2, 40% full)
  makes the desync unrepresentable.
- **`settledPage` updates only *after* the slide finishes; `targetPage` at commit.** A per-page timer
  keyed on `settledPage` idles for the whole scroll (reads as a pause between cards). Keyed on
  `targetPage` it starts as the page starts moving. Corollary: run `animateScrollToPage` in
  `rememberCoroutineScope`, not inside the effect keyed on `targetPage` — otherwise the scroll changes
  the key and cancels itself mid-slide.
- **Springs overshoot, and a clamped value renders overshoot as a dead stop.** For "run the rest of this
  segment out" when the user skips ahead, a spring parks at 100% while it settles past 1f. A short tween
  + `AppMotion.Emphasized` gives the decelerating feel without the stall.

---

## Component index

Stable design-system pieces (path = `shared/src/commonMain/kotlin/com/sirelon/marsroverphotos/presentation/`):

| Component | File | Notes |
| --- | --- | --- |
| `AppCard` | `ui/AppCard.kt` | **Elevated** card (2dp), 16dp radius. Optional `onClick` makes it interactive (`onClickLabel` names the click for a screen reader): the card owns the `clickable` + a desktop **hover-lift** (`cardElevationResting`→`cardElevationHover` via `animateDpAsState`) internally — pass `onClick` rather than wrapping the card in your own `clickable`/elevation. Null `onClick` ⇒ non-interactive and honors the caller's `elevation` param (default resting; e.g. a 4dp header card). `AppFactCard` = secondaryContainer fact card. |
| `AppOutlinedCard` | `ui/AppOutlinedCard.kt` | **Non-elevated** grouped card: `surfaceContainerHigh` fill + hairline outline + 16dp radius. Exports `CardShape`. Use for grouped lists/surfaces; not a flag on `AppCard`. |
| `AppRow` / `AppRowDivider` / `AppSection` | `ui/AppRow.kt` | The list-row family. `AppRow` = leading `AppIconBox` + label + optional `sub`, with a trailing region that is either a custom `trailing` slot or — for a link row (non-null `onClick`, no `trailing`) — the app-wide chevron. **Don't hand-build that chevron**; pass `onClick` and let the row draw it. `AppRowDivider` = hairline inset past the icon-box. `AppSection` = optional `label` + an `AppOutlinedCard` of rows, with `header`/`footer` slots (a divider is inserted before `footer`) and an optional `onClick` that makes the whole card tappable (clipped to `CardShape` first, so the ripple follows the corners). Exports `AppRowIndent` for aligning content under a row's label. |
| `AppNoticeCard` | `ui/AppNoticeCard.kt` | Dismissible notice: one `AppRow` (secondaryContainer icon-box) on an `AppSection` card, the whole card tappable via `onClick`, a close action in the trailing slot via `onDismiss`. For a nudge that takes one slot in a list — the release card and the announcement cards on Rovers, the "Remove ads" card on four lists (`RemoveAdsCard`, rules in [MONETIZATION.md](MONETIZATION.md#the-remove-ads-card)). How long a dismissal lasts is the caller's rule. Never modal. |
| `KeepGridAtTop` | `ui/KeepGridAtTop.kt` | Keeps a lazy grid that rests at its top there when a header item (stats, chips, a card) loads late. Pass the presence of each such item. |
| `AppSectionHeader` / `AppSectionLabel` | `ui/AppSectionHeader.kt` | Accent title and all-caps label pair for screen sections, cards, and timeline milestones. |
| `AppIconBox` | `ui/AppIconBox.kt` | Tinted rounded container holding a `MaterialSymbol` (tinted container + icon). General — use anywhere a colored icon tile is needed. `size` / `iconSize` default to the row tile (`iconBox` / `icon`); a screen header passes `iconBoxHero` / `iconDefault` instead of wrapping the box in its own `size` modifier. |
| `AppMetricItem` | `ui/AppMetricItem.kt` | Inline icon + value + label trio in one `Row` (e.g. "🖼 134K photos"). Icon/label = `onSurfaceVariant`, value = `onSurface` (SemiBold `bodyMedium`); inline icon size. Repeats 3× in a rover row's metric strip; general anywhere a compact metric is needed. |
| `AppSolEarthCard` | `ui/AppSolEarthCard.kt` | Paired Sol and nearest-Earth-date cards for date-jump and photo-date contexts. |
| `AppBadge` / `StatusBadge` / `BadgeRow` | `ui/Badges.kt` | `AppBadge` = neutral outlined pill; `StatusBadge(label, color)` = colored dot + label (parameterized); `BadgeRow` = slot row composing them. |
| `SegmentedControl<T>` | `ui/SegmentedControl.kt` | Generic pill selector with an **animated sliding** indicator (measured bounds, ~200ms emphasized tween). Drag to slide through options continuously; tap to jump. Uses `draggable` + `rememberDraggableState` — never cancelled mid-gesture by recomposition. API: `options, selected, onSelect, label`. |
| `AppChip` | `ui/AppChip.kt` | secondaryContainer assist chip. |
| `AppButton` / `AppOutlinedButton` | `ui/AppButton.kt` | Brand buttons. |
| `MaterialSymbolIcon` + `MaterialSymbol` | `ui/MaterialSymbolIcon.kt` | Icon font; add glyphs to the enum. Default size `AppSize.iconDefault` (24dp). |
| `materialSymbolOrDefault()` | `ui/MaterialSymbolIcon.kt` | Resolves a ligature name (`"rocket_launch"`) to a `MaterialSymbol`, falling back to a default. For content that names its own icon — release notes, fetched from Firestore. Never pass a raw name to the font: an unknown ligature renders as literal text. |
| `AppTopBar` | `ui/AppTopBar.kt` | Shared top app bar with optional subtitle, back handling, and custom nav/action slots. |
| `AppEmptyState` | `ui/AppEmptyState.kt` | Shared empty/error state with optional alien mascot and action slot. |
| `AppFloatingActionButton` | `ui/AppFloatingActionButton.kt` | Branded FAB that defaults to the Mars accent (`colorScheme.secondary`). |
| `MarsSnackbar` | `ui/widgets.kt` | Branded snackbar host. |
| `MarsImage` | `ui/MarsImage.kt` | Coil-backed image. `MarsImage.photoContentDescription()` builds its `NetworkImage` `contentDescription` ("Perseverance, Mastcam-Z, sol 1,234") from rover/camera/sol instead of the URL; a decorative/duplicate-label call site passes `null`. `NetworkImage(onLoadState = …)` reports how the load ended as an `ImageLoadState`: `Loaded(width, height)` with an `aspectRatio`, or `Failed` once every URL of the chain has failed — for a caller that sizes itself to the photo or shows its own error state. |
| `PlatformDatePickerDialog` | `ui/PlatformDatePicker.kt` | Compose-only cross-platform date picker dialog with min/max range support. |
| `CenteredColumn` / `CenteredProgress` | `ui/CenteredComponents.kt` | Shared centering primitives for loading and empty states. |
| `AppPhotoTile` | `ui/AppPhotoTile.kt` | The thumbnail tile behind the Popular hero / runner-ups / grid and the Favorites grid: clip, `photoItem` test tag, `NetworkImage` with the `~small` fallback chain, the `photo_<id>` write key + `sharedPhoto` key, and a bottom vignette. Params for `aspectRatio`, `shape`, `scrimStart`/`scrimEnd`, `inset`, and slots `badge` (top-start), `favorite` (top-end) and a `BoxScope` `content` overlay the caller aligns. Add a new photo grid by composing this, not by rebuilding the stack. |
| `AppPhotoFavoriteButton` | `ui/AppPhotoTile.kt` | The one heart for photo tiles: dark scrim disc with a white outline heart; once liked, a filled `colorScheme.error` heart on an `errorContainer` disc. `compact` = the 36dp grid-cell size. Liked is always `error`, never `primary`. |
| `AppRankBadge` | `ui/AppPhotoTile.kt` | "#N" label for a tile's top-start corner: dark scrim pill, or `highlighted` = `primary` pill with a flame (the number-one photo). |
| `AppViewCount` | `ui/AppPhotoTile.kt` | Eye + compact view count (`formatCompact`) for a tile's bottom edge; `pill` toggles the scrim background, `large` is the hero size. |
| `AppPagingEdgeError` | `ui/AppPagingEdgeError.kt` | Wrap-content `errorContainer` pill, "Couldn't load more" + Retry, for the top/bottom edge of a paged grid or pager whose `append`/`prepend` load failed (`pagingItems.retry()`). The caller positions it; a failed `refresh` is an `AppEmptyState` instead. Used by the photo viewer (`ImagesScreen`). |
| `appContentWidth()` | `ui/AppContentWidth.kt` | `@Composable Modifier` that fills the width until the EXPANDED width class, then caps at `AppSize.contentMaxWidth`. Put it on the content container inside a centering parent. Used by About, Rovers, Dig, Version History. |
| `LikeHeartOverlay` / `rememberLikeHeartState()` | `ui/LikeHeart.kt` | The large heart that pops over a photo when the user favorites it; `LikeHeartState.trigger()` fires the haptic and replays the animation. Used by the Photos grid and the viewer. |
| `Rover.painter()` / `Rover.blurb()` | `ui/RoverPainter.kt`, `ui/RoverBlurb.kt` | The bundled artwork and the mission blurb for a rover, both keyed on the rover id. Presentation-only: neither is a field of the domain `Rover`. |
| `excludeFromSystemGestures()` | `ui/SystemGestureExclusion.kt` | `expect` `@Composable Modifier`: keeps Android's swipe-from-the-edge "back" off an element the user drags sideways near the screen edge. It excludes a band the width of the window at the element's vertical middle, 200dp tall at most (the platform's limit); beside a taller element the edge above and below the band still answers to "back". A no-op on iOS and desktop. Used by the top card of the Dig deck. |
| `setStatusBarAppearance(lightIcons)` | `ui/StatusBarAppearance.kt` | `expect` function: status-bar icon colour for a forced-dark fullscreen screen (see **Color** above). Android and iOS; a no-op on desktop. |
| `AdSlot` | `ui/AdSlot.kt` | `expect` banner slot, placed once by the nav shell as `bottomChrome`. Screens never place or pad for it (see **Adaptive layout & navigation**). |
| `MarsNavigationSuite` | `navigation/MarsBottomBar.kt` | Adaptive bottom bar ↔ nav rail (compact ↔ medium/expanded). |
| `AppSpacing` | `theme/AppSpacing.kt` | 8dp-grid **spacing** tokens. |
| `AppSize` | `theme/AppSize.kt` | Component **dimension/radius** tokens (icon/card/hero/content-width, etc.). |
| `AppTypography` | `theme/AppTypography.kt` | Semantic type aliases. |
| `AppMotion` | `theme/AppMotion.kt` | Motion **tokens**: durations (screen slide, shared container, story page/catch-up/enter, deck card swipe, threshold cue), `Emphasized` easing, the `CardSettle` spring, `Photo`/`FavoriteBoundsTransform`. Route all transition timing through here. |
| `sharedPhoto` / `sharedFavorite` / `navFadeEnter` | `ui/SharedPhotoTransition.kt` | `Modifier` extensions for the photo grid/list ↔ viewer shared-element transition (keys, resize mode, bounds, overlay clip). Null-safe (no-op in previews). See **Motion**. |
| `MarsRoverPhotosTheme` + palettes | `theme/Theme.kt` | Color schemes, brand overrides, dynamic color. |
| `activeStatusColor()` | `theme/AppColors.kt` | Theme-aware "active / live / connected" green (`@Composable @ReadOnlyComposable`). Luminance-based: `#5BBF86` dark / `#2E9E63` light. Fills the **no-green-slot** gap (see Insights); use instead of a literal. |

> The row family (`AppRow`, `AppSection`, `AppRowDivider`) composes the general pieces above.
> Feature-specific rows built on it — `WhatsNewRow` / `ReleaseCard`, which take domain types —
> live with their screen (`screens/whatsnew/`), not in `ui/`: `ui/` holds general `App*` primitives.
> Domain→UI mappings for those rows (`materialSymbolOrDefault()`, which resolves the icon name a
> release note carries) stay in `ui/` — see docs/ARCHITECTURE.md › Domain never imports presentation.

**`MaterialSymbol` glyphs (Rovers):** `Collections`, `Schedule`, `Event`, `Search` — entries of the
enum in `ui/MaterialSymbolIcon.kt` (the bundled full variable font renders them).

**`MaterialSymbol` glyph (photo viewer):** `Wallpaper` — the "Set as wallpaper" action in the
viewer top bar, between Save and Share. The ViewModel's `canSetWallpaper` hides it where the platform
has no wallpaper route (desktop).

**`MaterialSymbol` glyphs (Support the developer):** `VolunteerActivism`, `Coffee`, `LunchDining`,
`DinnerDining`, `Celebration`, `Restore`. The Support screen (`screens/support/SupportScreen.kt`) is
built entirely from the row family: `AppSection` + `AppRow` with a price in the `trailing` slot for the
tiers, `AppRow` without `onClick` for the supporter status, `AppOutlinedButton` for Restore. Its
`AppSize` tokens: `iconBoxHero` (56dp screen-header icon tile) and `inlineProgressStroke` (2dp stroke
for an icon-sized `CircularProgressIndicator`).

**Photos bottom sheets (`screens/DateJumpPickerScreen.kt`, `screens/PhotosFiltersScreen.kt`):** action
buttons are `AppButton` / `AppOutlinedButton` at least `AppSize.sheetButtonHeight` (56dp) tall.

**Dig deck (`screens/dig/DigScreen.kt`):** the second tab. An `AppCard` per photo, and the card
takes the shape of its photo: the full deck width and the height the photo needs at that width
(`photoHeight`, fed by `NetworkImage`'s `onLoadState`), centred in the deck, so cards differ in
height. Until the photo has loaded the photo area is 4:3 with a spinner. Only when the deck is
shorter than the photo needs, or the photo is so wide that its area would be lower than
`AppSize.deckPhotoMinSide` (120dp, room for the labels over the photo), is it letterboxed (`ContentScale.Fit`) over a blurred `Crop`
copy of itself (`AppSize.photoBackdropBlur`, read through `placeholderCacheKey`) and a `scrim` wash.
The photo area runs inside `MarsRoverPhotosTheme(darkTheme = true)`. Under it: the mission name in
`onSurface` and one line of "camera · sol · date", laid out so the camera name ellipsizes first and
the sol and date stay whole. Two cards wait under the top one so their photos have loaded by the
time they come up; they are invisible at rest, and the one right under the top card fades in as the
top card is dragged to the threshold. A tap on the top card opens that one photo in the full-screen
viewer (`Images` with a single id): the photo carries `sharedPhoto(id)` and the shared `photo_<id>`
key, like the photo grids, and `DigViewModel.open` saves it to Room first, because the viewer reads
photos from Room.
- **Swipe.** The top card follows a horizontal drag that starts anywhere below the top bar, also
  beside a short card or on a button (one detector on the whole deck area), tilts, and flies off
  past 30% of its width or on a fling. The Keep / Skip buttons and the arrow keys fly it off the same way; the arrow keys
  swipe unless one of the action buttons has the focus. On Android the top card carries
  `excludeFromSystemGestures()`: the outer part of the card lies inside the system's back-gesture
  zone, and without it a swipe that starts there closes the app instead of moving the card. Undo flies the restored card back in from
  the side it left (ignored while a card is still flying off, so a pending swipe cannot land on the
  restored card).
- **Motion.** A card flying off from rest takes `AppMotion.CardSwipeMs` on `Emphasized`; one thrown
  faster than that keeps the speed of the finger, down to `CardSwipeMinMs`. A card released short of
  the threshold returns on the `AppMotion.CardSettle` spring, started at the release velocity.
- **Cues, all driven by one drag-progress lambda read in the draw phase** (1 at the threshold). While
  the drag heads for a side: a "Keep" / "Skip" pill fades in on the card, the matching button grows
  and the other fades (`swipeCue`), and `DigEdgeGlow` washes that edge of the screen. Once a release
  would swipe: a ring on the card (`thresholdRing`, `AppSize.cardStateOutline`, fading over
  `AppMotion.ThresholdCueMs`) and one `HapticFeedbackType.GestureThresholdActivate` tick. Buttons and
  keys decide at once and do not tick. The pill, the ring and the cards under the top one are hidden
  from screen readers.
- **Swipe hint.** Until the first Keep or Skip ever (`AppSettings.digSwiped`), the top card carries
  "Swipe right to keep, left to skip" over the bottom of its photo, and leans to each side by itself
  once per opening of the deck, short of the threshold (`HINT_LEAN`, `AppMotion.SwipeHintMs`). The
  lean moves the same offset as a drag, so every cue above plays with it, and a finger takes the card
  over from where it is. It waits for the photo to load. The line fades as the
  card moves, so it never covers the Keep and Skip labels on a short photo. It is hidden from screen readers.
- **Colour.** Inside the deck the Mars accent (`secondary`) means Keep and nothing else: the Keep
  button, the Keep pill, the Keep ring and the Keep edge wash. Skip is neutral (`outline`, an
  outlined button). The selected tab label in the nav chrome is the same accent, as on every tab.
- **Top bar.** Title "Dig", subtitle "Dig through raw photos. Keep the good ones." The subtitle
  stays on one line at a 360dp width: `AppTopBar` has a fixed height and clips a second line. Once
  the deck has kept a photo, "N kept" with the Keep heart stands at the end of the title line
  (`DigUiState.keptCount`: Keeps since the deck opened, less the undone ones). It is part of the
  title slot, not an action: an action narrows the title area and the subtitle wraps.
- **Actions row:** Undo, Skip, Keep. Skip and Keep sit side by side on the sides their swipes go to.
- **Short window.** When the window height class is compact (below `HEIGHT_DP_MEDIUM_LOWER_BOUND`,
  480dp — a phone in landscape), the deck is laid out side by side: the card on the left, with no
  caption and sized to its photo within the half it has (`photoFit`; at least
  `AppSize.deckHintMinWidth` wide while the swipe hint is up), and the caption of the top
  card with the Undo / Skip / Keep row on the right.
- **A photo that did not load.** The photo area shows `AppEmptyState` with "This photo did not
  load." (the card learns it from `ImageLoadState.Failed`). Such a card cannot be kept: the Keep
  button is disabled, the right arrow does nothing, and a drag to the right shows no Keep cue and
  springs back. Skip works.
- **Screen reader.** After a swipe or Undo an undrawn polite live region says what happened and
  which photo is up: "Kept. Spirit, Dec 10, 2007", "Skipped. …", "Brought back. …". The top card's
  click is labelled "Open full screen" (`AppCard(onClickLabel = …)`).
- **Snackbar.** The "Saved to Favorites" notice is hosted inside the deck, aligned to the bottom of
  the card, so it never covers Skip and Keep.

Glyphs: `Style` (tab icon, a stack of cards), `Swipe` (the swipe hint), `Undo`.
The tab sits behind the Remote Config boolean `dig_enabled` (`FeatureFlag.DIG`, default off; debug
builds pin it on). Remote Config turns it on for app 5.7.0 and newer through the conditions
`Android 5.7.0 and newer` and `iOS 5.7.0 and newer`; 5.6.0 builds keep it off. `NavigationTabsViewModel` turns the flag into the set of hidden tabs, and
`MarsNavigationSuite` drops them from the bar and the rail. Desktop, and so the store-screenshot
renders, uses the default and hides the tab.

**`AppSize` tokens (photo tiles):** `iconMicro` (12dp view-count glyph), `iconSmall` (14dp glyph
beside caption text), `favoriteButton` (44dp) / `favoriteButtonCompact` (36dp) for the tile heart.

**`AppSize` tokens (Rovers):** `roverThumbWidth` (112dp portrait-thumb fixed width),
`roverRowMinWidth` (360dp narrowest rover row; the Missions grid's adaptive column width),
`roverInfoReserve` (40dp title-line trailing reserve clearing the overlaid info button),
`cardElevationResting` (2dp) / `cardElevationHover` (6dp) for the hover-lift, `photoCardHeight`
(200dp full-width photo card with text over it).

**`AppSize` token (cards):** `cardStateOutline` (3dp outline a card draws on itself to show a state,
such as a Dig card past its swipe threshold).

**"Today on Mars" card (`screens/TodayOnMarsCard.kt`):** the first grid item on Rovers, spanning
the full line and hidden while search is open. An `AppCard(onClick)` holding a `photoCardHeight` box:
the freshest active-rover photo (`RoversViewModel.todayOnMars`, picked from the same covers the
rover rows show — no extra request) via `NetworkImage`, a bottom `colorScheme.scrim` gradient, and a
label / rover / "Sol N · date" column plus a chevron. Photo and overlay run inside
`MarsRoverPhotosTheme(darkTheme = true)` (the dark-region rule under **Color**). A tap opens that
rover's feed and logs `rover_selected` with `source = today_on_mars`. Remote Config
`today_on_mars_enabled` (`FeatureFlag.TODAY_ON_MARS`, default on) switches it off.

**Platform services in UI code:** open links with `LocalUriHandler.current`, and read the system theme
with `androidx.compose.foundation.isSystemInDarkTheme()` — both are already multiplatform, so the
design system has no `expect` wrapper for either. `theme/Theme.kt` keeps `expect` only for what has no
common API: dynamic color.

**Number formatting** (`utils/NumberFormat.kt`): `formatThousands` → grouped (`74,525`) for exact
counts; `formatCompact` → abbreviated K/M (`1.5K`, `134K`, `1.2M`) for tight metric strips. Use
`formatCompact` in dense/inline metric contexts (rover `AppMetricItem`s), `formatThousands` where the
full number reads better. Rounding **carries between units** — `999,500` rounds to `1000` thousands
and must print `1.0M`, not `1000K`; the same trap waits at any unit boundary if a branch is added.
The same number can legitimately be formatted differently per layout (compact Mission Info stat card
= `formatCompact`, the expanded table = `formatThousands`) — that's an affordance decision, not drift.

**Adaptive layout:** the width cap comes from the window size class; a card grid's column count
comes from `GridCells.Adaptive` — never a hand-rolled `BoxWithConstraints` threshold or column math.
- **Columns:** `GridCells.Adaptive(minSize = …)` with the narrowest width the card lays out in
  (Rovers: `AppSize.roverRowMinWidth`; Favorites and Popular: their tile sizes). The window class
  cannot set it: it does not see the nav rail, so a 669dp medium window leaves the grid about
  557dp. *Symptom of getting it wrong:* rover rows at medium widths truncate the name to
  "Persev…", wrap the status chip to "Complet/e" and stack "last" one letter per line.
- **Width cap:** `Modifier.appContentWidth()` — `isWidthAtLeastBreakpoint(WIDTH_DP_EXPANDED_LOWER_BOUND)`
  → `widthIn(max = AppSize.contentMaxWidth)`, else `fillMaxWidth()`; the parent centers it. (Cap only in EXPANDED.)
See `RoversScreen.kt` (`RoversContent`) and `AboutScreen.kt` (full-bleed hero + capped content) for
the pattern.

**Rovers chrome (`RoversContent`):** a `Scaffold` + `AppTopBar` with
`TopAppBarDefaults.enterAlwaysScrollBehavior()` (the `FavoriteScreen` pattern) — not a scrolling
header `Column`. The top bar shows the title (`rovers_title`) + a counts subtitle
(`rovers_subtitle_fmt`, computed from the FULL `allRovers` list) and a trailing **search
`IconButton`**. The grid consumes `innerPadding` (`consumeWindowInsets` + top/bottom `calculateXPadding()`),
keeping the width-cap above. **Toggle search:** search is hidden by default; tapping the search action
flips a hoisted `searchActive` flag that swaps the title slot for an inline single-line
`OutlinedTextField` (focused via `FocusRequester` + `LaunchedEffect`) and the action for a **close
`IconButton`** that clears the query and exits. Filtering still lives in the VM (`filteredRovers`).

---

## Rovers list row

The rover list row (`screens/RoversScreen.kt` → `RoverItem`). Anatomy, top→bottom / left→right:

- **Base:** `AppCard` (elevated, large radius). The whole card is clickable via `AppCard(onClick = …)`
  → `onNavigateToPhotos` (the card owns the `clickable` + hover-lift; the row does not wrap it).
- **Thumbnail:** `RoverThumbnail` — full-height portrait box, fixed width `AppSize.roverThumbWidth`,
  `ContentScale.Crop`, clipped to `shapes.large`. The row uses `height(IntrinsicSize.Min)` so the
  thumb fills the text column's height. The static artwork always draws and sizes the box; the
  rover's latest real photo (`RoversViewModel.covers`, from `RoverCoversRepository`) crossfades
  over it with `matchParentSize()`, so a tall photo cannot stretch the card through the intrinsic
  measure. A failed or missing photo leaves the artwork — the card has no error state — and a newer
  photo loads behind the previous one (its painter is the placeholder), never back to the artwork.
  The request has a fixed size, so a card scrolled back into view gets its photo from Coil's memory
  cache in the first frame, with no artwork flash and no second crossfade.
- **Title line:** a `FlowRow` of the coral rover name (`colorScheme.secondary`, `titleLarge`, 1 line +
  ellipsis) followed by an Active/Complete `StatusBadge` — `FlowRow` (not `Row`) so a long name + chip
  wrap gracefully instead of squeezing. The line reserves `AppSize.roverInfoReserve` trailing padding
  so the name/chip never collide with the overlaid info button.
- **Status chip:** `StatusBadge(label, color)`. `rover.isActive` (`Rover.isActive`, case-insensitive on `status`) →
  label "Active" + `activeStatusColor()`; otherwise "Complete" + `onSurfaceVariant` (neutral). Derive
  from `rover.status` (case-insensitive) — never hardcode the label, never a literal green.
- **Blurb:** 2-line `bodyMedium` / `onSurfaceVariant`, ellipsized, from `Rover.blurb()` (presentation
  string resource — see gotcha below).
- **Metric strip:** a top hairline `HorizontalDivider` (`AppSize.hairline` / `colorScheme.outline`)
  then a `FlowRow` of EXACTLY three `AppMetricItem`s — Photos (`totalPhotos` via `formatCompact`),
  Sols (`maxSol` via `formatCompact`), Last date (`maxDate` via `formatDisplayDate`).
- **Info affordance:** an `IconButton` (info glyph) `align(Alignment.TopEnd)` as an overlay in the
  row's `Box` — **outside** the card's `clickable` — so tapping info fires `onMissionInfoClick` and
  does NOT trigger the row tap. (Tap isolation = separate clickable target, not event consumption.)
- **Hover lift:** owned by `AppCard` itself when `onClick` is passed — `MutableInteractionSource` +
  `collectIsHoveredAsState` drive `animateDpAsState` between `AppSize.cardElevationResting` and
  `cardElevationHover`, with desktop hover + all-platform press feedback via `LocalIndication`. The row
  just hands `AppCard` an `onClick`; it keeps no interaction source or elevation of its own.

**Gotchas:**
- `roverInfoReserve` (40dp) is **hand-tuned** to clear the 48dp info `IconButton` overlay — it is not
  derived from the icon-button size. Re-tune if the info button size changes.
- Rover **mission blurbs are presentation-only** string resources, keyed on the rover ids of
  `domain/models/RoverConstants.kt` in `ui/RoverBlurb.kt` (`Rover.blurb()` / `blurbResource()`) — **NOT** domain data. Never add a
  blurb field to the `Rover` model or the data/API layer.
- Rover **search is VM-derived**, not filtered in composition: `RoversViewModel` exposes
  `filteredRovers` as `combine(rovers, searchQuery)`. Screens read the derived `StateFlow`.

### Handoff design-token → app-token mapping

A design handoff bundle arrives from outside the repository. Its `colors_and_type.css` is a mirror of
the app, not the source — it states *"Source of truth: Theme.kt"*. When implementing from the handoff, map design tokens back to app
tokens rather than re-introducing literals:

| Design token (`colors_and_type.css`) | App token |
| --- | --- |
| `--accent` / `--t-accent` `#FC6C4B` (coral) | `colorScheme.secondary` |
| `--t-active` `#5BBF86` dark / `#2E9E63` light | `activeStatusColor()` |
| `--primary` `#385C8A` (steel blue) | `colorScheme.primary` |
| `--space-*` (8dp grid) | `AppSpacing` |
| `--radius-*` | `MaterialTheme.shapes` (small/medium/large) / `AppSize` radii |
| M3 type scale (`--body-medium`, `--title-large`, …) | `MaterialTheme.typography.*` / `AppTypography` |

**A design brief quoting exact px is not a licence to mint tokens.** A spec asking for "20px
gutters, 28px between sections, a 290px hero, a 40px timeline node" reads like four new `AppSize`
entries; it isn't. Round to the scale — `AppSpacing.lg` / `AppSpacing.xl` / the existing 16:9 hero /
`AppSize.iconBox` — and only add a token when nothing fits *and* the value is app-wide (see **Reuse
an existing token before adding one**). A 4dp deviation nobody can see is not worth an entry, and
`missionHeroHeight`-style names are screen names in disguise. Same for type: a brief's "body 15px /
headings 18px" is the M3 scale one step down, not a reason for a screen-local `Typography`.

---

## Mission Info

`screens/RoverMissionInfoScreen.kt` (chrome + layout switch), `MissionInfoSections.kt` (compact /
medium single column), `MissionInfoExpandedLayout.kt` (expanded two-panel). It follows the app theme
like every other screen — light, dark and system all render it; there is **no screen-level theme
wrapper and no screen-level type scale** here.

- **Hero.** `MissionHeroSection` wraps the photo *and* its overlay content in
  `MarsRoverPhotosTheme(darkTheme = true)` — it is a permanently dark region, so nothing inside
  hardcodes a color (see the Insights note). Inside: a 16:9 `RoverImageCard` under one scrim brush
  (`scrim` 52% at the top so the back arrow reads, transparent mid, `background` 97% at the bottom),
  with the title / status pill / location on `onSurface` / `onSurfaceVariant`. `RoverImageCard` takes
  the scrim as an optional parameter (default: fade the bottom into `background`) and is sized by the
  caller's modifier.
- **Timeline is vertical at every width** (`MissionTimeline`, shared by compact and expanded): an
  `AppSize.iconBox` circular node, a 2dp rail stretched between nodes via `height(IntrinsicSize.Min)`
  \+ `weight(1f)`, and label / date / sub-line stacked beside it. A horizontally-scrolling card row clips
  on compact, so the timeline stays vertical; the expanded layout uses this same composable and has
  no timeline of its own.
- **Statistics.** Three equal-height cards (`height(IntrinsicSize.Min)` + `fillMaxHeight`), value on
  one line (`maxLines = 1`, `softWrap = false`, `AppTypography.statValue`). Photos use `formatCompact`
  (`696K`) because the exact count doesn't fit a third of a phone; the expanded `StatsListTable` is a
  full-width table and keeps `formatThousands`.
- **Bottom padding.** The trailing `x3l` is breathing room only — see the no-ad/nav-padding rule
  under **Adaptive layout & navigation**.
