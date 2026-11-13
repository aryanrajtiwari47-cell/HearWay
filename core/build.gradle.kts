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

val resolvedApiKey: String = (localProps.getProperty("HEARWAY_API_KEY")
    ?: System.getenv("HEARWAY_API_KEY")
    ?: "DEV_LOCAL_ONLY_KEY_DO_NOT_USE_IN_PROD").replace("\"", "").trim()

val resolvedBaseUrl: String = (localProps.getProperty("HEARWAY_BASE_URL")
    ?: localProps.getProperty("HEARWAY_BACKEND_URL")
    ?: System.getenv("HEARWAY_BASE_URL")
    ?: System.getenv("HEARWAY_BACKEND_URL")
    ?: "http://10.0.2.2:8000/").replace("\"", "").trim()

val resolvedOsmUserAgent: String = (localProps.getProperty("OSM_USER_AGENT")
    ?: System.getenv("OSM_USER_AGENT")
    ?: "HearWay-Sentinel-Android/1.0 (CU-DTI-Project)").replace("\"", "").trim()

android {
    namespace = "com.quantamspark.hearway.core"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")

        buildConfigField("String", "HEARWAY_API_KEY", "\"$resolvedApiKey\"")
        buildConfigField("String", "HEARWAY_BASE_URL", "\"$resolvedBaseUrl\"")
        buildConfigField("String", "HEARWAY_BACKEND_URL", "\"$resolvedBaseUrl\"")
        buildConfigField("String", "OSM_USER_AGENT", "\"$resolvedOsmUserAgent\"")
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        noCompress += listOf("tflite", "lite")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.google.android.gms:play-services-location:21.3.0")

    // Model 1 & 2: LiteRT / TensorFlow Lite CPU Runtime for 1D-CNN IMU Classifier
    implementation("org.tensorflow:tensorflow-lite:2.16.1")

    // Model 3: CameraX + On-Device Face Landmark/Contour Detection (5-10 FPS DMS)
    val cameraXVersion = "1.3.4"
    api("androidx.camera:camera-core:$cameraXVersion")
    api("androidx.camera:camera-camera2:$cameraXVersion")
    api("androidx.camera:camera-lifecycle:$cameraXVersion")
    api("com.google.mlkit:face-detection:16.1.7")

    // Offline Dead-Zone Outbox Sync Worker
    api("androidx.work:work-runtime-ktx:2.9.1")

    // Room Local SQLite Corridor Cache
    val roomVersion = "2.6.1"
    api("androidx.room:room-runtime:$roomVersion")
    api("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // Retrofit & OkHttp
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Unit Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}
