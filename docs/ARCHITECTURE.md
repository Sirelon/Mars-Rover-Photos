# Architecture — Mars Rover Photos

Companion to **[DESIGN_SYSTEM.md](DESIGN_SYSTEM.md)**: that doc governs how the UI *looks*, this one
governs where code *lives* and which layer is allowed to know about which. Read both before adding a
screen. Every rule below was verified against the codebase when it was written — they describe the
conventions this project already follows, not aspirations.

---

## Layer map

All shared code lives in `shared/src/commonMain/kotlin/com/sirelon/marsroverphotos/`:

| Package | Holds | May depend on |
|---|---|---|
| `domain/` | models, repository *interfaces*, `AppSettings` | nothing in this app — pure Kotlin + kotlinx |
| `data/` | network, database, paging, repository implementations | `domain` |
| `presentation/` | `screens/`, `viewmodels/`, `ui/` (the design system), `navigation/`, `theme/`, `review/` (the store-review prompt policy) | `domain` |
| `platform/` | platform services and adapters: `Tracker`, `AppReview`, `AppUpdate`, `BuildInfo`, `PushNotifications`, storage, networking | — |
| `utils/` | pure helpers: date and number formatting, NASA image URL variants, logging | — |
| `di/` | Koin modules — the only place that wires the layers together | everything |

Imports point **inward**: `presentation` → `domain`, never the reverse.

---

## Rules (prescriptive — follow these)

### Domain never imports presentation
- `domain/` has **zero** `presentation` imports. Keep it that way: no `MaterialSymbol`, no `Color`, no
  `dp`, no Compose-facing type in a domain model.
- When a domain value needs a UI representation, map it **in the UI layer** next to the component
  that renders it. `Release.Change.icon` is a plain Material Symbols name (`"rocket_launch"`);
  `materialSymbolOrDefault()` in `presentation/ui/MaterialSymbolIcon.kt` turns it into a
  `MaterialSymbol`. The identifier is domain data, the Compose type is not.
- The check: *would `domain/` still compile if `presentation/` were deleted?* If not, something is in
  the wrong layer. Wanting to import a UI type into a domain class means you're solving it at the
  wrong altitude — add a domain enum and map it in the UI.

### Every screen that shows data has a ViewModel
- Register it in `di/ViewModelModule.kt` with `viewModelOf(::X)`; retrieve it with `koinViewModel()`.
- "The data is static right now" is **not** a reason to skip it. `WhatsNewViewModel` was written
  against a hardcoded release list and later moved to `ReleaseNotesRepository` (Firestore) without any
  screen being rewritten — the whole point of the indirection.
- Injecting a **platform service** directly into a composable is fine and established — `Tracker` in
  `AppNavigation.kt`, `PushNotifications` in `App.kt`. Injecting a **domain service so the composable
  can decide what to show** is not: that decision is the ViewModel's job.

### ViewModel state is observable — always
- Expose `StateFlow` for state, `Flow` for paging streams. **Never a plain `val`.** A `val` on a
  ViewModel is a constant with extra steps: the UI can't observe it, and the day the source becomes
  async the ViewModel's public API has to be rewritten. Every ViewModel follows this today.
- One screen's state → one `data class XUiState` exposed as `StateFlow<XUiState>` and collected with
  `collectAsStateWithLifecycle()`. See `PhotosUiState`, `WhatsNewUiState`.
- Genuinely independent streams may stay separate flows when they change independently —
  `FavoriteImagesViewModel` keeps `sortOrder`, `roverFilter`, and the paging flow apart on purpose.
- One-shot things (navigation, snackbars, scroll-to-top) are **events, not state**: use a `Channel` or
  `SharedFlow` — `ImageViewModel.uiEvent`, `PhotosViewModel.scrollToTopEvents`. Putting them in
  `UiState` makes them replay on every recomposition and on process restore.
- Mutate with `_state.update { it.copy(...) }`, expose with `.asStateFlow()`.

### Every screen has a deep link
- A new screen ships with a `marsrover://` link in the same change, so a push, an announcement card
  or a release note can send users to it. Dialogs of another screen, single photos and the admin
  tool are the only exceptions.
- The steps, the link table and the exceptions' reasons are in
  [DEEP_LINKING.md](DEEP_LINKING.md) § Rule: every new screen gets a link.

### Navigation routes; it does not decide
- `navigation/AppNavigation.kt` and the entry builders in `di/NavigationModule.kt` move between
  destinations. They must not read settings or repositories to decide **whether** to navigate.
- The condition belongs in a ViewModel and is read back as state. Reference implementation:
  `WhatsNewViewModel` decides which release card the Rovers list shows (`WhatsNewUiState.card` — a
  newer `active` release than the installed build, or the notes for a build the user just updated
  to, neither acknowledged yet, never on the first launch) and `RoversScreen` only renders it and
  reports taps back. The screen neither knows nor decides where the data comes from.
- The same split covers prompts that are not screens. `AppNavigation` reports that the fullscreen
  viewer closed; `presentation/review/ReviewPrompter` decides whether that is the moment to ask for
  a store review (a favorite, save or share in that visit, third launch or later, cooldowns) and
  asks. Nav observes transitions — like the `screen_view` observer — and owns no policy.
