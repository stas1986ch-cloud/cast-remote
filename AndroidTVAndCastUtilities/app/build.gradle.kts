/**
 * @file build.gradle.kts
 * @summary Gradle module configuration for Google Screen Control and Cast (v3.9).
 * @description Configures SDK 35, authorized Google Home OAuth applicationId, Kotlin 2.4.0 stdlib alignment, and Play Services Home 17.1.0 dependencies.
 * @testing Validated live on emulator release APK and via gradlew assembleRelease + lintVitalRelease.
 */
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val keystoreProperties = Properties().apply {
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.isFile) {
        propsFile.inputStream().use { load(it) }
    }
}

fun secretProp(propKey: String, envKey: String): String? =
    keystoreProperties.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: (project.findProperty(propKey) as? String)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }

val releaseStoreFilePath = secretProp("storeFile", "RELEASE_STORE_FILE")
val releaseStorePassword = secretProp("storePassword", "RELEASE_STORE_PASSWORD")
val releaseKeyAlias = secretProp("keyAlias", "RELEASE_KEY_ALIAS")
val releaseKeyPassword = secretProp("keyPassword", "RELEASE_KEY_PASSWORD")
val releaseStoreFile = releaseStoreFilePath?.let { rootProject.file(it) }
val hasReleaseSigning = releaseStoreFile != null &&
    releaseStoreFile.isFile &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

// Google AdMob official test IDs (used for debug builds only)
val debugAdMobAppId = "ca-app-pub-3940256099942544~3347511713"
val debugAdMobSplashAdUnitId = "ca-app-pub-3940256099942544/6300978111"

// TODO: Set your real production AdMob IDs in git-ignored keystore.properties (admobAppId / admobSplashAdUnitId),
// local gradle.properties, or CI secrets (ADMOB_APP_ID / ADMOB_SPLASH_AD_UNIT_ID) before publishing to Play.
val releaseAdMobAppId = secretProp("admobAppId", "ADMOB_APP_ID")
    ?: "ca-app-pub-0000000000000000~0000000000" // TODO: replace with real AdMob App ID
val releaseAdMobSplashAdUnitId = secretProp("admobSplashAdUnitId", "ADMOB_SPLASH_AD_UNIT_ID")
    ?: "ca-app-pub-0000000000000000/0000000000" // TODO: replace with real AdMob Splash Ad Unit ID

android {
    namespace = "com.project.autoswitch.ui"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.stas.castremote"
        minSdk = 26
        targetSdk = 36
        versionCode = 41
        versionName = "4.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = debugAdMobAppId
            buildConfigField("String", "ADMOB_SPLASH_AD_UNIT_ID", "\"$debugAdMobSplashAdUnitId\"")
        }
        release {
            isMinifyEnabled = false
            // Never sign release builds with the debug keystore; sign only when release credentials are configured.
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
            manifestPlaceholders["admobAppId"] = releaseAdMobAppId
            buildConfigField("String", "ADMOB_SPLASH_AD_UNIT_ID", "\"$releaseAdMobSplashAdUnitId\"")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        freeCompilerArgs.add("-Xskip-metadata-version-check")
    }
}

configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && requested.name.startsWith("kotlin-stdlib")) {
            useVersion("2.4.0")
        }
        if (requested.group == "org.jetbrains.kotlinx" && requested.name.startsWith("kotlinx-coroutines")) {
            useVersion("1.11.0")
        }
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.play.services.ads)
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.4.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("com.google.android.gms:play-services-home:17.1.0")
    implementation("com.google.android.gms:play-services-home-types:17.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
