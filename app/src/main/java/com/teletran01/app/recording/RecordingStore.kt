package com.teletran01.app.recording

import java.io.File
import java.io.OutputStream
import java.io.Writer
import java.util.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class RecordingStatus(
    val active: Boolean = false,
    /** SystemClock.elapsedRealtime() at the start. */
    val startedMs: Long = 0,
    /** Null records until stopped. */
    val durationMs: Long? = null,
    val samples: Int = 0,
    val hasData: Boolean = false,
    val exported: Boolean = false,
    val error: String? = null,
)

/**
 * Holds the latest recording as one text file per worksheet, written as samples arrive so that a
 * crash or a flat battery loses at most the last sample. Each file is a title line, a header line,
 * then rows of "epoch millis, values", tab separated. Values are prefixed n (number) or s (text).
 */
class RecordingStore(private val dir: File) {
    private val exportedMarker = File(dir, "exported")
    private val writers = linkedMapOf<String, Writer>()
    private val state = MutableStateFlow(
        RecordingStatus(hasData = sheetFiles().isNotEmpty(), exported = exportedMarker.exists()),
    )
    val status = state.asStateFlow()

    /** Replaces the previous recording. */
    @Synchronized
    fun begin(startedMs: Long, durationMs: Long?) {
        closeWriters()
        dir.deleteRecursively()
        check(dir.mkdirs()) { "Cannot create $dir" }
        state.value = RecordingStatus(active = true, startedMs = startedMs, durationMs = durationMs)
    }

    @Synchronized
    fun append(epochMs: Long, rows: List<SheetRow>) {
        if (!state.value.active) return
        for (row in rows) {
            val writer = writers.getOrPut(row.key) { openSheet(row.title, row.headers) }
            writer.write("$epochMs\t${row.values.joinToString("\t", transform = ::encode)}\n")
            writer.flush()
        }
        state.update { it.copy(samples = it.samples + 1, hasData = writers.isNotEmpty()) }
    }

    /** [sensors] is what was asked for, so that one which never reported still gets a sheet. */
    @Synchronized
    fun finish(sensors: Set<RecordableSensor>, error: String? = null) {
        if (!state.value.active) return
        val silentBluetooth = RecordableSensor.BLUETOOTH in sensors &&
            writers.keys.none { it.startsWith(RecordableSensor.BLUETOOTH.name) }
        var failure = error
        try {
            if (silentBluetooth && error == null) {
                writers["none"] = openSheet("Bluetooth", listOf("No devices were connected"))
            }
            closeWriters()
        } catch (e: java.io.IOException) {
            failure = failure ?: e.message
        }
        state.update {
            it.copy(active = false, hasData = sheetFiles().isNotEmpty(), error = failure)
        }
    }

    fun export(out: OutputStream) {
        check(!state.value.active) { "Stop recording before exporting" }
        XlsxWriter(out).use { xlsx -> sheetFiles().forEach { copySheet(it, xlsx) } }
        exportedMarker.createNewFile()
        state.update { it.copy(exported = true) }
    }

    private fun copySheet(file: File, xlsx: XlsxWriter) = file.bufferedReader().use { reader ->
        val title = reader.readLine() ?: return
        val headers = reader.readLine()?.split('\t') ?: return
        xlsx.beginSheet(title, listOf("Date/time") + headers)
        reader.lineSequence().forEach { line ->
            val cells = line.split('\t')
            // A line cut short by a crash has the wrong number of cells.
            if (cells.size == headers.size + 1) {
                cells[0].toLongOrNull()?.let { epochMs ->
                    xlsx.row(epochMs, cells.drop(1).map(::decode), TimeZone.getDefault())
                }
            }
        }
    }

    private fun openSheet(title: String, headers: List<String>): Writer {
        val file = File(dir, "%03d.tsv".format(writers.size))
        return file.bufferedWriter().apply {
            write("${clean(title)}\n${headers.joinToString("\t", transform = ::clean)}\n")
        }
    }

    private fun closeWriters() {
        val open = writers.values.toList()
        writers.clear()
        open.forEach(Writer::close)
    }

    private fun sheetFiles() =
        dir.listFiles { file -> file.extension == "tsv" }.orEmpty().sortedBy { it.name }

    private fun encode(value: Any?) = when (value) {
        null -> ""
        is Number -> "n$value"
        else -> "s${clean(value.toString())}"
    }

    private fun decode(cell: String): Any? = when (cell.firstOrNull()) {
        'n' -> cell.drop(1).toBigDecimalOrNull()
        's' -> cell.drop(1)
        else -> null
    }

    private fun clean(text: String) = text.replace(Regex("\\p{Cntrl}"), " ")
}
