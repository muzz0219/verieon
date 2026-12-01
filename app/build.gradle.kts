import java.time.LocalDate
import java.time.ZoneOffset

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.mozammil.verieon"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mozammil.verieon"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Build info (Slice F, R-BUILD — ARCHITECTURE.md §9.5): the
        // About screen shows exactly which build is running.
        // "unknown" when git is unavailable (never fails the build).
        // Plain JDK ProcessBuilder — no Gradle exec API involved, so
        // this cannot fail configuration on any Gradle version.
        val gitCommit = runCatching {
            val process = ProcessBuilder("git", "rev-parse", "--short", "HEAD")
                .directory(projectDir)
                .start()
            process.inputStream.bufferedReader().readText().trim()
                .also { process.waitFor() }
        }.getOrDefault("unknown")
        buildConfigField("String", "GIT_COMMIT", "\"$gitCommit\"")
        buildConfigField(
            "String",
            "BUILD_DATE",
            "\"${LocalDate.now(ZoneOffset.UTC)}\"",
        )
        // Hotfix 2.3 — the slice name in Diagnostics comes from the
        // real build (commit + date are already dynamic below); the
        // old hard-coded "2.5" footer lied on the 2.2 build.
        buildConfigField("String", "SLICE_NAME", "\"2.5\"")
        // Last.fm (Integrations hub, 1 Dec 2026): the app's own API
        // key + shared secret, baked in at build time from CI
        // secrets so no user ever enters one. The key powers the
        // Brain's similar-track/artist bonuses (fix/lastfm-default-key)
        // and the Last.fm account row (scrobbling). Absent (local
        // builds) the fields are blank and the app runs with those
        // features off — it never crashes. Values are never logged.
        val lastFmApiKey = System.getenv("LASTFM_API_KEY")?.trim().orEmpty()
        val lastFmSharedSecret =
            System.getenv("LASTFM_SHARED_SECRET")?.trim().orEmpty()
        buildConfigField(
            "String",
            "LASTFM_API_KEY",
            "\"${lastFmApiKey.replace("\"", "\\\"").replace("\n", "")}\"",
        )
        buildConfigField(
            "String",
            "LASTFM_SHARED_SECRET",
            "\"${lastFmSharedSecret.replace("\"", "\\\"").replace("\n", "")}\"",
        )
        // Spotify (fix/spotify-normal-logos, 1 Dec 2026): Verieon's
        // own Spotify developer-app client ID, baked in at build
        // time from the CI secret so no user ever enters one. A
        // PKCE public client needs no secret — the ID is public by
        // design. Absent (local builds, or before the app is
        // created) the field is blank and the hub falls back to the
        // user-entered Client ID (the old one-time setup). The value
        // is never logged.
        val spotifyClientId = System.getenv("SPOTIFY_CLIENT_ID")?.trim().orEmpty()
        buildConfigField(
            "String",
            "SPOTIFY_CLIENT_ID",
            "\"${spotifyClientId.replace("\"", "\\\"").replace("\n", "")}\"",
        )
        // Share-as-card (fix/share-as-card, 1 Dec 2026): the IDs
        // the share sheet needs. Facebook App ID (free at
        // developers.facebook.com, no review for story sharing)
        // attributes the Instagram Story card; the Snap Kit client
        // ID (Snap Kit developer portal) gates the Snapchat option
        // and its Creative Kit upgrade. Both are public identifiers
        // by design, never secrets — but absent (local builds, or
        // before the apps are created) the fields are blank and the
        // matching share option simply hides. The values are never
        // logged.
        val sharingFacebookAppId =
            System.getenv("SHARING_FACEBOOK_APP_ID")?.trim().orEmpty()
        buildConfigField(
            "String",
            "SHARING_FACEBOOK_APP_ID",
            "\"${sharingFacebookAppId.replace("\"", "\\\"").replace("\n", "")}\"",
        )
        val snapKitClientId = System.getenv("SNAP_KIT_CLIENT_ID")?.trim().orEmpty()
        buildConfigField(
            "String",
            "SNAP_KIT_CLIENT_ID",
            "\"${snapKitClientId.replace("\"", "\\\"").replace("\n", "")}\"",
        )
        // Account system (fix/account-system): Google OAuth client ID
        // for sign-in. NOT in the repo and never invented — the user
        // creates the Android OAuth client in Google Cloud Console and
        // puts the id in gradle.properties as
        // verieonGoogleOAuthClientId=<id> (or the env var
        // VERIEON_GOOGLE_OAUTH_CLIENT_ID). Empty = Google sign-in
        // shows setup steps instead of a button that cannot work.
        val googleOAuthClientId = (
            project.findProperty("verieonGoogleOAuthClientId") as? String
                ?: System.getenv("VERIEON_GOOGLE_OAUTH_CLIENT_ID")
            ).orEmpty()
        buildConfigField(
            "String",
            "GOOGLE_OAUTH_CLIENT_ID",
            "\"$googleOAuthClientId\"",
        )
    }

    // Fixed signing key (Slice F, Rule 0.9): every build — debug
    // included — is signed with the same keystore, so updates install
    // over the old app and keep all data. CI decodes the keystore
    // from the OCTAVE_KEYSTORE_BASE64 secret into
    // $RUNNER_TEMP/octave.jks and passes OCTAVE_KEYSTORE_FILE (see
    // slice-f-workflow-patch.md). When the env vars are absent
    // (local builds) the default debug keystore is used, so local
    // checks still work.
    val fixedKeystoreFile = System.getenv("OCTAVE_KEYSTORE_FILE")
    if (!fixedKeystoreFile.isNullOrBlank()) {
        signingConfigs {
            create("octave") {
                storeFile = file(fixedKeystoreFile)
                storePassword = System.getenv("OCTAVE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("OCTAVE_KEY_ALIAS") ?: "octave"
                keyPassword = System.getenv("OCTAVE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (!fixedKeystoreFile.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("octave")
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    testOptions {
        unitTests {
            // Robolectric needs the app's resources/assets (the
            // bundled clients.json is read from assets in tests).
            isIncludeAndroidResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Room schema export (Slice F, Rule: exportSchema = true —
// ARCHITECTURE.md §6.3). Schemas land in app/schemas/ and are
// committed, so every version bump's diff is reviewed.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")

    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // Music Flow (Dec 2026): VerticalPager lives in foundation.
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("androidx.navigation:navigation-compose:2.8.0")

    implementation("com.google.dagger:hilt-android:2.51.1")
    ksp("com.google.dagger:hilt-compiler:2.51.1")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    implementation("io.coil-kt:coil-compose:2.7.0")

    // Hotfix 2.3 — Media3 1.7.1 (Echo pins 1.7.1; Verieon was 1.4.1).
    implementation("androidx.media3:media3-exoplayer:1.7.1")
    implementation("androidx.media3:media3-session:1.7.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
    // Real org.json for plain JVM unit tests: android.jar's org.json
    // is a stub that throws RuntimeException ("Stub!") on every call,
    // so any test touching JSONObject fails unless the real
    // implementation is on the test classpath. (Robolectric tests
    // are unaffected — Robolectric loads the real org.json itself.)
    // Test-only: nothing here ships in the APK.
    testImplementation("org.json:json:20240303")
    // Robolectric + Compose UI test (Slice F regression gate,
    // ARCHITECTURE.md §12.2 / Claude blocker 3). Test-only: nothing
    // here ships in the APK or phones home.
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
