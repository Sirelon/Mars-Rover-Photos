# Photo feed & data sources

Read before touching paging, `NasaApi`, a rover's photo source, the Viking, Phoenix or Pathfinder
catalogue, or photos by Earth date.

## The shared feed

The heart of the app is the shared rover photo feed in `shared/.../data/paging/`: an app-singleton `RoverFeedPager` exposes one cached `PagingData` stream collected by both the list grid and the fullscreen viewer, with a per-rover `FeedMode` seam — sol-keyed (`SolPagingSource`: Curiosity, Perseverance, Ingenuity, InSight, Viking 1, Viking 2, Phoenix, Pathfinder, Sojourner) vs page-keyed with a random anchor (`ImagesSearchPagingSource`: Spirit, Opportunity). The class KDocs there document the non-obvious invariants (continuation pages, anchor resolution, write-through cache merge rules, the offline fallback to cached photos) — read them before touching paging. Data-source constraints: the classic `api.nasa.gov/mars-photos` API is permanently dead; Spirit/Opportunity only exist in the curated images.nasa.gov library (no raw archive API); each rover's source is mapped in the repository/network layer.

Everything in the grid that is not a photo (`GridItem.DateHeader`, `FactItem`, `RemoveAds`) goes in through `insertSeparators` in `PhotosViewModel`, never as an extra lazy-grid item: the screen reads the paging index as the grid index. The one "Remove ads" card follows `RoverFeedPager.noticeAnchorPhotoId`, which the paging sources report from the page the feed opened on, so it lands on the right day even when the anchor sol was empty.

## Mars 2020 raw-image feed (Perseverance, Ingenuity)

Two things about the Mars 2020 raw-image feed (`mars.nasa.gov/rss/api`), which serves both Perseverance and Ingenuity, are worth knowing before you touch `NasaApi`. First, it does not resolve a duplicated query parameter as "last wins" — it discards both and falls back to its own default. `category` and `order` are therefore passed as parameters and must never be reintroduced into the URL literal: a second `category` silently answers an Ingenuity request with Perseverance photos, which then cache under the wrong rover id. Second, the sol filter is `condition_3=<sol>:sol:in`; the `sol=<n>:sol:in` form looks equivalent but is ignored on an empty sol, returning the entire unfiltered feed instead.

## Earth dates are timestamps

Earth dates from the raw feeds are timestamps, not dates. The Curiosity feed (`mars.nasa.gov/api/v1/raw_image_items`) has no `earth_date`: read `date_taken`, never `created_at`, which is when NASA stored the record and can be years after the sol. The Mars 2020 feed reports `date_taken_utc` without a zone suffix. `MarsImage.earthDate` keeps the timestamp so the photo info sheet can show the time; anything that shows only a date goes through `formatDisplayDate`, which takes the date part.

## Ingenuity: the sparse sol feed

Ingenuity is the app's one genuinely sparse sol feed: 14,553 images spread over 162 sols, running from sol 43 — the day it was set down on the surface, its first images long predating its first flight — to sol 1069, with the largest gap running 76 sols. A uniform random anchor lands on an empty sol six times out of seven, and `SolPagingSource` resolves those by probing forward one network request per sol. `PhotosViewModel.randomize()` therefore asks `PhotosRepository.nearestSolWithPhotosAtOrAfter` for a photo-bearing sol first, which the feed's undocumented `gte` range operator answers in a single request. That lookup is Ingenuity-only and falls back to the plain scan on any failure; `SolPagingSource` itself is deliberately untouched by it.

## Dig deck: random photos outside the feed

The Dig deck draws random photos from every mission through `PhotosRepository.randomPhotos`, outside the paged feed: one random sol of full frames for Perseverance, Curiosity and InSight, one random page of Ingenuity's archive (its sols are too sparse to hit), random catalogue frames for the missions with a bundled catalogue, and one random images.nasa.gov page for Spirit and Opportunity. The sol filter matters for Perseverance: the Mars 2020 feed answers a deep `page` with the full-frame filter in about 15 seconds, and a sol-filtered request in well under one (measured 2026-11-28). `DigViewModel` picks the mission, never the same one twice in a row, and drops photos already in Favorites.

