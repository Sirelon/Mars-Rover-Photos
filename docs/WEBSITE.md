# Website

https://sirelon.github.io/Mars-Rover-Photos/ is GitHub Pages serving the root of `master` (a
Jekyll build with the `_config.yml` theme; HTML without front matter is copied as is). Two pages:

| URL | File | What it shows |
|---|---|---|
| `/` | `index.html` | The app page: store links (the visitor's platform's store first), store screenshots, the Play listing text, the newest release's notes, earlier releases |
| `/privacy/` | `privacy/index.html` | The privacy policy for the apps and this website |

Both files are **generated**. Edit the sources and run the generator:

```bash
node scripts/build-site.mjs           # writes index.html and privacy/index.html
node scripts/build-site.mjs --check   # writes nothing; exits 1 if either page is out of date
```

A push to `master` publishes them within a minute or two. CI runs `--check` (job *Website* in
`.github/workflows/ci.yml`), so a change to any source below fails CI until the pages are rebuilt.

## Setup not finished

Tracked in Linear [SIR-224](https://linear.app/sirelon/issue/SIR-224). Remove each item once it is
done, and this section with the last one.

1. The site sources are in [pull request #260](https://github.com/Sirelon/Mars-Rover-Photos/pull/260),
   not yet on `master`, so the live site is still the old privacy-only page.
2. The stores still list the root URL as the privacy policy URL. Once the pull request is merged, the
   owner changes it to `/privacy/` in all three stores (§ Privacy policy URL).
3. `ga4MeasurementId` in `_website/site.json` is empty, so the pages carry no analytics. The owner
   creates the Web data stream and sets the id (§ Analytics).
4. The GA4 BigQuery link does not export the web stream yet, so `app-health` reports
   "Website: no data". Optional.

## Sources

| Source | Feeds |
|---|---|
| `_website/layout.html` | The frame of both pages: head, header, footer |
| `_website/landing.html` | The app page body |
| `_website/privacy.html` | The privacy policy text |
| `_website/site.css` | Styles, inlined into both pages |
| `_website/analytics.html`, `_website/consent.html` | The GA4 tag and the consent banner, included only when `ga4MeasurementId` is set |
| `_website/site.json` | Site URL, GA4 Measurement ID, store links, screenshot folder, how many earlier releases to list. Each store's logo is an SVG path in `storeIcons` in `scripts/build-site.mjs`, so a new store needs one there |
| `scripts/release-notes.json` | "What's new": the first entry in full, the next `earlierReleases` collapsed |
| `fastlane/listing/android/en-US/` | App name (the part of `title.txt` before the colon), tagline (`short_description.txt`), "About the app" (`full_description.txt`) |
| `store/assets/play-store/phone/*.jpg` | Screenshots, in file order; alt text from the slot's caption (`store/tools/scenes.json` → `store/copy/copy.json`) |
| `assets/icon.png` | Header icon, favicon, social preview image (256 px copy of the iOS 1024 px app icon) |

`_website/` starts with an underscore, so Jekyll does not publish it. The page shows the newest
entry in `scripts/release-notes.json` whatever its `active` flags say, so from the moment a release
commit is pushed, the site names that version even while a store still has it in review.

The store-release skill rebuilds the site in its release commit. The release-notes skill rebuilds it
whenever it changes `scripts/release-notes.json`. A new listing text or new screenshots need
`node scripts/build-site.mjs` in the same commit; CI catches a forgotten one.

## Privacy policy URL

The policy lives at `https://sirelon.github.io/Mars-Rover-Photos/privacy/`. The root URL is the app
page, which links to the policy from its header and footer. The stores must point at `/privacy/`:

- Google Play Console → the app → Policy and programs → App content → Privacy policy.
- App Store Connect → the app → App Information → Privacy Policy URL.
- Samsung Seller Portal → the app's listing → the Privacy Policy URL field.

When the policy text changes, edit `_website/privacy.html`, keep
[iosApp/APP_STORE_PRIVACY_CHECKLIST.md](../iosApp/APP_STORE_PRIVACY_CHECKLIST.md) true, and rebuild.

## Analytics

Google Analytics 4, in the app's Firebase GA4 property, through a **Web data stream** (Firebase
console → Project settings → Integrations → Google Analytics, or GA4 Admin → Data streams → Add
stream → Web, URL `sirelon.github.io`). Its Measurement ID (`G-…`) goes in
`_website/site.json` → `ga4MeasurementId`. Empty means the pages carry no tag and no banner.

- **Consent Mode v2.** `ad_storage`, `ad_user_data` and `ad_personalization` are denied
  everywhere: the site shows no ads. `analytics_storage` is denied by default in the EEA, the UK
  and Switzerland and granted elsewhere. The banner shows on the first visit; Allow or Decline is
  stored in `localStorage` as `mrp-consent` and overrides the default. "Cookie settings" in the
  footer reopens it. While denied, GA4 receives cookieless pings only.
- **Events.** GA4's automatic `page_view` (and enhanced measurement, if on for the stream), plus
  `store_click` with `store` (`google_play`, `app_store`, `galaxy_store`) and `placement` (`hero`
  at the top, `bottom` under the release notes) when a visitor follows a store link.
- **Play installs.** The Google Play link carries `referrer=utm_source=website&utm_medium=landing`,
  so installs from the site show as source `website` in Play Console and in the app's
  `first_open` acquisition data.
- **App metrics stay clean.** The web stream's rows have `platform = 'WEB'`. The `app-health`
  skill leaves them out of every app metric and reports them in its own `website` query, which
  sees data only if the GA4 BigQuery link exports the web stream (GA4 Admin → BigQuery links →
  Data streams and events).

The privacy policy's "This Website" section describes this setup. Change it with the setup.
