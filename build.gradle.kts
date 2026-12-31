plugins {
    id("com.android.application") version "8.11.1" apply false
    id("org.jetbrains.kotlin.android") version "2.2.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.0" apply false
}

// Shared by the phone app (app) and the watch app (watch).
extra["versionCode"] = 6
extra["versionName"] = "2.2.0"

val appName = providers.gradleProperty("appName").orNull?.trim().orEmpty()
require(appName.isNotEmpty()) { "Set appName in gradle.properties" }
// Quoted, with backslashes and quotes escaped, so that Android keeps the text as written.
extra["appNameResource"] = "\"" + appName.replace(Regex("""[\\'"]""")) { "\\" + it.value } + "\""
