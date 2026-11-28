# Maestro: driving the app on a device

[Maestro](https://maestro.dev) drives the installed app on an emulator, a simulator or a phone. Use
it for what the desktop app cannot show: Android-only or iOS-only code, ads, a flow across launches.
Shared UI is faster to check on the desktop app ([docs/DESKTOP_HOT_RELOAD.md](../docs/DESKTOP_HOT_RELOAD.md)).

Store listing screenshots come from the `mars-store-screenshots` skill, which renders the app
headless with no device. This folder holds no flow files: a run is written inline for the task.

## Device rules

- **Use an emulator or a simulator.** Ask the owner before each run on his physical phone: it holds
  favorites he picked by hand.
- **Launch without `clearState`.** It wipes the favorites and settings on the device. Navigate back
  to the Missions tab instead; ask the owner before any run that resets app data or reinstalls.
- **Pin the target** with `maestro --device <id>`. With several devices connected, Maestro picks
  one by itself.

## Driving the app by hand (Maestro MCP)

Call `inspect_screen` before every interaction and copy selectors from the hierarchy, never from a
screenshot.

- **Icons are text.** `MaterialSymbolIcon` renders a Material Symbols ligature, so an icon shows up
  as a text node named after the glyph (`info`, `favorite`, `tune`, `arrow_back`). Several can share
  one name: add `index:` or anchor against a unique label beside it. An icon button's
  `contentDescription` does not surface.
- **`text:` is a full-string regex**, case-insensitive. A partial string does not match; end it with
  `.*` when the on-device text carries a trailing space or a changing tail.
- **Test tags are resource ids** on Android (`testTagsAsResourceId`, set at the Compose root in
  `MainActivity`): `roverCard`, `todayOnMarsCard`, `photoGrid`, `photoCard`, `photoItem` work as
  `id:`. Everything else is addressed by text.
- **Bottom tabs** match by label: `Missions`, `Dig`, `Favorites`, `Popular`, `About`.
- **Use system back** (`pressKey: Back`) to leave a screen or dismiss a sheet.
- **Stay inside the app's subtree.** System accessibility strings come in the device language, and
  OEM overlays (Samsung's Edge-panel handle on the right edge) can intercept a tap near the edge.
- **Prefer `scroll` over `swipe`** for scanning content: it stops at the end of the list.

## Hiding ads

Launch with `arguments: { hideAds: true }` to run without ads and without the consent prompts. The
app reads the argument at launch and sets `BuildInfo.hideAds`, which the single `AdSlot` in
`AppNavigation` honors. The flag is `false` in normal use.

Maestro forwards the argument in a different form on each platform, and each shell accepts that
form:

- Android: a **string** intent extra, so `MainActivity` also reads `getStringExtra("hideAds")`.
- iOS: a **bare** argv token, not `-hideAds YES`, so `MarsRoverApp` searches
  `ProcessInfo.processInfo.arguments` as well as `UserDefaults`.

A clean Android frame does not prove the flag works: a fresh launch has no consent on record and
shows no ads either way. Check on iOS, where test ads render.
