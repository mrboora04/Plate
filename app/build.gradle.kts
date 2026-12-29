import java.util.Properties

// The release key comes from local.properties (never committed):
//   plate.keystore=/path/to/plate-release.keystore
//   plate.storePassword=...  plate.keyAlias=...  plate.keyPassword=...
// Updates only install over an existing Plate if they're signed with the same key.
val signing = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.mrboora.plate"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mrboora.plate"
        minSdk = 26
        targetSdk = 35
        versionCode = 91
        versionName = "2.16.17"
        // Where the app looks for updates: main for releases; test builds pass
        // -Pplate.updateBranch=<test branch> so updates can be tried before a release.
        buildConfigField("String", "UPDATE_BRANCH", "\"${project.findProperty("plate.updateBranch") ?: "main"}\"")
        // Free USDA FoodData Central key (api.data.gov) for online search; blank uses the shared DEMO_KEY.
        buildConfigField("String", "FDC_API_KEY", "\"${project.findProperty("plate.fdcKey") ?: System.getenv("FDC_API_KEY") ?: ""}\"")
    }

    signingConfigs {
        signing.getProperty("plate.keystore")?.let { path ->
            create("plate") {
                storeFile = file(path)
                storePassword = signing.getProperty("plate.storePassword")
                keyAlias = signing.getProperty("plate.keyAlias")
                keyPassword = signing.getProperty("plate.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Plate's own key if configured, else the machine's debug key (fine for local testing only).
            signingConfig = signingConfigs.findByName("plate") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures { compose = true; buildConfig = true }


    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2g"
            // The whole assertion in the run's log, not just the line number.
            it.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
            it.systemProperty("screenshots.dir", rootProject.file("docs/screenshots").absolutePath)
            // Screenshots through Android's hardware copy, so layers (shared transitions) are drawn too.
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            // Robolectric downloads Android itself: from the same mirror as settings.gradle.kts.
            it.systemProperty("robolectric.dependency.repo.id", "central-mirror")
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        }
    }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.code.scanner)
    // Reads the words on an order screenshot, on the phone (board OrderShot).
    implementation(libs.play.services.text.recognition)
    // The camera inside the "Scan the label" pop-up (board LabelScan).
    implementation(libs.androidx.camera.camera2)
    // Draws the code for sharing a dish (board ShareDish).
    implementation(libs.zxing.core)
    implementation(libs.play.services.barcode.scanning)
    implementation(libs.androidx.camera.view)
    // Already inside the app through Google's libraries; the camera's answers are its futures.
    implementation(libs.guava)
    implementation(libs.androidx.work.runtime.ktx)
    // Read steps only, with permission (premium "Burn from your real week").
    implementation(libs.androidx.health.connect)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
}
