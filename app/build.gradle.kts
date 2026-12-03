plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.reputationtenability.scanner"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.reputationtenability.scanner"
        minSdk = 24
        targetSdk = 35
        // CI passes its run number so every published build upgrades the last one.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "1.0.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
        // The portal this app files exhibits into. Override per build with -PportalUrl=https://...
        val portalUrl = (project.findProperty("portalUrl") as String?)
            ?: "https://www.reputation-tenability.com"
        buildConfigField("String", "PORTAL_URL", "\"$portalUrl\"")
    }

    // Release signing key comes only from CI secrets (never from the repo).
    val keystorePath = System.getenv("RT_KEYSTORE_PATH")
    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("RT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RT_KEY_ALIAS")
                keyPassword = System.getenv("RT_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Shrinking off: ML Kit and PdfBox use reflection; safer to ship unshrunk.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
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
    lint {
        // Print lint findings into the CI log so release-blocking issues are visible.
        textReport = true
        textOutput = file("stdout")
    }
    packaging {
        resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // Our own camera screen (live edge outline, grid, torch, multi-page). Apache 2.0.
    val cameraX = "1.4.1"
    implementation("androidx.camera:camera-core:$cameraX")
    implementation("androidx.camera:camera-camera2:$cameraX")
    implementation("androidx.camera:camera-lifecycle:$cameraX")
    implementation("androidx.camera:camera-view:$cameraX")

    // Google ML Kit document scanner (kept as an option): edge detection, perspective crop, multi-page, no camera permission needed
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0-beta1")
    // On-device text recognition for Extract text, Word and Excel (model delivered by Play services)
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    // PDF creation (Apache 2.0)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // Networking + encrypted token storage
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.security:security-crypto:1.0.0")
    // Google sign-in runs on the portal website in a Custom Tab, then hands back to the app
    implementation("androidx.browser:browser:1.8.0")

    testImplementation("junit:junit:4.13.2")
}
