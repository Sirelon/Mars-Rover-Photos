import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    // JVM toolchain for all JVM targets
    jvmToolchain(17)

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    // Android target — namespace/compileSdk/minSdk live here with com.android.kotlin.multiplatform.library
    // jvmToolchain(17) above already covers the JVM target for this Android compilation.
    android {
        namespace = "com.sirelon.marsroverphotos.shared"
        // 37.1: androidx.compose 1.13 (pulled in by Compose Multiplatform 1.13) requires it.
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = 24
    }

    // iOS targets — XCFramework bundles both slices so Xcode picks the right one
    // for simulator and real device builds automatically.
    val xcf = XCFramework("shared")
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { target ->
        target.binaries.framework {
            baseName = "shared"
            isStatic = true
            export(libs.koin.core)
            xcf.add(this)
        }
    }

    // Desktop (JVM) target
    jvm("desktop")

    // `mobileMain` = androidMain + iosMain. Holds the store-billing (RevenueCat) and Remote Config
    // implementations: purchases-kmp publishes no JVM variant and GitLive's JVM Remote Config shim
    // is non-functional, so desktop gets fakes from desktopMain instead.
    // withAndroidTarget() matches only the legacy KotlinAndroidTarget; the AGP 9 KMP library target is
    // a different type, so the Android compilations are selected by platform type instead.
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("mobile") {
                withCompilations { it.platformType == org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType.androidJvm }
                // Nested by name so the default template's `iosMain` becomes a child of `mobileMain`;
                // a bare withIos() here would attach the iOS compilations directly and leave iosMain
                // unable to see mobileMain (sibling fragments are invisible to each other in K2).
                group("ios") {
                    withIos()
                }
            }
        }
    }

    // Web (Wasm) target - TEMPORARILY DISABLED
    // TODO: WASM support requires significant refactoring:
    // - Room Database doesn't support WASM
    // - Need to implement expect/actual for all database-dependent code
    // - Or use alternative storage (IndexedDB) for web
    // @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    // wasmJs {
    //     browser()
    // }

    sourceSets {
        // Common source set - shared across all platforms
        commonMain.dependencies {
            // Compose Multiplatform (direct coordinates — compose.XXX shorthands deprecated in 1.12+)
            implementation(libs.compose.mp.runtime)
            implementation(libs.compose.mp.foundation)
            implementation(libs.compose.mp.material3)
            implementation(libs.compose.mp.material3.adaptive.nav.suite)
            implementation(libs.compose.mp.ui)
            implementation(libs.compose.mp.components.resources)
            implementation(libs.compose.mp.components.ui.tooling.preview)

            // Ktor (networking)
            implementation(libs.ktor.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)

            // Kotlinx Serialization
            implementation(libs.kotlinx.serialization.json)

            // Kotlinx DateTime
            implementation(libs.kotlinx.datetime)

            // Coroutines
            implementation(libs.kotlinx.coroutines.core)

            // Koin Multiplatform
            api(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.koin.compose.navigation3)

            // Image loading (Coil KMP)
            implementation(libs.coil)
            implementation(libs.coil.network)

            // Zoomable (pinch-to-zoom for Compose Multiplatform)
            implementation(libs.zoomable)

            // Immutable collections
            implementation(libs.kotlinx.collections.immutable)

            // Lifecycle
            implementation(libs.lifecycle.viewmodel)
            implementation(libs.lifecycle.runtime.compose.multiplatform)

            // Navigation 3
            implementation(libs.navigation3.runtime)
            implementation(libs.navigation3.ui)
            implementation(libs.lifecycle.viewmodel.navigation3)

            // Kermit logging
            implementation(libs.kermit)

            // Paging (common)
            implementation(libs.paging.common)
            implementation(libs.paging.compose)

            // Room KMP (Android, iOS, Desktop only - no WASM support)
            implementation(libs.androidx.room.runtime)
            // room-paging supports all KMP targets since room3 3.0.0-alpha05 (b/339934824)
            implementation(libs.androidx.room.paging)

            // GitLive Firebase KMP (Firestore supports all platforms)
            implementation(libs.gitlive.firebase.firestore)
        }

        // Android-specific dependencies
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.koin.android)

            // Firebase native (Android-only — GitLive wraps these, still needed for Android init)
            implementation(libs.firebase.analytics.versioned)
            implementation(libs.firebase.crashlytics.versioned)
            implementation(libs.firebase.firestore.versioned)
            implementation(libs.firebase.messaging.versioned)
            implementation(libs.firebase.config.versioned)
            // Custom trace for per-phase HTTP timings (SIR-167)
            implementation(libs.firebase.perf.versioned)

            // GitLive Firebase KMP (analytics + crashlytics — Android + iOS only)
            implementation(libs.gitlive.firebase.analytics)
            implementation(libs.gitlive.firebase.crashlytics)
            // Cloud Messaging stays out of commonMain: its JVM actual throws NotImplementedError,
            // so Desktop must reach PushNotifications through NoOpPushNotifications instead.
            implementation(libs.gitlive.firebase.messaging)

            // AndroidX
            implementation(libs.androidx.ktx)

            // AdMob (real banner is rendered from AdSlot.android.kt)
            implementation(libs.play.services.ads)

            // Google Play in-app review (Android only)
            implementation(libs.play.review.ktx)
            // Google Play in-app update (Android only)
            implementation(libs.play.app.update.ktx)
        }

        // Android + iOS only (see the hierarchy template above)
        val mobileMain by getting {
            dependencies {
                implementation(libs.purchases.kmp.core)
                implementation(libs.gitlive.firebase.config)
            }
        }

        // iOS-specific dependencies
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)

            // GitLive Firebase KMP (analytics + crashlytics — Android + iOS only)
            implementation(libs.gitlive.firebase.analytics)
            implementation(libs.gitlive.firebase.crashlytics)
            // Requires the FirebaseMessaging SPM product on the iOS app target — see iosApp/README.md.
            implementation(libs.gitlive.firebase.messaging)
        }

        // Desktop-specific dependencies
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.androidx.sqlite.bundled)
            }
        }

        // The store-screenshot renderer runs the app's view models, whose viewModelScope needs a
        // Main dispatcher; the desktop app gets Swing's from Compose Desktop at runtime.
        val desktopTest by getting {
            dependencies {
                implementation(libs.kotlinx.coroutines.swing)
            }
        }

        // Web-specific dependencies (WASM disabled for now)
        // val wasmJsMain by getting {
        //     dependencies {
        //         implementation(libs.ktor.client.js)
        //     }
        // }

        // Common test dependencies
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            @OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)
            implementation(libs.kotlin.test.annotations.common)
            implementation(libs.kotlinx.coroutines.test)
            // TestPager for pager-level integration tests (KMP since paging 3.3.0)
            implementation(libs.paging.testing)
            // MockEngine, so tests can assert the shape of an outgoing request
            implementation(libs.ktor.client.mock)
        }
    }
}

