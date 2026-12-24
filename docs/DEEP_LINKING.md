# Deep Linking Support

Every screen a user can be sent to has a link. The same links open the app from a URL, a push
notification, an announcement card or a release note.

## Rule: every new screen gets a link

A new screen ships with a deep link in the same change. The exceptions are screens that cannot
stand alone:

- dialogs that belong to another screen (`PhotosDateJumpPicker`, `PhotosFilters`);
- a single photo. A rover's photos reach the device only through its feed, so a link to one photo
  could open it only if that photo were already cached. Link to the rover or the mission instead.

Adding a link takes three steps, all in shared code:

1. Add a case to `DeepLink`, its destination to `toDestination()` and the screens under it to
   `backStack()` in
   [`DeepLink.kt`](../shared/src/commonMain/kotlin/com/sirelon/marsroverphotos/presentation/navigation/DeepLink.kt).
2. Add its URI to `parseDeepLink` in
   [`DeepLinkParser.kt`](../shared/src/commonMain/kotlin/com/sirelon/marsroverphotos/presentation/navigation/DeepLinkParser.kt),
   with a case in `DeepLinkParserTest`.
3. Add a row to the table below. A new tab also goes into `topLevelDestinations` in `AppNavigator.kt`.

Android and iOS need no change: both hand every `marsrover://` URI to the shared parser.

## Links

| URI | Opens | Back stack from outside |
| --- | --- | --- |
| `marsrover://rover/{roverId}` | that rover's photo feed | Rovers › feed |
| `marsrover://mission/{roverId}` | that rover's mission info | Rovers › mission |
| `marsrover://whatsnew` | the version history | About › versions |
| `marsrover://whatsnew/{version}` | the story for that release, e.g. `4.2.0` | About › versions › story |
| `marsrover://dig` | the Dig tab | tab |
| `marsrover://favorites` | the Favorites tab | tab |
| `marsrover://popular` | the Popular tab | tab |
| `marsrover://about` | the About tab | tab |
| `marsrover://support` | Support the Developer | About › Support |
| `marsrover://ukraine` | the Ukraine screen | Rovers › Ukraine |

A link from outside the app (a URL, a notification tap, the widget) replaces the back stack with the
one in the last column, so Back walks the screens the app itself passes through on the way. **Tab**
is that tab alone, the same as a tab-bar tap. The widget's photo opens as Rovers › photo. The stacks
are `DeepLink.backStack()` in `DeepLink.kt`; `AppNavigator.openFromOutside` applies them.

A link tapped inside the app (an announcement card, a release story) goes through
`AppNavigator.open` instead: a tab replaces the stack, and any other screen opens on top of the
current one, so Back returns to the card or story.

Host names are case-insensitive. A trailing slash, a query and a fragment are ignored
(`marsrover://dig?utm_source=push` works).

The release notes come from Firestore, so a `whatsnew` link works for users who have not updated
yet. A link that names a version without active notes opens the version history instead.

Links skip feature flags. `marsrover://dig` opens Dig while `dig_enabled` is off, and
`marsrover://support` opens Support while `support_tiers_enabled` is off. Whoever sends the link
decides; navigation does not read flags.

### Rover IDs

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
| Pathfinder | 12 |
| Sojourner | 13 |

### HTTPS links

The parser also reads `https://marsroverphotos.app/{kind}/{id}` for any link above
(`https://marsroverphotos.app/rover/5`). Only `/rover/…` reaches the app from outside: Android
declares an intent filter for that path alone, and the iOS shell declares no associated domains.

### Why the parser is hand-written

Navigation 3 1.2 has `UriDeepLinkMatcher` and `BackStackMatcher`, which match URI patterns to nav
keys and can build a back stack under the target. The app does not use them. `parseDeepLink`
returns a `DeepLink`, not a nav key, because `isOpenableLink` and the widget's internal
`DeepLink.Image` use it too. The custom scheme also puts the target in the host, and nothing
confirms that the matcher handles that, a case-insensitive host, and an ignored query or fragment the
way `DeepLinkParserTest` requires. The back stack a matcher would build is a short `when` in
`DeepLink.backStack()`.

## Links in remote content

Firestore content carries links as text. Each build checks the text with `isOpenableLink`: a link
it can parse, or any `https` page, which opens in the browser. Anything else hides its action, so
content written for a newer build never offers a dead tap on an older one.

### Announcement cards

The `announcements` Firestore collection puts dismissible cards on the Rovers list, under the
release card. One document is one card:

| Field | Type | Meaning |
| --- | --- | --- |
| `title` | string | the card's first line; required |
| `body` | string | the second line; optional |
| `icon` | string | a Material Symbols name (`campaign`, `rocket_launch`) from the `MaterialSymbol` enum; any other name shows `campaign` |
| `link` | string | a link from the table above or an `https` URL; required |
| `active` | bool | shows the card; defaults to `false` |
| `activeAndroid` / `activeIos` | bool | per-store override of `active`, the same rule as release notes |

Cards never show on the first launch. Every active card shows, ordered by document id. A tap opens
the link and removes the card for good; the close button removes it for good too
(`AppSettings.doneAnnouncementIds`). To show a card again, publish it under a new document id.

Write the document in the Firebase console (project `mars-rover-photos`) with `active: false`,
check it, then set `active: true`. The app reads the collection once per launch, so a change
reaches users on their next start.

### Release notes

A change in `release-notes` may carry a `link`. Its page in the What's New story then shows an
**Open** button, which closes the story and opens the link. [RELEASE.md](RELEASE.md) § Release notes
covers the rest of the document.

## Platform behavior

- Android — one intent filter in
  [`androidApp/src/main/AndroidManifest.xml`](../androidApp/src/main/AndroidManifest.xml) takes the
  whole `marsrover` scheme, and `MainActivity` passes the URI to the parser. A second filter takes
  `https://marsroverphotos.app/rover/…`.
- iOS — the `marsrover://` scheme is registered in
  [`iosApp/iosApp/Info.plist`](../iosApp/iosApp/Info.plist). `MarsRoverApp.swift` forwards every
  incoming URL to Kotlin, and `Main.ios.kt` dispatches it into the running Compose content.
- Desktop — no protocol handler is registered.
- Web — no deep-link contract; see [`WASM_WEB_SUPPORT.md`](WASM_WEB_SUPPORT.md).

Notification taps carry their link as a `link` value in the message's data payload — see
[`PUSH_NOTIFICATIONS.md`](PUSH_NOTIFICATIONS.md).

`DeepLink.Image` is internal: the home-screen widget passes it as an intent extra after it saves
that photo to Room. It has no URI form.

## Test locally

### Android

```bash
adb shell am start -W -a android.intent.action.VIEW \
  -d "marsrover://mission/5" \
  com.sirelon.marsroverphotos

adb shell am start -W -a android.intent.action.VIEW \
  -d "marsrover://whatsnew/4.2.0" \
  com.sirelon.marsroverphotos
```

### iOS simulator

```bash
xcrun simctl openurl booted "marsrover://dig"
xcrun simctl openurl booted "marsrover://whatsnew"
```