## Viking catalogue

The two Viking landers are the exception to "the source is an API": their 1976-1982 archive is a static PDS file tree with nothing to query, so the app ships the index. `scripts/generate-viking-catalog.mjs` turns the PDS `index.tab` volumes into the two `composeResources/files/viking*_catalog.txt` resources — verifying every derived image URL against the live archive before it writes — and `data/viking/VikingCatalog` parses them behind `PhotosRepository`. Because the catalogue carries a real sol per photo, Viking reuses the sol feed unchanged. The generator also drops what is not worth looking at: frames narrower than 100px (`MIN_BROWSABLE_WIDTH`) and a short list of blank diagnostics (`NON_PHOTOGRAPHIC_NOTES`). The Viking cameras were facsimile scanners that built an image one 512-pixel column at a time while turning, so width is purely how far the camera swept, and the sub-100px band is entirely optical-depth readings and calibration rather than photographs. That is why the seeded `totalPhotos` (1333 / 1581) is far smaller than the archive (3542 / 3043). Regenerate with the script; never hand-edit the resources.

## Phoenix catalogue

The Phoenix lander (2008) follows the Viking pattern: `scripts/generate-phoenix-catalog.mjs` builds `composeResources/files/phoenix_catalog.txt` from the PDS index volumes of the Surface Stereo Imager and the Robotic Arm Camera, verifies every derived browse URL against the live archive, and `data/phoenix/PhoenixCatalog` serves it behind `PhotosRepository`. The archive holds 32,115 frames from those two cameras and the catalogue keeps 1,924. Most of the rest are not pictures: the stereo imager's windowed frames are sun-tracking and wind-sock crops, its 4x1-summed and 4x4-decimated frames are sky studies, and the solar-filter, flat-field and reference-pixel products are calibration. Browse JPEGs under 12 KB (8 KB for the arm camera's half-height frames) are blank, so the listing's file size drops them. Phoenix also photographed each scene through several filters and both stereo eyes within a minute or two; the generator keeps the largest JPEG of each such run, so the feed shows each view once instead of four to fifteen times. The optical-microscope volume is left out. The archive server answers bursts of parallel requests with HTTP 500, so the generator fetches four listings at a time and retries.

## The archive host's certificate

`planetarydata.jpl.nasa.gov` serves the Viking and Phoenix photos. Its certificate is issued under the root "Sectigo Public Server Authentication Root R46", which Android 13 and older do not ship. `androidApp/src/main/res/xml/network_security_config.xml` therefore adds that root (`androidApp/src/main/res/raw/sectigo_root_r46.pem`) to the system ones. Without it every photo from the host fails with `SSLHandshakeException` on those versions, while other missions load. When a NASA host stops loading on old Android only, check its chain first: `openssl s_client -connect <host>:443 -showcerts`.

## Pathfinder and Sojourner catalogues

Mars Pathfinder (1997) landed once and appears as two missions: the lander (id 12) and the Sojourner rover (id 13). Both follow the Viking pattern. `scripts/generate-pathfinder-catalogs.mjs` builds `composeResources/files/pathfinder_catalog.txt` and `sojourner_catalog.txt` from the PDS indexes on `pds.nasa.gov`, verifies every derived browse URL against the live archive, and `data/pathfinder/PathfinderCatalog` serves both behind `PhotosRepository`.

