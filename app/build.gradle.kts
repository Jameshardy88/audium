import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val commitCount: Int = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }.standardOutput.asText.get().trim().toInt()
}.getOrDefault(1)

android {
    namespace = "app.homeplay"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.homeplay"
        minSdk = 26
        targetSdk = 35
        // Goes up by one with every saved change, so each build installs as an update
        // (and update checkers such as Obtainium can tell which is newer).
        // (Counting restarted when the code moved to GitHub, so the numbers carry on from 0.5.10.)
        versionCode = 110 + commitCount
        versionName = "0.6.$commitCount"
    }

    // A fixed signing key so each new build installs over the old one on the phone.
    // The key and its password are never in the code: they come from keystore.properties
    // on the build computer, or from GitHub's secret storage when GitHub builds the app.
    val keyProps = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    fun secret(name: String, env: String): String? = keyProps.getProperty(name) ?: System.getenv(env)
    val keyFile = file("homeplay.keystore")
    val canSign = keyFile.exists() && secret("storePassword", "KEYSTORE_PASSWORD") != null
    signingConfigs {
        create("home") {
            if (canSign) {
                storeFile = keyFile
                storePassword = secret("storePassword", "KEYSTORE_PASSWORD")
                keyAlias = secret("keyAlias", "KEY_ALIAS") ?: "homeplay"
                keyPassword = secret("keyPassword", "KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (canSign) signingConfig = signingConfigs.getByName("home")
        }
        debug {
            if (canSign) signingConfig = signingConfigs.getByName("home")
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://repo1.maven.org/maven2")
            it.systemProperty("robolectric.dependency.repo.id", "central")
            it.maxHeapSize = "3g"
            it.maxParallelForks = 3
        }
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
        disable += "UnsafeOptInUsageError"
    }
}

dependencies {
    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
    implementation("androidx.media3:media3-database:$media3")
    implementation("androidx.media3:media3-cast:$media3")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.9.0")
    implementation("com.google.guava:guava:33.3.1-android")
    implementation("androidx.palette:palette-ktx:1.0.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

tasks.register("printVersionName") {
    val name = android.defaultConfig.versionName
    doLast { println(name) }
}
