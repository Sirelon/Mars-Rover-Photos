---
name: app-health
description: Report how the app is doing from Firebase data (GA4, Crashlytics, Performance via BigQuery) — users, retention, activation funnel, how people use the app (screens, rovers, new features such as Dig), crashes, performance — compared with the previous period and the last stored report, plus insights and actions. Use when the user asks "how is the app going", for an app health / analytics / metrics report, or what changed since the last check.
---

# App health report

Each run stores a **snapshot** (raw numbers, JSON) and a **report** (readable Markdown). The next
run reads the newest older ones, so every report states the change since the last look.

The store is `~/.claude/projects/-Users-sirelon-Projects-MarsRoverPhotos/app-health/`, called
`<store>` below. It sits outside the repository because the repository is public and these are the
app's user and revenue numbers; one fixed path also gives every worktree the same baseline. Keep
both files out of git.

- `<store>/snapshots/<end-date>.json` — written by `collect.py`
- `<store>/reports/<end-date>.md` — written by you

## 1. Collect

```
python3 .claude/skills/app-health/collect.py            # last 28 days ending at the newest export day
python3 .claude/skills/app-health/collect.py --days 7   # weekly view
```

It prints the snapshot path. Each snapshot holds two equal windows: `cur` and `prev` (the window
just before). `bq` auth errors → ask the user to run `! gcloud auth login`. Done when the
snapshot file exists.

## 2. Gather the baseline and extra sources

- **Last run**: the newest snapshot and report in `<store>` older than this one. None →
  this is the first report; say so.
- **Releases**: `git tag --sort=-creatordate --format='%(refname:short) %(creatordate:short)' | head`
  — a release inside a window explains many shifts.
- **iOS crashes**: `crashes_ios` / `crash_issues_ios` appear in the snapshot once the iOS
  Crashlytics BigQuery export has data. Missing → report "iOS crashes: not exported".
- **Revenue**: RevenueCat MCP `get-chart-data`, project `projf1deab13`, chart `revenue`,
  currency USD, `aggregate: ["total"]`, once per window (`start_date`/`end_date` from the
  snapshot), plus `segment: product_id` and `segment: store` for `cur`. Write the totals into
  the snapshot as `data.revenuecat` = `{currency, cur: {revenue, transactions, by_product,
  by_store}, prev: {revenue, transactions}}`. RevenueCat unauthenticated → run its
  `authenticate` tool and hand the user the URL.

## 3. Write the report

Write `<store>/reports/<end-date>.md` with these sections, in order:

1. **Verdict** — one line: growing / flat / declining, and the single biggest reason.
2. **Scorecard** — table with columns Metric · Now · Prev window · Δ · Last report. Rows:
   active users, new users, avg DAU, DAU/MAU, sessions per user, engagement min per user,
   D1 and week-1 retention, revenue and transactions, activation (new users who reached `PhotoSeen`), uninstalls ÷ new
   users, Android crashed installs, app-start p50 per platform. Split Android / iOS where they
   differ. Derive avg DAU from `daily`, rates from their parts.
3. **Funnel** — first_open → rover_selected → photo_seen → fullscreen → fav/save/share, % of step 1.
4. **Product usage** — how people use the app, `cur` vs `prev`:
   - *Screens* (`screens`): users per screen as % of active users, top to bottom. Name a screen
     that gained or lost reach, and a screen that appears for the first time.
   - *Rovers* (`rovers`): table Rover · feed users · photos seen · fav/save/share · engagement
     min, sorted by photos seen, with each rover's share of all photos seen. `none` is photos
     seen outside a rover feed (Popular, Favorites, Dig): report it as its own row.
   - *Actions by screen* (`actions`): where favorites, saves, shares and zooms happen.
   - *Newest feature*: the feature of the latest release (from its release notes or the tag's
     diff). For Dig (`dig_users`, `dig_eligible`): drop testers and robots first (see Gotchas),
     then adoption = Dig users ÷ users on 5.7.0+, swipes per Dig user, keep share
     (keeps ÷ swipes), users back on 2+ days. State how many rows you dropped and why. When a
     later release adds a feature, add its event to `collect.py` the way Dig is done.
