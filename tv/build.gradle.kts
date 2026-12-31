import com.android.build.api.variant.ApplicationVariant
import com.android.build.api.variant.BuildConfigField
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.play.publisher)
    alias(libs.plugins.androidx.baselineprofile)
}

val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) load(FileInputStream(file))
    }

// --- Git tag-based versioning (shared with :app, offset for multi-APK) ---
// TV version codes add 200_000_000 so they never collide with the phone app (base
// band) or the Wear app (+100_000_000) within the shared applicationId.
val gitDescribeResult =
    providers.exec {
        commandLine("git", "describe", "--tags", "--long", "--match", "v[0-9]*")
        isIgnoreExitValue = true
    }
val gitDescribe =
    gitDescribeResult.result.get().exitValue.let { exitCode ->
        if (exitCode == 0) {
            gitDescribeResult.standardOutput.asText
                .get()
                .trim()
        } else {
            ""
        }
    }

val versionPattern = Regex("""^v(\d+)\.(\d+)\.(\d+)-(\d+)-g[0-9a-f]+$""")
val versionMatch = versionPattern.matchEntire(gitDescribe)

val vMajor = versionMatch?.groupValues?.get(1)?.toInt() ?: 0
val vMinor = versionMatch?.groupValues?.get(2)?.toInt() ?: 0
val vPatch = versionMatch?.groupValues?.get(3)?.toInt() ?: 0
val commitDistance = versionMatch?.groupValues?.get(4)?.toInt() ?: 0

val computedVersionCode =
    maxOf(1, 200_000_000 + vMajor * 1_000_000 + vMinor * 10_000 + vPatch * 100 + commitDistance)
val computedVersionName =
    if (commitDistance == 0) {
        "$vMajor.$vMinor.$vPatch"
    } else {
        "$vMajor.$vMinor.$vPatch-dev.$commitDistance"
    }

// TBA debug config is resolved in the root build.gradle.kts (tba.debug.server, etc.). A blank debug key falls back to the
// bundled sample events (USE_MOCK_DATA), so a fresh clone builds a working TV app
// with no secrets configured.
val tbaDebugKey: String = rootProject.extra["tbaDebugKey"] as String? ?: ""
val tbaDebugUrl: String = rootProject.extra["tbaDebugUrl"] as String? ?: "http://10.0.2.2:8080/"
val tbaProdUrl = "https://www.thebluealliance.com/"

android {
    namespace = "com.thebluealliance.android.tv"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.thebluealliance.androidclient"
        minSdk = 24
        targetSdk = 37
        versionCode = computedVersionCode
        versionName = computedVersionName

        // Production defaults; the debug buildType overrides these below. Release builds
        // ship with no embedded TBA key — ApiKeyProvider fetches the live key from
        // Firebase Remote Config (apiv3_auth_key), mirroring :app and :wear.
        buildConfigField("String", "TBA_API_KEY", "\"\"")
        buildConfigField("String", "TBA_BASE_URL", "\"$tbaProdUrl\"")
        buildConfigField("boolean", "USE_MOCK_DATA", "false")
    }

    signingConfigs {
        create("release") {
            storeFile =
                rootProject.file(
                    localProperties.getProperty("release.store.file", "release.keystore"),
                )
            storePassword = localProperties.getProperty("release.store.password", "")
            keyAlias = localProperties.getProperty("release.key.alias", "")
            keyPassword = localProperties.getProperty("release.key.password", "")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".development"
            buildConfigField("String", "TBA_API_KEY", "\"$tbaDebugKey\"")
            buildConfigField("String", "TBA_BASE_URL", "\"$tbaDebugUrl\"")
            buildConfigField("boolean", "USE_MOCK_DATA", "${tbaDebugKey.isBlank()}")
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        // Advisory rule that fires whenever a newer (beta) SDK exists. We bump
        // targetSdk deliberately, not on every API release.
        disable += "OldTargetApi"
        // Advisory rules that fire whenever a newer dependency or Gradle version exists.
        // Dependabot already handles upgrades; otherwise every release of any
        // dep would turn every open PR red. (AGP exposes this as two issue IDs
        // depending on version — disable both.)
        disable += "GradleDependency"
        disable += "NewerVersionAvailable"
        disable += "AndroidGradlePluginVersion"
        // The TV launcher icon is intentionally a full-bleed brand field (Google TV masks
        // the square icon to a circle; the prior webp icon was full-bleed too). This rule
        // targets phone launcher icons and is a false positive for the TV mipmap rasters.
        disable += "IconLauncherShape"
    }

    @Suppress("UnstableApiUsage")
    testOptions {
        unitTests.all {
            it.useJUnitPlatform()
        }
    }
}