// The store-screenshot renderer (desktopTest, STORE_RENDER=1) shows the real version on About.
tasks.withType<Test>().matching { it.name == "desktopTest" }.configureEach {
    systemProperty("app.version", AppVersion.name)
    // The fullscreen viewer's zoomable library ships Java 21 bytecode; the desktop app runs on 21 too.
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
    // firebase-java-sdk bundles old copies of androidx.lifecycle / savedstate classes. First on the
    // classpath, they shadow the real ones and Compose's headless scene fails with
    // NoSuchFieldError: Companion. Last, the real classes win.
    val testClasspath = classpath
    classpath = testClasspath.filter { !it.name.startsWith("firebase-java-sdk") } +
        testClasspath.filter { it.name.startsWith("firebase-java-sdk") }
}

compose.resources {
    packageOfResClass = "com.sirelon.marsroverphotos.shared.resources"
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    // KSP for Room - all platforms with Room support (Android, iOS, Desktop)
    add("kspCommonMainMetadata", libs.androidx.room.compiler)
    add("kspAndroid", libs.androidx.room.compiler)
    add("kspIosArm64", libs.androidx.room.compiler)
    add("kspIosSimulatorArm64", libs.androidx.room.compiler)
    add("kspDesktop", libs.androidx.room.compiler)

    constraints {
        // dev.gitlive:firebase-java-sdk (the desktop Firebase shim) asks for protobuf-javalite
        // 3.25.3 through grpc-protobuf-lite. Versions below 3.25.5 carry CVE-2024-7254, so the
        // desktop classpath is held at the patched 3.25.x. Android resolves 4.x on its own.
        add("desktopMainImplementation", "com.google.protobuf:protobuf-javalite:3.25.5") {
            because("CVE-2024-7254 is fixed in 3.25.5")
        }
    }
}