- Corollary: business state that outlives a screen ("the user has seen version N") is written by the
  ViewModel through `AppSettings` — not by a `LaunchedEffect` in the navigation composable. Logic
  parked in nav is untestable and duplicates a responsibility that already has an owner.

### A dialog takes its inputs from its key and returns a result
- Each back-stack entry has its own `ViewModelStore`, keyed by the entry's contentKey
  (`rememberAppNavEntryDecorators` in `navigation/AppNavEntryDecorators.kt`). A dialog does not
  reach into the ViewModel of the screen under it.
- What only that screen knows travels in the dialog's nav key: `PhotosDateJumpPicker.from` is the
  feed's top-visible sol or page, `PhotosFilters.cameras` its camera filter. What the dialog can
  load itself comes from its own ViewModel (`DateJumpPickerViewModel`, `PhotosFiltersViewModel`).
- The choice goes back through Navigation 3's `ResultEventBus`:
  `LocalResultEventBus.current.sendResult(key, result)` in the dialog, `ResultEffect` under the same
  key in the screen, which hands it to its ViewModel. The result types and their keys are in
  `navigation/PhotosPickerResults.kt`. Each key names the rover, so a result reaches the feed it was
  picked for.

### Repositories cache; ViewModels don't count on being alone
- Content the app shows but does not compute — rovers, popular photos, educational facts, release
  notes — lives in Firestore and is reached through a `domain/repositories` interface with a
  `data/repositories` implementation, bound as a Koin `single`. There is no bundled copy: the app needs
  the network regardless, and Firestore's own local cache covers repeat launches.
- **The exception is a dataset that cannot change.** The Viking, Pathfinder, Sojourner and Phoenix
  catalogues (`viking*_catalog.txt`, `pathfinder_catalog.txt`, `sojourner_catalog.txt` and
  `phoenix_catalog.txt` in `composeResources/files/`) are bundled, because the archives they index
  belong to missions that ended in 1982, 1997 and 2008 and have no upstream that could revise them.
  Firestore buys mutability, and there is nothing here to mutate. Reach for this only when the data is genuinely frozen *and* generated by a committed,
  self-verifying script — otherwise the rule above applies.
- **Cache in the repository, not the ViewModel.** Nav3 gives every back-stack entry its own
  `ViewModelStore`, so one screen's ViewModel is constructed once per entry that asks for it —
  `WhatsNewViewModel` exists up to three times over (Rovers list, story pager, version list).
  `ReleaseNotesRepositoryImpl` holds the fetched list behind a `Mutex` so that costs one query, not
  one per instance. Anything a ViewModel fetches in `init` needs the same treatment.
- A fetch that fails returns empty rather than throwing, and the screen renders `CenteredProgress` /
  `AppEmptyState` off `isLoading`. Remote content that has not arrived is a normal state, not an error.

### Type names must stand alone
- A top-level name that only makes sense once you know its package is too generic. `Change`, `Item`,
  `Entry`, `State`, `Data` standing alone are red flags.
- **Nest** it when it has no meaning without its parent (`Release.Change`); **prefix** it
  (`ReleaseChange`) when it's referenced widely enough that nesting reads noisy.
- Design-system components use the `App*` convention instead — see DESIGN_SYSTEM.md.

### Behaviour is common; platform code only adapts
- A fix or rule that should hold on every platform goes in `commonMain`, even when the data that
  found it came from one platform. Android and iOS run different engines under the same library
  (OkHttp vs Darwin under Ktor), so the same server or the same load hits both.
- A platform source set holds only what common code cannot express: an engine setting, an OS API,
  a platform SDK. When the fix is an engine setting, set it in **every** `actual` — the
  `createHttpClientEngine()` actuals all apply `MAX_REQUESTS_PER_HOST`.
- Every `HttpClient` comes from `createAppHttpClient()` (`data/network/AppHttpClient.kt`), which adds
  the 429/5xx retry on top of the platform engine.

---

## Self-check before review

- [ ] `domain/` gained no `presentation` imports; UI mapping lives in the UI layer
- [ ] new screen has a ViewModel registered in `ViewModelModule.kt`
- [ ] new screen has a deep link: `DeepLink`, `parseDeepLink`, a parser test, a row in DEEP_LINKING.md
- [ ] VM state is `StateFlow`/`Flow`; one-shot signals are `Channel`/`SharedFlow`
- [ ] no business condition in `AppNavigation.kt` or a nav entry builder
- [ ] no new top-level type with a name that needs its package to disambiguate it
- [ ] checked `presentation/ui/` for an existing component before writing a new one — DESIGN_SYSTEM.md
- [ ] remote content is cached in the repository, not per-ViewModel; loading and empty states exist
- [ ] no hardcoded theme colors, no raw `.dp` — DESIGN_SYSTEM.md
- [ ] a change in `androidMain` / `iosMain` / `desktopMain` is something common code cannot express,
      and an engine setting added to one `actual` is in all of them
- [ ] every new `HttpClient` is built with `createAppHttpClient()`
