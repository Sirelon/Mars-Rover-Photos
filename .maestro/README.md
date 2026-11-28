# Maestro: driving the app on a device

[Maestro](https://maestro.dev) drives the installed app on an emulator, a simulator or a phone. Use
it for what the desktop app cannot show: Android-only or iOS-only code, ads, a flow across launches.
Shared UI is faster to check on the desktop app ([docs/DESKTOP_HOT_RELOAD.md](../docs/DESKTOP_HOT_RELOAD.md)).

Store listing screenshots come from the `mars-store-screenshots` skill, which renders the app
headless with no device. The capture flow in this folder takes raw frames from a device; see
[Device capture flow](#device-capture-flow).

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

## Device capture flow

`store-screenshots.yaml` drives the app through 7 screens and takes one frame of each;
`capture.sh` runs it in the light and the dark theme. Ads are suppressed. The flow does not clear
app data and does not favorite anything: it shows the favorites already on the device.

**The flow stops at its first step.** It asserts the text `Mars Rovers`, and the title of that
screen is `Missions`. Correct that assertion, then check each later selector on a simulator, before
you rely on a run.

### Prerequisites

- Maestro installed: `curl -Ls "https://get.maestro.mobile.dev" | bash`
- A device or simulator **booted**, with the app **installed** and **online** (photos load over the
  network).
  - Android: `./gradlew :androidApp:installDebug`
  - iOS: build and run the `iosApp` scheme once onto a booted simulator.
- At least one photo **favorited by hand**, so the Favorites frame is not empty.

### Run

```bash
./.maestro/capture.sh android   # connected Android device/emulator
./.maestro/capture.sh ios       # booted iPhone simulator
./.maestro/capture.sh ipad      # booted iPad simulator (landscape) → screenshots/ipad/
```

The wrapper pins the target device, runs the flow twice (light + dark), and restores the device
theme afterwards. To target a specific device:

```bash
ANDROID_SERIAL=<serial> ./.maestro/capture.sh android
IOS_TARGET=<sim-udid>   ./.maestro/capture.sh ios
```

Output lands in `.maestro/screenshots/<platform>/` as `NN-<screen>-light.png` / `-dark.png`
(14 frames per platform, gitignored). Android and iOS sets stay in separate folders.

Single pass:

```bash
maestro --device <id> test -e THEME=light -e PLATFORM=android .maestro/store-screenshots.yaml
```

`THEME` and `PLATFORM` come from the command line only. An in-file `env:` default wins over `-e`,
so with one in the YAML both passes write the same file names.

`ipad` captures in landscape. The simulator saves the native portrait framebuffer (2064×2752) **plus
an EXIF Orientation tag**, which makes Finder, Preview and the App Store render frames sideways. The
wrapper fixes this with Pillow: it rotates 90° CW and **strips all metadata**, producing true upright
landscape images (2752×2064) that every viewer agrees on. (Needs `python3 -m pip install pillow`;
without it, it falls back to `sips` and warns that the orientation tag, and the sideways look, will
remain.) Boot the iPad simulator first and install the same build
(`xcrun simctl install <udid> <iosApp.app>`).

### How ads are hidden

The flow launches with `arguments: { hideAds: true }`. The app reads this at launch and sets
`BuildInfo.hideAds`, which the single `AdSlot` in `AppNavigation` honors, so no banner appears in
any frame. The flag is `false` in normal use.

Maestro forwards the argument in a different form on each platform, and each shell accepts that
form:

- Android: a **string** intent extra, so `MainActivity` also reads `getStringExtra("hideAds")`.
- iOS: a **bare** argv token, not `-hideAds YES`, so `MarsRoverApp` searches
  `ProcessInfo.processInfo.arguments` as well as `UserDefaults`.

A clean Android frame does not prove the flag works: a fresh launch has no consent on record and
shows no ads either way. Check on iOS, where test ads render.

### Troubleshooting

- **A wait times out** (slow network): raise the `timeout` values in `store-screenshots.yaml`.
- **`Curiosity` not found**: the rover list label changed. Update the `tapOn: "Curiosity"` step.
- **Favorites step times out**: the device has no favorites. Favorite at least one photo first.
- **Ran on the wrong device**: the wrapper pins `--device`; for a direct `maestro` run, always pass
  `--device <id>`.