5. **Reliability** — crash issues (new in `cur`, gone since `prev`), feed_error / feed_loaded,
   photos that did not load (`photo_failures`: name every mission with `blank_users` > 0, with its
   host, error type and OS versions),
   ad fill per user from `ads` (filled ÷ requested, never_filled users, impressions), network
   hosts with failed share > 5 %. Event-based failure rates mislead: the banner refreshes every
   ~60 s and logs each failure, so name the device when `top_user_failed` is most of
   `failed_events`.
6. **Audience** — version adoption of the latest release, top countries, acquisition sources.
7. **Insights** — 3–6 findings, at least one about product usage. Each one: the observation with its numbers → the likely cause
   (marked _hypothesis_ when unverified) → a concrete action.
8. **Watch list** — items to re-check next run, each with the number to beat.
9. **Since last report** — every Watch list item from the previous report: resolved, worse, or
   unchanged, with numbers.

Insight quality bar: a finding names a number and a delta; a cause traces to a release, a
country, a version, or an event; an action names a file, a store setting, or an experiment.
Anomalies (a country or source that jumps from ~0, a metric that moves > 50 %) get a drill-down
`bq` query before you explain them.

## 4. Deliver

Reply with the verdict, the top 3 insights, and the report path, within 8 lines. For a visual view, offer an
Artifact page built from the snapshot.

## Gotchas

- Always pass `bq --project_id=mars-rover-photos`; the gcloud default project is another one.
- The user base is ~100–300 MAU: treat percentages as directional and show raw counts beside them.
- Named Compose `screen_view` is reliable only from 5.1.0; funnels use version-stable events.
- Seven event names are PascalCase and frozen: `PhotoSeen`, `Scale`, `SavePhoto`, `SharePhoto`,
  `FavoritePhoto`, `UnFavoritePhoto` and the click `UkraineBanner_Root`. Every app version sends them under these
  names, and the funnels here read `PhotoSeen` and `SavePhoto`. Query them as they are; new events
  use snake_case (`platform/FirebaseTracker.kt`).
- Performance network hosts are aggregated (`host/**`), so per-endpoint breakdowns are impossible.
- From the release after 5.3.0, Android sends the custom trace `slow_http_call` (SIR-167) for every
  call of 5 s or more. Attributes: `host`, `outcome`. Metrics in ms: `total_ms`, `dns_ms`,
  `connect_ms` (includes `tls_ms`), `tls_ms`, `server_wait_ms`; 0 means the phase did not run
  (pooled connection). The trace's own duration is ~0; read `total_ms`
  (`platform/SlowCallListener.kt`).
- `images-assets.nasa.gov` failures are mostly by design: NASA serves no `~large` for about half
  of Spirit/Opportunity items and answers 403, so the viewer's `~large → ~medium → ~orig` chain
  (`utils/NasaImageUrl.kt`) logs misses before it loads. A 2026-11-06 probe of 60 items: grid
  chain 8 % misses, viewer chain 44 %, every item loadable. Flag the host only when its failed
  share rises well above ~40 %, or when `feed_error` / blank-tile reports point at it.
- `photo_load_failed` is sent at the first and the fifth failed photo per mission, host and error
  type in one app run, so count users, never events. One user with `many_users` = 0 is a single
  broken file. `blank_users` on one OS version or one host is an outage: `tls` on old Android only
  means a missing root certificate (docs/PHOTO_FEED.md). A device with no connection sends nothing.
  Empty `photo_failures` proves nothing until users run a build that has the event.
- Crashlytics installs and GA4 users are different ids; crash-free rate is an approximation.
- `app_remove` / `app_clear_data` exist on Android only.
- Revenue truth is RevenueCat. In GA4, `support_purchase` is the purchase *attempt* funnel
  (`result` = success / cancelled / failed, sent from the Support screen); `support_transaction`
  is one event per completed store transaction (any path, incl. App Store promoted purchases).
  Drop `test_store=true` rows. Builds before `support_transaction` shipped missed purchases.
- Google Play pre-launch-report devices and test devices inflate new users from one country with
  near-zero retention; check that before calling it growth.
