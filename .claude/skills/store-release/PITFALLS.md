# Release pitfalls

Confirmed failure causes and store facts for the `store-release` skill ([SKILL.md](SKILL.md)).
Step numbers refer to that file.

## This repo

- **`assembleSharedReleaseXCFramework` fails on `:shared:linkReleaseFrameworkIosArm64` when the
  Kotlin/Native linker runs out of heap.** Gradle surfaces it as a bare "Compilation finished with
  errors"; the real diagnostic is further up the log:

  ```
  e: Compilation failed: Java heap space
  e: java.lang.OutOfMemoryError: Java heap space
  ```

  `:shared:linkReleaseFrameworkIosArm64` and `:shared:linkReleaseFrameworkIosSimulatorArm64` run
  concurrently, and each Kotlin/Native link is memory-hungry. The knob is `kotlin.native.jvmArgs` in
  `gradle.properties` — the linker runs in **its own process**, so neither `org.gradle.jvmargs` nor
  the `kotlin.daemon.jvm.options` nested inside it reaches it. Raising the daemon heap alone
  reproduces the same OOM. Current setting:

  ```properties
  kotlin.native.jvmArgs=-Xmx20G
  ```

  Confirmed 2026-08-31 under Kotlin 2.4.20-Beta1: 4G OOMs, 6G on the daemon (wrong knob) OOMs, 8G on
  `kotlin.native.jvmArgs` links in ~6m. Confirmed 2026-11-12 under Kotlin 2.4.21 with Compose
  Multiplatform 1.13.0-beta02: 12G OOMs in `DevirtualizationAnalysis`, 16G links in ~5m30s.
  Confirmed 2026-11-22 after the GitLive Firebase 3.0.0-beta1 bump: 16G OOMs on
  `linkReleaseFrameworkIosSimulatorArm64`, 20G links in ~5m50s. Two concurrent 20G links do not
  fit in the build Mac's 32 GB, so when a link OOMs, prebuild with
  `./gradlew :shared:assembleSharedReleaseXCFramework --max-workers=1` before `ios beta`; the
  Xcode phase then finds it up to date. The
  need grows with the Kotlin and Compose versions, so expect to raise it again. Run `./gradlew --stop` after editing, or the old daemon keeps
  the previous value. Re-running unchanged sometimes passes, because the sibling link has already
  finished and freed memory — treat that as luck, not a fix. **Never read this as broken code**, and
  always pull the `e:` lines out of the full log rather than reading `tail`.
- **`ios beta` fails at "Resolve Package Graph" after a GitLive Firebase bump.** The error reads
  `'dev_gitlive_firebase_app_<ver>' depends on 'firebase-ios-sdk' X..<Y and root depends on
  'firebase-ios-sdk' A..<B`. The regenerated linkage packages under
  `iosApp/KotlinMultiplatformLinkedPackage/subpackages/` carry GitLive's own `firebase-ios-sdk`
  minimum, but the app's root requirement in `iosApp/iosApp.xcodeproj/project.pbxproj`
  (`XCRemoteSwiftPackageReference` for `firebase-ios-sdk`, `minimumVersion`) does not move with
  it. Dependabot bumps `gitliveFirebase` in `libs.versions.toml` and never touches that pin.
  Fix: set the root `minimumVersion` to the version the subpackage `Package.swift` asks for, then
  `xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -resolvePackageDependencies` to
  update `Package.resolved`. Confirmed 2026-11-22: GitLive 3.0.0-beta1 needs 13.1.1; the root pin
  was 12.13.0.
- iOS release builds link optimized Kotlin: the framework resolves through the per-configuration
  `KMP_XCFRAMEWORK_DIR` build setting, so Release uses `XCFrameworks/release` and Debug uses
  `XCFrameworks/debug`, and the "Build KMP Framework" phase assembles whichever matches
  `$CONFIGURATION`. Xcode resolves the framework while *planning* the build, before script phases run,
  so the first build in a configuration whose XCFramework directory doesn't exist yet fails archiving
  with "no XCFramework found at ... XCFrameworks/release/shared.xcframework" — **this is not only a
  fresh-worktree problem.** Confirmed 2026-08-20: this repo's long-lived main worktree hit it too,
  because that day's commit (`b09615d7`) had just moved `project.pbxproj` to per-configuration
  resolution, and `XCFrameworks/release/` had simply never been assembled before (only `debug/` had,
  from ordinary iOS dev builds). Same fix either way — one manual
  `./gradlew :shared:assembleSharedReleaseXCFramework` before the first build in that configuration —
  after that Xcode keeps it current. See `iosApp/README.md`.
