import java.net.URI

plugins {
    id("com.android.application") version "9.5.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
}

val debugApiOrigin = providers.gradleProperty("sabaiApiOrigin")
    .orElse("https://moth-gold-web.vercel.app")
    .get()
val apiOrigin = URI.create(debugApiOrigin)
val uploadKeystore = providers.environmentVariable("SABAI_KEYSTORE_PATH")
val uploadStorePassword = providers.environmentVariable("SABAI_KEYSTORE_PASSWORD")
val uploadKeyAlias = providers.environmentVariable("SABAI_KEY_ALIAS")
val uploadKeyPassword = providers.environmentVariable("SABAI_KEY_PASSWORD")
val releaseSigningReady = listOf(uploadKeystore, uploadStorePassword, uploadKeyAlias, uploadKeyPassword)
    .all { !it.orNull.isNullOrBlank() }
require(
    apiOrigin.host != null &&
        (apiOrigin.scheme == "https" || (apiOrigin.scheme == "http" && apiOrigin.host == "127.0.0.1")) &&
        apiOrigin.rawUserInfo == null && apiOrigin.rawPath.orEmpty().isEmpty() &&
        apiOrigin.rawQuery == null && apiOrigin.rawFragment == null
) { "sabaiApiOrigin must be an HTTPS origin or http://127.0.0.1 with an optional port." }

android {
    namespace = "ph.sabai.marketplace"
    compileSdk = 36

    defaultConfig {
        applicationId = "ph.sabai.marketplace"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "API_ORIGIN", "\"https://moth-gold-web.vercel.app\"")
    }

    if (releaseSigningReady) {
        signingConfigs.create("upload") {
            storeFile = file(uploadKeystore.get())
            storePassword = uploadStorePassword.get()
            keyAlias = uploadKeyAlias.get()
            keyPassword = uploadKeyPassword.get()
            storeType = "PKCS12"
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_ORIGIN", "\"$debugApiOrigin\"")
        }
        release {
            signingConfig = signingConfigs.findByName("upload")
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }
}

tasks.matching { it.name == "bundleRelease" }.configureEach {
    doFirst {
        check(releaseSigningReady) { "Set all four SABAI upload signing environment variables before building a release bundle." }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.09.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
