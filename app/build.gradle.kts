plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.cdm.player"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cdm.player"
        minSdk = 26
        targetSdk = 34
        versionCode = 10
        versionName = "1.9"
    }

    // ONE fixed signing key for every build (debug + release), committed in
    // keystore/cdm-player.jks, so updates always install over the previous
    // version. NEVER replace or lose this keystore.
    signingConfigs {
        create("cdmplayer") {
            storeFile = file("../keystore/cdm-player.jks")
            storePassword = (project.findProperty("CDM_PLAYER_STORE_PASSWORD") as String?) ?: "cdmplayer123"
            keyAlias = (project.findProperty("CDM_PLAYER_KEY_ALIAS") as String?) ?: "cdmplayer"
            keyPassword = (project.findProperty("CDM_PLAYER_KEY_PASSWORD") as String?) ?: "cdmplayer123"
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("cdmplayer") }
        release {
            signingConfig = signingConfigs.getByName("cdmplayer")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/versions/**" } }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.media3:media3-exoplayer:1.5.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.0")
    implementation("androidx.media3:media3-exoplayer-dash:1.5.0")
    implementation("androidx.media3:media3-ui:1.5.0")
    implementation("androidx.media3:media3-session:1.5.0")
    implementation("androidx.media3:media3-cast:1.5.0")
    // FFmpeg audio decoder (AC3/EAC3/DTS/TrueHD...). Google does not publish
    // media3-decoder-ffmpeg to Maven; Jellyfin publishes the same extension
    // built against the matching Media3 version on Maven Central.
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")
    implementation("com.hierynomus:smbj:0.13.0")
    implementation("commons-net:commons-net:3.10.0")
    implementation("com.google.android.gms:play-services-cast-framework:21.5.0")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
