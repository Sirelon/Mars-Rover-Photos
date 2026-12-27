# Push Notifications

Mars Rover Photos sends occasional broadcast notifications — a new release worth reading about, or
a nudge that fresh photos have landed. Low volume, nothing time-critical.

## How it works

Firebase Cloud Messaging, Firebase project `mars-rover-photos`. Every message goes to the single
topic **`mars-updates`**. There is no device-token registry, no backend and no Cloud Function: the
app subscribes to the topic on opt-in, and messages are composed in the Firebase console or posted
straight to the FCM API.

Android and iOS only. Desktop binds `NoOpPushNotifications`, so nothing on that target reaches Cloud
Messaging — which matters because the GitLive messaging JVM implementation throws. The standalone
web shell is not wired to `:shared` yet.

## Payload contract

A message carries a `notification` block, which the OS renders, plus one data entry:

| Key | Value |
| --- | --- |
| `link` | a deep-link URI the app opens when the notification is tapped |

Any link in [DEEP_LINKING.md](DEEP_LINKING.md) § Links works, and taps route through the same path
as any other deep link. A release push usually sends `marsrover://whatsnew/{version}`. A link that
names a version without active notes opens the version list instead of the story, so send a release
push after the release is active (see [RELEASE.md](RELEASE.md) § Release notes).

## Opt-in

There is no permission prompt at launch. The OS prompt appears only when the user turns on the
**Mars Updates** switch in About → Updates, which is also where it gets turned back off.

Android 13+ requires `POST_NOTIFICATIONS`; iOS requires `UNUserNotificationCenter` authorization.
Once the prompt has been used, the OS will not show it again — the About row then reads "Blocked"
and opens system settings instead of offering a switch.

A push that arrives while the app is in the foreground is deliberately not displayed, on either
platform.

## One-time setup

Both steps are required before **any** iOS notification is delivered:

1. **APNs Auth Key** — upload the `.p8` in Firebase Console → Project Settings → Cloud Messaging.
2. **Push Notifications capability** — enable it for the app identifier in the Apple Developer
   portal so the `aps-environment` entitlement signs.

`iosApp.entitlements` sets `aps-environment` to `production`, but under automatic signing the
provisioning profile wins: a Debug build against a development profile ships a binary signed with
`development`, and only a distribution profile yields `production`. So the file's value is what
archives use, not what every build uses — verify with
`codesign -d --entitlements :- <path>/iosApp.app | plutil -extract aps-environment raw -o - -`
rather than reading the file.

Either way the send side needs no change: a token-based `.p8` key authenticates against both APNs
environments, and the Firebase SDK reports which one the device registered with.

Android needs no equivalent step; `androidApp/google-services.json` is committed.

**Play Console → Data safety** must declare *Device or other IDs* — the FCM registration token
counts. Re-check the App Store privacy answers at the same time.

## Sending

### Release push

A release in `scripts/release-notes.json` may carry a `push` map, published with the notes:

```json
"push": {
  "title": "Dig is here",
  "body": "Swipe through random raw Mars photos and keep the best ones.",
  "link": "marsrover://whatsnew/5.7.0?utm_source=push"
}
```

`scripts/activate-live-releases.mjs` sends it to `mars-updates` in the first run between 17:00 and
22:00 Kyiv time (`PUSH_WINDOW` in the script; 10:00–15:00 in New York) where the release's `active`
flag is on, which means Play production and the App Store both serve the version. It then stamps
`pushSentAt` on the Firestore document, and a release with that stamp is never pushed again. The
flags do not wait for the window: What's New turns on in the first run after the store goes live.
The workflow runs every three hours, plus every 30 minutes around the window, because GitHub delays
and drops scheduled runs. If no run lands in the window, the push waits for the next day's. A failed
send fails the run and is retried by the next one inside the window. `--dry-run` prints the pushes
it would send, or that a push is waiting.

The check is `active` plus no `pushSentAt`, so a `push` added to a release that is already live goes
out at the next run inside the window. Link to `whatsnew/{version}`: the notes come from Firestore, so the link opens
on builds that do not have the new feature yet.

### Firebase console

Messaging → new campaign → compose title and body → **Target: Topic** `mars-updates` → under
*Additional options → Custom data*, add key `link` with one of the URIs above.

### FCM HTTP v1

```bash
curl -X POST \
  "https://fcm.googleapis.com/v1/projects/mars-rover-photos/messages:send" \
  -H "Authorization: Bearer $(gcloud auth print-access-token)" \
  -H "Content-Type: application/json" \
  -d '{
    "message": {
      "topic": "mars-updates",
      "notification": {
        "title": "Version 4.2.0 is here",
        "body": "New mission timeline and faster photo loading."
      },
      "data": {
        "link": "marsrover://whatsnew/4.2.0"
      }
    }
  }'
```

`gcloud` must be authenticated against a principal with the *Firebase Cloud Messaging API Admin*
role on the project.

## Testing

Android works on an emulator with Play Services. **iOS remote push cannot be tested on the
simulator** — it never registers with APNs, so a real device is required.

**Background the app before sending.** A push that arrives while the app is frontmost is suppressed
by design, so a foreground test looks exactly like a delivery failure and proves nothing. On a
connected device, foregrounding another app is enough:

```bash
xcrun devicectl device process launch --device <udid> com.apple.Preferences
```

Two more measurements that look like failures but aren't: FCM returns `200` with a message ID even
when the topic has no subscribers, and Apple's Push Notifications console only counts pushes that
reached APNs — so both read as "fine" / "zero" when a subscription was never established. Check its
**Delivery Log** tab, and set the date range to include today.

Before the first send on a new device, confirm the token round-trip. Debug builds log
`FCM registration token: …` on subscribe (`AndroidPushNotifications` / `IosPushNotifications`); on
Android, `adb logcat -s AndroidPushNotifications`. If it logs `No FCM registration token yet`, the
device has no APNs/registration token and nothing will be delivered. Without that check, a failed
delivery is indistinguishable between a missing APNs key, a missing entitlement, and a token that
never reached FCM.

Note the GitLive wrapper discards the result of `subscribeToTopic`, so a failed subscription is not
observable in-app. `App.kt` re-subscribes on every launch, which is what makes an attempt made
offline eventually stick.

## Troubleshooting

| Symptom | Cause |
| --- | --- |
| Android delivers, iOS never does | No APNs Auth Key uploaded, or the Push Notifications capability isn't enabled. Sends still report success — FCM accepts the message and drops it at the APNs boundary. |
| Notification shows as a white square | `ic_notification.xml` must be an alpha-only silhouette. Android renders only the alpha channel, so any filled background becomes a solid block. |
| Nothing arrives after a reinstall | Topic subscription is bound to the FCM registration token, which a reinstall replaces. The app re-subscribes on launch whenever the setting is on. |
| Notification lands in a generic channel | The channel named by `default_notification_channel_id` doesn't exist yet. `AndroidPushNotifications` creates it on opt-in; FCM never creates it. |
| Nothing appears while the app is open | Intended — foreground messages are suppressed on both platforms. |
