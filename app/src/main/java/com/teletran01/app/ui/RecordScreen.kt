package com.teletran01.app.ui

import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.RECORD_AUDIO
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teletran01.app.R
import com.teletran01.app.TeletranApp
import com.teletran01.app.recording.RecordableSensor
import com.teletran01.app.recording.RecordingService
import com.teletran01.app.recording.RecordingStatus
import com.teletran01.app.sensors.has
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope

private const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

@Composable
fun RecordScreen(app: TeletranApp) {
    val context = LocalContext.current
    val scope = LocalLifecycleOwner.current.lifecycleScope // outlives a switch to another tab
    val status by app.recordings.status.collectAsStateWithLifecycle()

    val available = RecordableSensor.entries.filter { it.group != "Watch" || app.acceptWatchData }
    var ticked by rememberSaveable { mutableStateOf(RecordableSensor.entries.toList()) }
    val chosen = ticked.filter { it in available }
    var interval by rememberSaveable { mutableStateOf("1") }
    var timed by rememberSaveable { mutableStateOf(false) }
    var hours by rememberSaveable { mutableStateOf("0") }
    var minutes by rememberSaveable { mutableStateOf("10") }
    var seconds by rememberSaveable { mutableStateOf("0") }
    var confirmReplace by rememberSaveable { mutableStateOf(false) }
    var exportMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }

    val durationMs = durationMs(hours, minutes, seconds)
    val intervalSeconds = interval.toLongOrNull() ?: 0

    fun start() {
        exportMessage = null
        RecordingService.start(context, chosen.toSet(), intervalSeconds * 1000, durationMs.takeIf { timed })
    }
    // Recording goes ahead whatever the answer. Without these permissions there is no notification,
    // and the sound worksheet has blank values.
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { start() }
    fun startAskingFirst() {
        val missing = listOfNotNull(
            POST_NOTIFICATIONS, RECORD_AUDIO.takeIf { RecordableSensor.SOUND in chosen },
        ).filterNot(context::has)
        if (missing.isEmpty()) start() else ask.launch(missing.toTypedArray())
    }

    val saveAs = rememberLauncherForActivityResult(CreateDocument(XLSX)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        exporting = true
        exportMessage = "Exporting…"
        scope.launch {
            exportMessage = try {
                withContext(Dispatchers.IO) {
                    val out = checkNotNull(app.contentResolver.openOutputStream(uri, "wt"))
                    out.use(app.recordings::export)
                }
                "Excel file saved"
            } catch (e: Exception) { // storage apps can throw almost anything
                "Export failed: ${e.message}"
            }
            exporting = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Panel {
                Text("Time between samples:", style = TitleStyle)
                Row(
                    Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NumberBox(
                        interval, "Seconds between samples", "seconds", !status.active,
                        maxDigits = 5,
                    ) { interval = it }
                }
                Text(
                    intervalText(intervalSeconds), Modifier.padding(start = 12.dp),
                    style = BodyStyle,
                )
            }
            Panel {
                Text("Duration:", style = TitleStyle)
                DurationOption("Until I stop", !timed, !status.active) { timed = false }
                DurationOption("Set a time", timed, !status.active) { timed = true }
                if (timed) {
                    Row(
                        Modifier.padding(start = 48.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NumberBox(hours, "Hours", "h", !status.active) { hours = it }
                        NumberBox(minutes, "Minutes", "m", !status.active) { minutes = it }
                        NumberBox(seconds, "Seconds", "s", !status.active) { seconds = it }
                    }
                }
            }
            Panel {
                Text("Sensors to record:", style = TitleStyle)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BoxButton(
                        "Select all", { ticked = available },
                        Modifier.weight(1f), enabled = !status.active,
                    )
                    BoxButton(
                        "Clear all", { ticked = emptyList() }, Modifier.weight(1f),
                        enabled = !status.active,
                    )
                }
                available.groupBy { it.group }.forEach { (group, sensors) ->
                    Text(group, Modifier.padding(top = 4.dp), style = BodyStyle)
                    sensors.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth()) {
                            pair.forEach { sensor ->
                                SensorBox(
                                    sensor, sensor in chosen, !status.active, Modifier.weight(1f),
                                ) { on -> ticked = if (on) ticked + sensor else ticked - sensor }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Panel {
            StatusText(status, exportMessage)
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (status.active) {
                    BoxButton(
                        "Stop", { RecordingService.stop(context) }, Modifier.weight(1f),
                        color = Accent,
                    )
                } else {
                    BoxButton(
                        "Start recording",
                        {
                            if (status.hasData && !status.exported) confirmReplace = true
                            else startAskingFirst()
                        },
                        Modifier.weight(1f),
                        enabled = chosen.isNotEmpty() && intervalSeconds > 0 &&
                            (!timed || durationMs > 0) && !exporting,
                    )
                }
                BoxButton(
                    "Export to Excel", { saveAs.launch(exportName(context.getString(R.string.app_name))) },
                    Modifier.weight(1f),
                    enabled = !status.active && status.hasData && !exporting,
                )
            }
        }
    }

    if (confirmReplace) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text("Replace the last recording?") },
            text = { Text("It hasn't been exported, and starting a new one deletes it.") },
            confirmButton = {
                TextButton({
                    confirmReplace = false
                    startAskingFirst()
                }) { Text("Replace") }
            },
            dismissButton = { TextButton({ confirmReplace = false }) { Text("Keep it") } },
        )
    }
}