- Screenshots are a separate job: the `mars-store-screenshots` skill renders, captions and uploads
  them. This flow never uploads images.
- Listing text (store titles, descriptions, iOS subtitle and keywords) lives in `fastlane/listing/`,
  is committed, and ships with every release through steps 4 and 5. To change the listing, edit
  those files; the next release publishes them.
- The version lives only in `buildSrc/src/main/kotlin/AppVersion.kt`; Android and Desktop read it
  directly, iOS is synced into `project.pbxproj`.

## Apple

- `Info.plist` declares `ITSAppUsesNonExemptEncryption = false`, so App Store Connect no longer asks
  the export-compliance question per build. That declaration covers an app whose only cryptography is
  HTTPS through the OS stack — revisit it if the app ever ships crypto of its own.
- **The App Store product page "What's New" and "Promotional Text" are a separate command from
  TestFlight.** Step 5 runs three lanes in order: `ios beta` uploads the binary, `ios release_notes`
  pushes metadata only (no binary, no submission), and `ios submit` attaches the TestFlight build
  and submits it for review. `ios release` uploads a second binary with `skip_metadata: true`; the
  flow does not use it.
- **Confirmed 2026-08-20, first real run:** the App Store Connect version draft for the new
  version already existed and already matched (`'5.1.0' is the latest version on App Store
  Connect`) right after `ios beta` alone — `ios release` uploading a binary first is **not** a
  prerequisite. Apple appears to keep the next version's
  draft open on its own once the previous one shipped; nothing here creates it.
- **`run_precheck_before_submit: false` is required on `ios release_notes` and `ios submit`.**
  Without it, deliver's default precheck step fails with "Precheck cannot check In-app purchases
  with the App Store Connect API Key (yet)" — a known limitation of API-key auth, and it fires even
  when `submit_for_review` is false.
- **Pass every field as an explicit per-locale hash, not `metadata_path`.** A `metadata_path`
  mirrors the *entire* local folder onto the live listing, and a field whose file isn't staged
  locally is not guaranteed to survive that sync untouched — the same "incomplete staging tree
  overwrites the live listing" risk already guarded against on the Play side below. Explicit hashes
  touch only the six fields this flow has content for: What's New, Promotional Text, name,
  subtitle, keywords and description. The committed listing text therefore lives in
  `fastlane/listing/`, not the `fastlane/metadata/` folder that deliver and supply load by
  default.
- **Name and subtitle live on App Info, not on the version.** App Info is editable only while a
  version draft exists, which is always the case at this point in the flow. If `release_notes` ever
  fails with "could not find an editable 'App Info'", no draft is open.
- External TestFlight testers need Beta App Review; internal testers don't.
- The app serves AdMob and asks for tracking (`NSUserTrackingUsageDescription`, `SKAdNetworkItems`,
  `PrivacyInfo.xcprivacy`), so App Privacy answers must track the SDKs, and the SKAdNetwork list
  needs periodic re-syncing from Google. Nothing enforces either;
  [`iosApp/APP_STORE_PRIVACY_CHECKLIST.md`](../../../iosApp/APP_STORE_PRIVACY_CHECKLIST.md) lists
  the answers and the review notes that must match the code.

## Google Play

- An unsigned AAB is the likeliest failure; `ensure_signing` catches it — see step 1.
- `fastlane android release` (promote to production) passes the current `version_code` from
  `AppVersion.kt`. Without one, supply refuses as soon as the internal track holds more than one
  release. If you ever promote something *other* than the current version, pass the code explicitly
  rather than editing the lane.
- Notes set on internal **do** carry to production: promotion copies the whole release object,
  `release_notes` included. No need to re-upload the text when promoting.
- The Data safety form and ads declaration must match what the app does (ads + Firebase). Play blocks
  releases on a stale form and nothing here checks it.
- Play enforces a target API level for updates each August. `targetSdk` is 36, comfortably ahead —
  re-check before a late-summer release.

## Localization

When the app gains a second language, three things in the release flow change: the single `en-US` folder becomes one
per Play *listing* locale, iOS needs `localized_build_info` in the Fastfile (pilot's plain
`changelog` is one language only), and the two stores use different codes for the same language
(`pl-PL` vs `pl`, `ru-RU` vs `ru`) over different supported sets. Never assume the in-app language
list equals either store's listing locales — each store only has the listings someone configured.
