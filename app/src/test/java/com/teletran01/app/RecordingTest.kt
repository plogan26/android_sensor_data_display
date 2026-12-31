package com.teletran01.app

import com.teletran01.app.recording.RecordableSensor
import com.teletran01.app.recording.RecordingStore
import com.teletran01.app.recording.XlsxWriter
import com.teletran01.app.recording.nextSampleMs
import com.teletran01.app.sensors.Axes
import com.teletran01.app.sensors.AxisHistory
import com.teletran01.app.sensors.BatteryReading
import com.teletran01.app.sensors.BluetoothReading
import com.teletran01.app.sensors.ConnectionTimer
import com.teletran01.app.sensors.HeadingReading
import com.teletran01.app.sensors.LocationReading
import com.teletran01.app.sensors.MotionSensor
import com.teletran01.app.sensors.NetworkReading
import com.teletran01.app.sensors.ProximityReading
import com.teletran01.app.sensors.Readings
import com.teletran01.app.sensors.Tilt
import com.teletran01.app.sensors.WatchReading
import com.teletran01.app.sensors.WatchStatus
import com.teletran01.app.sensors.milliamps
import com.teletran01.app.sensors.tiltFrom
import com.teletran01.app.sensors.withWatchBattery
import com.teletran01.app.shared.WatchMessage
import com.teletran01.app.ui.durationMs
import com.teletran01.app.ui.exportName
import com.teletran01.app.ui.fixed
import com.teletran01.app.ui.headingText
import com.teletran01.app.ui.intervalText
import com.teletran01.app.ui.niceRange
import java.io.File
import java.util.TimeZone
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecordingTest {
    @get:Rule val temp = TemporaryFolder()

    private val all = RecordableSensor.entries.toSet()
    private val start = 1_767_192_060_000 // 2025-12-31 14:41:00 UTC
    private val readings = Readings(
        location = LocationReading(42.3601, -71.0589, 43.5, true, elapsedMs = 0),
        heading = HeadingReading(127.4f, true),
        bluetooth = listOf(
            BluetoothReading("AA", "Sam's <Buds> [L/R]: a very long device name", 80, -61),
            BluetoothReading("BB", "Watch", null, null),
        ),
        tilt = Tilt(12.5f, -3f),
        motion = MotionSensor.entries.associateWith { AxisHistory(listOf(Axes(0f, 0.5f, 9.8f))) },
        light = 320f,
        proximity = ProximityReading(5f, near = false),
        magnetic = Axes(3f, 4f, 0f),
        battery = BatteryReading(80, "On battery", 31.2f, 4.05f, -420),
        thermalLevel = 0,
        watch = WatchReading(
            WatchStatus.CONNECTED, "Watch", WatchMessage(64, false, true, 72, true), elapsedMs = 0,
        ),
        wifi = NetworkReading("Home & Away", -48, 0, true),
        cellular = NetworkReading("Carrier (5G)", -95, 0, false),
    )

    @Before fun zone() = TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))

    private fun entry(file: File, name: String) = ZipFile(file).use { zip ->
        zip.getInputStream(zip.getEntry(name)).reader().readText()
    }

    private fun record(store: RecordingStore, samples: Int, readings: Readings) {
        store.begin(0, null)
        repeat(samples) { i ->
            store.append(start + i * 1000, all.flatMap { it.rows(readings, i * 1000L) })
        }
        store.finish(all)
    }

    @Test fun exportsOneSheetPerSensor() {
        val store = RecordingStore(temp.root.resolve("rec"))
        record(store, 15, readings)
        assertFalse(store.status.value.exported)
        // Kept in build/ so that it can also be opened with other spreadsheet software.
        val file = File("build/sample.xlsx")
        file.outputStream().use(store::export)
        assertTrue(store.status.value.exported)
        val names = Regex("sheet name=\"([^\"]+)\"").findAll(entry(file, "xl/workbook.xml"))
            .map { it.groupValues[1] }.toList()
        assertEquals(
            listOf(
                "Location", "Altitude", "Compass", "Motion - Rotation", "Motion - Accelerometer",
                "Motion - Gyroscope", "Motion - Gravity", "Motion - Linear acceleration", "Light",
                "Proximity", "Magnetic field", "BT Sam's &lt;Buds&gt; -L-R-- a very l",
                "BT Watch", "Wi-Fi", "Cellular", "Sound", "Watch - Battery",
                "Watch - Heart rate", "Battery", "Thermal status",
            ),
            names,
        )
    }

    @Test fun recordingSurvivesRestartAndTruncatedLine() {
        val dir = temp.root.resolve("rec")
        val store = RecordingStore(dir)
        store.begin(0, null)
        store.append(start, RecordableSensor.LOCATION.rows(readings, 0))
        dir.resolve("000.tsv").appendText("17671920") // the process died mid-write
        val reopened = RecordingStore(dir)
        assertTrue(reopened.status.value.hasData)
        assertFalse(reopened.status.value.active)
        val file = temp.newFile()
        file.outputStream().use(reopened::export)
        val sheet = entry(file, "xl/worksheets/sheet1.xml")
        assertEquals(2, Regex("<row ").findAll(sheet).count())
    }

    @Test fun pitchAndRollAreRecordedOnlyUnderMotion() {
        val sheets = all.flatMap { it.rows(readings, 0) }
            .filter { row -> row.headers.any { "Pitch" in it || "Roll" in it } }.map { it.title }
        assertEquals(listOf("Motion - Rotation"), sheets)
    }

    @Test fun tilt() {
        // Rows are east, north and up, as seen by the phone's x, y and z axes.
        fun up(x: Float, y: Float, z: Float) = tiltFrom(floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, x, y, z))
        assertEquals(0f, up(0f, 0f, 1f).pitch, 0f)
        assertEquals(90f, up(0f, 1f, 0f).pitch, 0.01f) // upright
        assertEquals(0f, up(0f, 1f, 0f).roll, 0.01f)
        assertEquals(90f, up(-1f, 0f, 0f).roll, 0.01f) // on its right side
        assertEquals(30f, up(0f, 0.5f, 0.866f).pitch, 0.01f)
    }

    @Test fun batteryCurrentUnits() {
        assertEquals(-420, milliamps(-420_000)) // as Android specifies
        assertEquals(-420, milliamps(-420)) // as many Samsung phones report
        assertNull(milliamps(Int.MIN_VALUE))
    }

    @Test fun watchMessages() {
        for (message in listOf(WatchMessage(), WatchMessage(64, true, true, 72, false))) {
            assertEquals(message, WatchMessage.decode(message.encode()))
        }
        // Damaged values, and fields from some later version, are dropped.
        val odd = "battery=900;heart=x;new=1;;measuring=true".toByteArray()
        assertEquals(WatchMessage(measuring = true), WatchMessage.decode(odd))
        assertEquals(WatchMessage(), WatchMessage.decode(ByteArray(0)))
    }

    @Test fun oldWatchReadingsAreBlank() {
        val heart = { ms: Long -> RecordableSensor.HEART_RATE.rows(readings, ms)[0].values }
        assertEquals(listOf(72, "Yes"), heart(10_000))
        assertEquals(listOf(null, null), heart(20_000))
        val battery = { ms: Long -> RecordableSensor.WATCH_BATTERY.rows(readings, ms)[0].values }
        assertEquals(listOf(64, "No"), battery(70_000))
        assertEquals(listOf(null, null), battery(80_000))
    }

    @Test fun watchBatteryFillsInTheBluetoothList() {
        val filled = readings.bluetooth.withWatchBattery(readings.watch)
        assertEquals(listOf(80, 64), filled.map { it.batteryPercent })
    }

    @Test fun staleFixIsBlank() {
        assertEquals(listOf(null, null), RecordableSensor.LOCATION.rows(readings, 60_000)[0].values)
    }

    @Test fun bluetoothWithNoDevicesStillGetsASheet() {
        val store = RecordingStore(temp.root.resolve("rec"))
        store.begin(0, null)
        store.append(start, RecordableSensor.BLUETOOTH.rows(Readings(), 0))
        store.finish(setOf(RecordableSensor.BLUETOOTH))
        assertTrue(store.status.value.hasData)
    }

    @Test fun fullSheetContinuesOnAnother() {
        val file = temp.newFile()
        XlsxWriter(file.outputStream(), maxRows = 3).use { xlsx ->
            xlsx.beginSheet("Altitude", listOf("Date/time", "m"))
            repeat(5) { xlsx.row(start, listOf(it), TimeZone.getDefault()) }
        }
        assertTrue(entry(file, "xl/workbook.xml").contains("Altitude (3)"))
    }

    @Test fun connectionTimer() {
        val timer = ConnectionTimer()
        assertEquals(100L to false, timer.update("a", 100)) // already up when we first looked
        assertNull(timer.update(null, 200))
        assertEquals(300L to true, timer.update("a", 300))
        assertEquals(300L to true, timer.update("a", 900))
    }

    @Test fun exportNameUsesAppName() {
        val time = java.time.LocalDateTime.of(2026, 12, 31, 15, 41)
        assertEquals("Teletran_01_2026-12-31_154100.xlsx", exportName("Teletran_01", time))
        assertEquals("A-B- Sam's_2026-12-31_154100.xlsx", exportName("A/B: Sam's", time))
    }

    @Test fun samplesKeepToFixedTimesAndSkipMissedOnes() {
        assertEquals(1_600_000, nextSampleMs(1_000_000, 600_000, 1_000_020))
        assertEquals(1_600_000, nextSampleMs(1_000_000, 600_000, 1_599_999))
        assertEquals(2_200_000, nextSampleMs(1_000_000, 600_000, 1_600_000))
        assertEquals(1_009_000, nextSampleMs(1_000_000, 1_000, 1_008_300)) // stalled for 8 s
    }

    @Test fun formatting() {
        assertEquals("0", fixed(-0.3f, 0))
        assertEquals("-1.5", fixed(-1.46f, 1))
        assertEquals(listOf(2, 2, 10, 20, 500), listOf(0f, 1.9f, 9.8f, 10.1f, 480f).map(::niceRange))
        assertEquals("Records every 1 s", intervalText(1))
        assertEquals("Records every 10 min", intervalText(600))
        assertEquals("Records every 1 h 1 min 5 s", intervalText(3665))
        assertEquals("0° N\ntrue", headingText(HeadingReading(359.7f, true)))
        assertEquals(5_405_000, durationMs("1", "30", "5"))
        assertEquals(0, durationMs("", "", ""))
    }
}
