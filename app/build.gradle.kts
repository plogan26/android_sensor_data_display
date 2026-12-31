plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appName = providers.gradleProperty("appName").orNull?.trim().orEmpty()
require(appName.isNotEmpty()) { "Set appName in gradle.properties" }

android {
    namespace = "com.teletran01.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.teletran01.app"
        minSdk = 33 // Android 13, which the S23 Ultra launched with
        targetSdk = 35
        versionCode = 2
        versionName = "1.2.0"
        // Quoted, with backslashes and quotes escaped, so that Android keeps the text as written.
        val escaped = appName.replace(Regex("""[\\'"]""")) { "\\" + it.value }
        resValue("string", "app_name", "\"$escaped\"")
    }
    signingConfigs.getByName("debug") {
        // Optional and not in git: copy your own key here on each computer you build with, so that
        // every build can update an installed copy. Without it, Android's default debug key is used.
        file("debug.keystore").takeIf { it.exists() }?.let { storeFile = it }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation(platform("androidx.compose:compose-bom:2025.06.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