- The same crawlers produce Crashlytics crashes. They open every manifest activity with an empty
  intent, so library activities crash: Glance `ActionTrampolineActivity` /
  `InvisibleActionTrampolineActivity`, Billing `ProxyBillingActivity`, Play `HsdpShimActivity`.
  Before filing a crash, list every event from its `installation_uuid`. Signs of a crawler: an
  `X86_64` device, an OS version the model never shipped with, several library-activity crashes
  within a minute. SIR-221 was one.
- Crash data for reports comes from the BigQuery export. To close, mute or annotate an issue,
  call the Crashlytics REST API with the gcloud account. The Firebase MCP's account gets a 403
  on it.
  ```bash
  curl -X PATCH -H "Authorization: Bearer $(gcloud auth print-access-token)" \
    -H "x-goog-user-project: mars-rover-photos" -H "Content-Type: application/json" \
    "https://firebasecrashlytics.googleapis.com/v1alpha/projects/mars-rover-photos/apps/1:947086751944:android:c96a933297fcdc16/issues/<ISSUE_ID>?updateMask=state" \
    -d '{"state":"CLOSED"}'
  ```
  A note is a `POST` of `{"body":"…"}` to `…/issues/<ISSUE_ID>/notes`.
- Performance tables expire after 60 days, so `--days` above 30 loses `prev` perf data.
- `app_start_*` leaves out `radio_type = 'ETHERNET'`. On iOS those rows are wired lab devices
  around Cupertino (Sunnyvale, Los Altos, San Jose in GA4 `first_open`). They install the app,
  sometimes a years-old version, and launch it once, and every such start takes 2.7–7.4 s. Nov 2026:
  9 of 79 iOS starts, which lifted the iOS p90 from 1.5 s to 4.7 s (SIR-222).
- An app start is slower on the first launch after install. Match `_app_start` to GA4
  `first_open` by timestamp (±2 s) to split the two. iOS without lab devices, 2026-11-06 →
  12-03: 63 repeat launches, p50 309 ms, p90 1.2 s; 8 first launches, p50 0.9 s, max 7.1 s.
  Firebase iOS SDK already drops prewarmed starts (`ActivePrewarm`, `FPRAppActivityTracker.m`),
  so prewarming does not explain a slow iOS start.
- Feature usage counts are small enough that testers and robots swamp them. Before reporting a
  feature, read the `dig_users` rows: the owner's devices use the app daily and may run a debug
  build (debug builds show Dig regardless of the flag; a 5.5.0 / 5.6.0 row with swipes is one);
  Play pre-launch robots show up on release day with no country, often several of one model
  (`IN2025` on 5.7.0) and a handful of swipes each. App Review can open a feature on iOS days
  after submission. Drop those and say how many you dropped.
- Dig is shown by the Remote Config flag `dig_enabled` (`domain/featureflags/FeatureFlag.kt`),
  true for app 5.7.0 and newer. Its swipe event is `dig_swipe` with `action` = keep / skip / undo
  and `rover_id`; a keep also sends `FavoritePhoto` with `screen = dig`. The Keep and Skip buttons
  send it too, so "never swiped" means the user pressed neither.
- `dig_hint_shown` fires once per deck when the swipe hint is on screen, only for people who have
  never kept or skipped. Whether the hint works: of `dig_users` rows with `hints` > 0, the share
  with `swipes` > 0. Compare it with the share of Dig users who swiped on 5.7.0, which has no hint.
- `rovers` credits events to the rover of the session's latest `screen_view`, so a few events
  that land just after a screen change go to the previous screen's rover. Read shares, not exact
  counts. Rover ids: `domain/models/RoverConstants.kt`; the name map lives in `collect.py`.
- One device can own most of a window's engagement minutes: an iPhone in Ukraine on 5.3.0 logged
  ~4,080 min in 4 days of Nov 2026 (the app left open), which shows up as iOS engagement ×12 and as
  Opportunity's `engagement_min` in `rovers`. When engagement for a platform or rover jumps, list
  the top users by `engagement_time_msec` and leave the outlier out.
