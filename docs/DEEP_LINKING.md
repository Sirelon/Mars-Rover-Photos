# Deep Linking Support

Mars Rover Photos opens two things from a link: a rover's photo feed and the release notes.

## Supported public links

### Custom scheme: `marsrover://`

Open a rover:

```text
marsrover://rover/{roverId}
```

Open the release notes:

```text
marsrover://whatsnew
marsrover://whatsnew/{version}
```

Examples:

- `marsrover://rover/5` — open Curiosity photos
- `marsrover://rover/3` — open Perseverance photos
- `marsrover://whatsnew` — open the full version history
- `marsrover://whatsnew/4.2.0` — open the story view for 4.2.0. The notes come from Firestore, so
  the installed version does not matter. When no active notes exist for that version, the story
  shows a spinner and then closes, which leaves the user on the screen under it

### HTTPS app links

Android declares HTTPS intent filters for:

```text
https://marsroverphotos.app/rover/{roverId}
```

The iOS shared parser also understands `marsroverphotos.app` URLs, but the checked-in iOS shell does
not yet declare associated domains, so universal links are not currently wired on iOS.

## Rover IDs

| Rover | ID |
| --- | --- |
| Perseverance | 3 |
| InSight | 4 |
| Curiosity | 5 |
| Opportunity | 6 |
| Spirit | 7 |
| Viking 1 | 8 |
| Viking 2 | 9 |
| Ingenuity | 10 |
| Phoenix | 11 |

Individual photos are not addressable by link: a rover's photos only reach the device through its
feed, so a link to one photo could open it only if that photo happened to be cached. Link to the
mission instead.

## Platform behavior

- Android — custom scheme and HTTPS intent filters are declared in [`androidApp/src/main/AndroidManifest.xml`](../androidApp/src/main/AndroidManifest.xml).
- iOS — custom scheme `marsrover://` is registered in [`iosApp/iosApp/Info.plist`](../iosApp/iosApp/Info.plist), and `MarsRoverApp.swift` forwards incoming URLs to Kotlin.
- Desktop — no checked-in protocol-handler registration yet.
- Web — no published deep-link contract yet; see [`WASM_WEB_SUPPORT.md`](WASM_WEB_SUPPORT.md).

## Test locally

### Android

```bash
adb shell am start -W -a android.intent.action.VIEW \
  -d "marsrover://rover/5" \
  com.sirelon.marsroverphotos

adb shell am start -W -a android.intent.action.VIEW \
  -d "marsrover://whatsnew/4.2.0" \
  com.sirelon.marsroverphotos
```

### iOS simulator

```bash
xcrun simctl openurl booted "marsrover://rover/5"
xcrun simctl openurl booted "marsrover://whatsnew"
```

## Implementation notes

- The shared deep-link model lives in [`shared/src/commonMain/kotlin/com/sirelon/marsroverphotos/presentation/navigation/DeepLink.kt`](../shared/src/commonMain/kotlin/com/sirelon/marsroverphotos/presentation/navigation/DeepLink.kt).
- All URI parsing goes through `parseDeepLink` in [`shared/src/commonMain/kotlin/com/sirelon/marsroverphotos/presentation/navigation/DeepLinkParser.kt`](../shared/src/commonMain/kotlin/com/sirelon/marsroverphotos/presentation/navigation/DeepLinkParser.kt), shared by Android intents, the iOS `onOpenURL` bridge and notification taps. A new link form is added there once.
- iOS dispatch into the running Compose content lives in [`shared/src/iosMain/kotlin/Main.ios.kt`](../shared/src/iosMain/kotlin/Main.ios.kt).
- Notification taps carry their target as a `link` value in the message's data payload — see [`docs/PUSH_NOTIFICATIONS.md`](PUSH_NOTIFICATIONS.md).
- `DeepLink.Image` is internal: the home-screen widget passes it as an intent extra after it saves that photo to Room. It has no URI form.
