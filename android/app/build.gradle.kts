import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// android/local.properties (not committed). CI writes one from the repo's secrets.
val props = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "home.brimley"
    compileSdk = 34

    defaultConfig {
        applicationId = "home.brimley"
        minSdk = 33          // the DC-1 runs Android 13
        targetSdk = 34
        // CI sets home.versionCode to its run number, so each build on main is newer
        // than the last and the tablet's Update button knows to offer it.
        versionCode = props.getProperty("home.versionCode", "1").toInt()
        versionName = "0.1.$versionCode"

        // Set these in android/local.properties (not committed):
        //   home.apiBase=https://home.yourdomain.com
        //   home.apiToken=<the "tablet" secret from HOME_API_TOKENS>
        //   home.nightClock=true    (optional; shows only a clock from 8pm to 6am. Off by default,
        //                            because CI builds the tablet's APK without this line.)
        //   home.spotifyClientId=<Spotify app client ID>  (optional; wakes Spotify before an album)
        //   home.keystore=/path/to/keystore, home.keystorePassword, home.keyAlias, home.keyPassword
        //       (optional; signs release builds. Use the key the tablet's copy was signed with.)
        buildConfigField("String", "API_BASE", "\"${props.getProperty("home.apiBase", "")}\"")
        buildConfigField("String", "API_TOKEN", "\"${props.getProperty("home.apiToken", "")}\"")
        buildConfigField("boolean", "NIGHT_CLOCK", props.getProperty("home.nightClock", "false"))
        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"${props.getProperty("home.spotifyClientId", "")}\"")
    }

    val keystore = props.getProperty("home.keystore")
    signingConfigs {
        if (keystore != null) create("home") {
            storeFile = rootProject.file(keystore)
            storePassword = props.getProperty("home.keystorePassword")
            keyAlias = props.getProperty("home.keyAlias")
            keyPassword = props.getProperty("home.keyPassword")
        }
    }

    buildTypes {
        release {
            if (keystore != null) signingConfig = signingConfigs.getByName("home")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests.isReturnDefaultValues = true }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)
    implementation(libs.androidx.media3.exoplayer)
    implementation(files("libs/spotify-app-remote-release-0.8.0.aar"))
    implementation(libs.gson)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kxml2)
}
