import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Supabase URL + publishable key are public (the website ships them too). Read from the web app's .env.local
// so there's one source of truth; -PsupabaseUrl / -PsupabaseKey override. Never put the secret key here.
val webEnv: Map<String, String> = rootDir.parentFile.resolve(".env.local").takeIf { it.exists() }?.readLines()
    ?.filter { '=' in it && !it.trimStart().startsWith("#") }
    ?.associate { it.substringBefore('=').trim().removePrefix("﻿") to it.substringAfter('=').trim() }
    ?: emptyMap()
fun setting(prop: String, envKey: String): String =
    providers.gradleProperty(prop).orNull ?: webEnv[envKey] ?: error("Set $envKey in ../.env.local or pass -P$prop")

android {
    namespace = "app.tea4tea.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.tea4tea.android" // placeholder: pick the final id before the first Play upload (it can't change after)
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.2"
        buildConfigField("String", "SERVER_URL", "\"${providers.gradleProperty("tea4teaUrl").get()}\"")
        buildConfigField("String", "SUPABASE_URL", "\"${setting("supabaseUrl", "NEXT_PUBLIC_SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${setting("supabaseKey", "NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY")}\"")
        // The website's OAuth client ID (public): server client ID for native Google sign-in.
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"${setting("googleClientId", "GOOGLE_CLIENT_ID")}\"")
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    buildTypes {
        // DEV = may talk to a dev server over http on the LAN, changeable in Settings → Developer.
        debug {
            manifestPlaceholders["cleartext"] = "true"
            buildConfigField("boolean", "DEV", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            manifestPlaceholders["cleartext"] = "false"
            buildConfigField("boolean", "DEV", "false")
        }
        // Optimized like release (smooth UI) but signed with the debug key and allowed on the dev server: the APK to test with.
        // ponytail: signed with the local debug key; real releases need an upload key (signingConfigs) before Play.
        create("preview") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            manifestPlaceholders["cleartext"] = "true"
            buildConfigField("boolean", "DEV", "true")
            matchingFallbacks += "release"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    // Material 3 via Jetpack Compose. Networking, JSON, images and background work stay on platform APIs.
    implementation(platform("androidx.compose:compose-bom:2025.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.10.1")
    // Native Google sign-in (account sheet) + Play Console consent. Asked for explicitly; Google's own libraries.
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.google.android.gms:play-services-auth:21.3.0")
}
