import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.etsprivate"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        ndk { abiFilters += listOf("arm64-v8a") }
        applicationId = "ca.synocti.etsplus"
        minSdk = 26
        targetSdk = 37

        versionCode = 10103
        versionName = "1.1.3"
        manifestPlaceholders["label"] = "@string/app_name"
    }

    fun key(name: String) = File(System.getProperty("user.home"), ".android/$name.properties").takeIf { it.exists() }
        ?.let { file -> Properties().apply { file.inputStream().use(::load) } }
    val releaseKey = key("ets-plus-release")
    signingConfigs {
        if (releaseKey != null) {
            create("githubRelease") {
                storeFile = file(releaseKey.getProperty("storeFile"))
                storePassword = releaseKey.getProperty("storePassword")
                keyAlias = releaseKey.getProperty("keyAlias")
                keyPassword = releaseKey.getProperty("keyPassword")
            }
        }
    }

    flavorDimensions += "store"
    productFlavors {
        create("github") {
            dimension = "store"

            val beside = project.hasProperty("testApp")
            if (beside) {
                applicationIdSuffix = ".test"
                manifestPlaceholders["label"] = "ÉTS+ test"
            }
            buildConfigField("boolean", "STORE_BUILD", if (beside) "true" else "false")
            signingConfig = signingConfigs.findByName("githubRelease") ?: signingConfigs.getByName("debug")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("shots", project.findProperty("shots")?.toString() ?: "")
            it.maxParallelForks = 3

            if (project.hasProperty("shots")) it.setForkEvery(1)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(project(":shared"))
    implementation(composeBom)

    implementation("org.maplibre.gl:android-sdk:13.8.1")
    implementation("com.google.android.material:material:1.14.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation(composeBom)
    testImplementation("org.robolectric:robolectric:4.18.1")

    testImplementation("org.jetbrains.kotlinx:kotlinx-datetime:0.9.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    implementation("androidx.glance:glance-appwidget:1.2.0")

    implementation("androidx.webkit:webkit:1.18.0")
}

tasks.withType<Test>().configureEach {
    val live = project.findProperty("chronoLive") != null
    systemProperty("chrono.live", live.toString())
    if (live) testLogging.showStandardStreams = true
}
