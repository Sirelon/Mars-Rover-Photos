# Store events and featuring

How the app is promoted inside the stores, apart from the listing itself (screenshots: the
`mars-store-screenshots` skill; App Store header and search banner: the global `store-banners`
skill).

## What each store offers this app

| Tool | Store | Open to this app |
| --- | --- | --- |
| In-App Events | App Store | yes |
| Featuring nominations | App Store | yes |
| Promotional content (events, offers, major updates) | Google Play | no |
| Featuring | Google Play | no |

Google Play gives Promotional content, and the featuring request inside it, only to apps that meet
its [Premium growth tools criteria](https://google.play/business/guides/premium-growth-tools/):
about 1.6M monthly active users or $40,000 of monthly spend. Google
[does not accept self-nominations](https://support.google.com/googleplay/android-developer/answer/9042516)
for featuring.

## In-App Events (App Store)

The global `store-events` skill carries Apple's rules and the whole flow, from copy to App Review.
This section holds what the skill needs to know about this app.

- **App id:** `6781330375`.
- **Moments:** a landing anniversary is the natural event. The landing dates are in
  `RoversRepositoryImpl.kt`.
- **Deep link:** the rover's feed, `marsrover://rover/{id}`; the ids are in
  [DEEP_LINKING.md](DEEP_LINKING.md#rover-ids).
- **Images:** NASA's archive at `images.nasa.gov`, public domain. Search it with
  `https://images-api.nasa.gov/search?q=…&media_type=image`; the original of an item is
  `https://images-assets.nasa.gov/image/<id>/<id>~orig.jpg`, and its size and credit are in the
  JSON that `https://images-api.nasa.gov/metadata/<id>` points to. Prefer a photo the rover took
  over a synthetic render: the listing promises raw images.
- **The moment inside the app:** an announcement card on the Rovers list
  ([DEEP_LINKING.md](DEEP_LINKING.md#announcement-cards)) with the same link, shown for the
  event's dates. A card has no dates of its own, so its `active` flag is switched on at the event
  start and off after the event end.

`Design/store-banners/spirit-landing-2027/` is a complete example: the Spirit landing anniversary,
4–24 January 2027.

## Featuring nominations (App Store)

A nomination tells Apple's editorial team about a coming launch, update or piece of content, so
they can consider it for featuring. Apple promises neither a feature nor a reply. The types are
New Content, App Enhancements and App Launch. The
[form](https://developer.apple.com/help/app-store-connect/manage-featuring-nominations/nominate-your-app-for-featuring)
asks for a name, a type, a detailed description and a date, and can link an In-App Event. Apple
asks for at least 3 weeks of lead time. The API resource is `/v1/nominations`.