- **Lander:** 1,220 of 16,661 frames. The rest are the sun, stars, moons, calibration targets, magnets and wind socks, small photometry crops, frames with lost packets, frames that hold only sky, and repeats. The Imager for Mars Pathfinder shot each view through up to twelve filters and both eyes and filmed the rover from a fixed pointing; the generator keeps the largest GIF of each such view.
- **Sojourner:** 513 of 627 exposures. It drops the 8-pixel strips from laser hazard detection, frames that lost more than a tenth of their pixels, and 24 frames that show only dark shadow. The rear camera has a raw and a color file for each exposure; the catalogue uses the color one, and the raw one for the four exposures without it.
- **Sol 1 is the landing day.** The archive has no sol 0, so `RoverMissionData.getLandingSol` is 1 for both missions and `getMinSol` is 1 for the lander. It is 2 for Sojourner, whose four sol 1 frames arrived half empty or blank.
- **The images are GIFs**, at most 256 pixels wide for the lander. The `.jpg` beside each is a 50-pixel thumbnail. Every decoder the app uses reads them; a save to the iOS Photos library must name the file `.gif`, which `imageFileExtension` decides from the bytes.
- **The mission cards show the bundled artwork.** `latestPhoto` answers null for both: their last frames are a loose cable and a blur.

## Photos by Earth date

`DayOnMarsRepository` answers "what did every mission photograph on this Earth date (UTC)". It is the data foundation for "A day on Mars" (SIR-208), a collage of one date's photos; no screen uses it yet. `missionsOn(date)` returns one `MissionDay` per mission that was on the surface that date, in display order. Each one answers `Found` (a sample of up to 100 full frames, the date's total, and the sols they belong to), `None`, `NotDated` or `Failed`. A failing mission does not hide the others. `dateRange()` gives the first landing date to today, for a date picker. The repository caches answers per date for the process; it skips dates with a failure, and dates in the last 30 days while an active rover covers them.

Every mission is asked through `PhotosRepository.photosTakenOn`, by the shot date and never through a sol estimate. A UTC date overlaps one or two sols, and `RoverDateUtil.solFromDate` is often one or two sols off for the landers, so a window around the estimate misses real photos. Both raw feeds filter by shot time server-side with a range in their from/to condition slots: `condition_2=<date>:date_taken:gte` and `condition_3=<next date>:date_taken:lt`, compared in UTC. The Curiosity/InSight feed answers with `total`, the Mars 2020 feed (Perseverance, Ingenuity) with `total_results` (its `total_images` is the whole feed). One request returns at most 100 full frames, so a busy date is a sample plus its total. The bundled catalogues (Viking, Phoenix, Pathfinder, Sojourner) answer from the date on each row. Spirit and Opportunity cannot answer: images.nasa.gov dates them by press release, not by shot.

## Loading the grid's photos

The network client runs `MAX_REQUESTS_PER_HOST` requests per host at a time and queues the rest, so every request nobody needs delays a photo on screen. Raising the cap is not the way out: planetarydata.jpl.nasa.gov answers a bigger burst with 429s. Two parts keep the queue short:

- `PhotoPrefetcher` downloads the 10 grid items ahead in the scroll direction into the disk cache. It asks for each photo once while the photo stays near the viewport, cancels it when it leaves, and runs two at a time, so the other slots stay free for photos on screen. It must request the exact URL the grid cell requests (`thumbnailUrlAt` in `PhotosScreen.kt`), or the download is wasted.
- The image loader in `App.kt` uses Coil's `DeDupeConcurrentRequestStrategy`: when a cell asks for a photo that is already downloading, it waits for that download.

## Photos that do not load

`shared/src/commonMain/kotlin/com/sirelon/marsroverphotos/presentation/ui/PhotoLoadReporter.kt` listens to the image loader and sends `photo_load_failed` when a photo on screen fails with its last URL. Parameters: `rover_id`, `host`, `error_type` (`tls`, `dns`, `timeout`, `connection`, `http_<code>`, `other`), `reason`, `photos_failed`, `photos_loaded`. It goes out at the first and at the fifth failed photo per mission, host and error type in one app run, so a dead host costs two events, `photos_loaded` counts downloads only, not cached photos, and 0 on the second one means the whole mission is blank.

Three things are not failures and send nothing: a request cancelled by scrolling, a NASA Image Library size variant that is missing while the chain has more to try, and a device with no connection. A new place that shows a mission photo passes `roverId` to `NetworkImage`, or marks its own request with `missionPhoto`; otherwise its failures stay invisible. The Android widget loads its picture in the background with its own image loader and is not covered.
