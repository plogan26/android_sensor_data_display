package com.teletran01.app.shared

/** Compiled into both the phone and the watch app, which must agree on everything here. */
object WatchLink {
    /** Declared by the watch app in wear.xml, so the phone can tell whether it is installed. */
    const val CAPABILITY = "teletran_watch"

    /** Phone to watch: send your readings, and keep sending for [REQUEST_LASTS_MS]. */
    const val REQUEST = "/teletran/request"

    /** Watch to phone, carrying a [WatchMessage]. */
    const val READING = "/teletran/reading"

    const val REQUEST_EVERY_MS = 30_000L

    /** Longer than two requests, so that one lost message does not interrupt anything. */
    const val REQUEST_LASTS_MS = 75_000L
}

data class WatchMessage(
    val batteryPercent: Int? = null,
    val charging: Boolean? = null,
    /** True while the user has heart rate turned on in the watch app. */
    val measuring: Boolean = false,
    /** Beats per minute, or null without a good reading. */
    val heartRate: Int? = null,
    /** Null if unknown. */
    val onWrist: Boolean? = null,
) {
    /** For example "battery=80;charging=false;measuring=true;heart=72". Unknown values are left out. */
    fun encode(): ByteArray = listOf(
        "battery" to batteryPercent, "charging" to charging, "measuring" to measuring,
        "heart" to heartRate, "wrist" to onWrist,
    ).filter { it.second != null }.joinToString(";") { (key, value) -> "$key=$value" }.toByteArray()

    companion object {
        /** Ignores anything it does not recognize, so that mismatched versions still work. */
        fun decode(bytes: ByteArray): WatchMessage {
            val fields = bytes.decodeToString().split(';')
                .associate { it.substringBefore('=') to it.substringAfter('=', "") }
            return WatchMessage(
                batteryPercent = fields["battery"]?.toIntOrNull()?.takeIf { it in 0..100 },
                charging = fields["charging"]?.toBooleanStrictOrNull(),
                measuring = fields["measuring"].toBoolean(),
                heartRate = fields["heart"]?.toIntOrNull()?.takeIf { it in 1..300 },
                onWrist = fields["wrist"]?.toBooleanStrictOrNull(),
            )
        }
    }
}
