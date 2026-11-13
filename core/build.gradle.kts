import java.util.Properties

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val hearwayApiKey: String = localProps.getProperty("HEARWAY_API_KEY")
    ?: System.getenv("HEARWAY_API_KEY")
    ?: "hw_dev_unauthenticated_key"
val hearwayBackendUrl: String = localProps.getProperty("HEARWAY_BACKEND_URL")
    ?: System.getenv("HEARWAY_BACKEND_URL")
    ?: "http://10.0.2.2:8000/"
val osmUserAgent: String = localProps.getProperty("OSM_USER_AGENT")
    ?: System.getenv("OSM_USER_AGENT")
    ?: "HearWay-Sentinel-Android/1.0 (CU-DTI-Project)"

android {
    namespace = "com.quantamspark.hearway.core"
    compileSdk = 35

    defaultConfig {
        minSdk = 26

        buildConfigField("String", "HEARWAY_API_KEY", "\"${hearwayApiKey.replace("\"", "")}\"")
        buildConfigField("String", "HEARWAY_BACKEND_URL", "\"${hearwayBackendUrl.replace("\"", "")}\"")
        buildConfigField("String", "OSM_USER_AGENT", "\"${osmUserAgent.replace("\"", "")}\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api("androidx.core:core-ktx:1.13.1")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Room SQLite Database (v2)
    val roomVersion = "2.6.1"
    api("androidx.room:room-runtime:$roomVersion")
    api("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // Retrofit2 + OkHttp3 + Gson
    api("com.squareup.retrofit2:retrofit:2.11.0")
    api("com.squareup.retrofit2:converter-gson:2.11.0")
    api("com.squareup.okhttp3:okhttp:4.12.0")
    api("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Google Play Services FusedLocationProviderClient for Phase 5 Live GPS
    api("com.google.android.gms:play-services-location:21.3.0")

    // Unit Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}