fun durationMs(hours: String, minutes: String, seconds: String): Long {
    fun n(text: String) = text.toLongOrNull() ?: 0
    return ((n(hours) * 60 + n(minutes)) * 60 + n(seconds)) * 1000
}

/** For example "Records every 10 min" for 600. */
fun intervalText(seconds: Long): String {
    if (seconds <= 0) return "Enter 1 or more"
    val parts = listOf(seconds / 3600 to "h", seconds / 60 % 60 to "min", seconds % 60 to "s")
    return "Records every " +
        parts.filter { it.first > 0 }.joinToString(" ") { (n, unit) -> "$n $unit" }
}

/** For example Teletran_01_2026-12-31_154100.xlsx, without characters that file names cannot hold. */
fun exportName(appName: String, time: LocalDateTime = LocalDateTime.now()): String {
    val safe = appName.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "-")
    return "${safe}_${time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss"))}.xlsx"
}

@Composable
private fun StatusText(status: RecordingStatus, exportMessage: String?) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(status.active) {
        while (status.active) {
            now = SystemClock.elapsedRealtime()
            delay(250)
        }
    }
    val text = when {
        status.active -> {
            val elapsed = formatDuration((now - status.startedMs).coerceAtLeast(0))
            val total = status.durationMs?.let { " of ${formatDuration(it)}" }.orEmpty()
            "Recording $elapsed$total, samples: ${status.samples}"
        }
        exportMessage != null -> exportMessage
        status.error != null -> status.error
        status.hasData && !status.exported -> "Recording ready to export"
        else -> "Ready"
    }
    Text(text, style = HeadingStyle.copy(color = if (status.active) Accent else ValueColor))
}

@Composable
private fun SensorBox(
    sensor: RecordableSensor,
    checked: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier.heightIn(min = 48.dp).toggleable(checked, enabled, Role.Checkbox, onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked, null, Modifier.padding(horizontal = 8.dp), enabled,
            CheckboxDefaults.colors(uncheckedColor = Line, checkmarkColor = Color.Black),
        )
        Text(sensor.label, style = BodyStyle.copy(color = ValueColor))
    }
}

@Composable
private fun DurationOption(
    text: String, selected: Boolean, enabled: Boolean, onSelect: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected, enabled, Role.RadioButton, onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, null, Modifier.padding(horizontal = 12.dp), enabled)
        Text(text, style = HeadingStyle.copy(color = ValueColor))
    }
}

@Composable
private fun NumberBox(
    value: String,
    name: String,
    unit: String,
    enabled: Boolean,
    maxDigits: Int = 3,
    onChange: (String) -> Unit,
) {
    BasicTextField(
        value,
        { text -> if (text.length <= maxDigits && text.all { it in '0'..'9' }) onChange(text) },
        Modifier.width((20 + 12 * maxDigits).dp).border(2.dp, Line).padding(vertical = 10.dp)
            .semantics { contentDescription = name },
        enabled = enabled,
        textStyle = HeadingStyle.copy(color = ValueColor, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        cursorBrush = SolidColor(ValueColor),
    )
    Text(unit, Modifier.padding(end = 6.dp), style = HeadingStyle)
}