// The Baseline Profile is generated on demand (`./gradlew :tv:generateBaselineProfile` with a TV
// emulator or device attached) and committed to src/main/generated/baselineProfiles/. Release builds
// only package the committed file, so they never need a device: generating during the release build
// is what broke the phone app's first attempt (#1138, reverted in #1161).
// To regenerate: copy tv/src/release/google-services.json into tv/src/nonMinifiedRelease/ (and
// tv/src/benchmarkRelease/ for StartupBenchmark) — the Google Services plugin looks the file up per
// build type, and it stays gitignored. Then attach a TV
// emulator or device on API 33+, run the task, and commit the updated baseline-prof.txt.
baselineProfile {
    mergeIntoMain = true
    saveInSrc = true
    automaticGenerationDuringBuild = false
    // The generator's startup() test also writes startup-prof.txt, which R8 uses to lay out the
    // minified release's DEX so cold-start code lands in the primary dex.
}

// The plugin profiles and benchmarks `nonMinifiedRelease` / `benchmarkRelease` copies of `release`.
// Point them at the bundled sample feed so the journey needs no network or API key and always sees
// the same deterministic rows, and sign them with the debug key so no release keystore is needed.
androidComponents {
    onVariants(selector().withBuildType("nonMinifiedRelease")) { it.useMockDataForProfiling() }
    onVariants(selector().withBuildType("benchmarkRelease")) { it.useMockDataForProfiling() }
}

fun ApplicationVariant.useMockDataForProfiling() {
    buildConfigFields?.put(
        "USE_MOCK_DATA",
        BuildConfigField("boolean", "true", "Baseline Profile journey: bundled sample feed"),
    )
    signingConfig.setConfig(android.signingConfigs.getByName("debug"))
}

play {
    serviceAccountCredentials.set(
        rootProject.file(
            localProperties.getProperty("play.service.account.key", "play-service-account.json"),
        ),
    )
    // Piggyback on :app's "alpha" track. Play routes the AAB to TV devices via the
    // <uses-feature android:name="android.software.leanback" android:required="true"/>
    // declaration + LEANBACK_LAUNCHER intent, so phone testers get :app and TV testers
    // get :tv from a single release.
    track.set("alpha")
    defaultToAppBundles.set(true)
    // :tv defers; :app commits the shared edit (so :app must run last — wired
    // via mustRunAfter on the :app side). Both AABs land in one Play release.
    commit.set(false)
}

dependencies {
    constraints {
        implementation(libs.navigationevent) {
            because("1.1 crashes when a back gesture outlives the screen handling it")
        }
    }

    // Shared modules
    implementation(project(":core-network"))
    implementation(project(":core-theme"))

    // Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    // Compose for TV (focus-aware Material components for the 10-foot UI). Used instead of
    // compose-material3, not alongside it: mixing the two gives two MaterialThemes.
    implementation(libs.androidx.tv.material)
    debugImplementation(libs.compose.ui.tooling)

    // AndroidX
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)

    // Navigation 3 (feed ⇄ About). No lifecycle-viewmodel-navigation3: both ViewModels stay
    // activity-scoped so neither screen reloads on a round-trip.
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)

    // Coroutines
    implementation(libs.coroutines.android)

    // Serialization
    implementation(libs.serialization.json)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    // Coil — stream thumbnails layered over the card's placeholder art
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Firebase — Crashlytics + Analytics auto-initialize via the google-services
    // plugin and the bundled google-services.json. Remote Config fetches the TBA
    // API key from apiv3_auth_key on release builds. All matching :app and :wear.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.config)

    // play-services-basement (pulled in transitively by Firebase) declares an ancient
    // androidx.fragment:fragment:1.1.0, which Play flags as outdated. This Compose+leanback app
    // doesn't use fragments directly, but nothing else here requests a newer one (:app/:wear get
    // 1.5.x transitively), so :tv resolves to 1.1.0. Pin the transitive to the current stable.
    implementation(libs.fragment)

    // Installs the bundled Baseline Profile on sideloaded / non-Play installs (Play does it itself).
    implementation(libs.profileinstaller)
    baselineProfile(project(":tv-baselineprofile"))

    // Core library desugaring (java.time on minSdk 24)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // Testing (JUnit 5 / Jupiter, matching :app)
    testImplementation(libs.junit.api)
    testRuntimeOnly(libs.junit.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}
