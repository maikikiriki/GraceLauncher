package com.galaxyrio.gracelauncher.ui.settings

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.VistaHealthSample
import com.galaxyrio.gracelauncher.data.captureVistaHealth
import com.galaxyrio.gracelauncher.data.vistaCpuPercent
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun VistaHealthEntry() {
    var open by remember { mutableStateOf(false) }
    SettingsActionItem(stringResource(R.string.vista_health_title),
        stringResource(R.string.vista_health_summary), 0, 1, "vista_health_open") { open = true }
    if (open) VistaHealthDialog { open = false }
}

@Composable
private fun VistaHealthDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf<VistaHealthSample?>(null) }
    var previous by remember { mutableStateOf<VistaHealthSample?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val unknown = stringResource(R.string.vista_health_unknown)
    fun capture() {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try {
                val sample = context.captureVistaHealth()
                previous = current
                current = sample
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally { busy = false }
        }
    }
    LaunchedEffect(Unit) { capture() }
    val sample = current
    val cpu = if (sample != null) previous?.let { vistaCpuPercent(it, sample) } else null
    val rows = if (sample == null) emptyList() else listOf(
        stringResource(R.string.vista_health_battery) to (sample.batteryPercent?.let { "$it%" } ?: unknown),
        stringResource(R.string.vista_health_temperature) to (sample.batteryTemperatureTenthsC?.let {
            String.format(Locale.getDefault(), "%.1f °C", it / 10.0) } ?: unknown),
        stringResource(R.string.vista_health_charging) to when (sample.batteryCharging) {
            true -> stringResource(R.string.vista_health_yes)
            false -> stringResource(R.string.vista_health_no)
            null -> unknown
        },
        stringResource(R.string.vista_health_system_saver) to stringResource(
            if (sample.systemPowerSave) R.string.vista_health_yes else R.string.vista_health_no),
        stringResource(R.string.vista_health_thermal) to when (sample.thermalStatus) {
            0 -> stringResource(R.string.vista_health_thermal_none)
            1 -> stringResource(R.string.vista_health_thermal_light)
            2 -> stringResource(R.string.vista_health_thermal_moderate)
            3 -> stringResource(R.string.vista_health_thermal_severe)
            4 -> stringResource(R.string.vista_health_thermal_critical)
            5 -> stringResource(R.string.vista_health_thermal_emergency)
            6 -> stringResource(R.string.vista_health_thermal_shutdown)
            else -> unknown
        },
        stringResource(R.string.vista_health_pss) to (sample.processPssKiB?.let {
            String.format(Locale.getDefault(), "%.1f MiB", it / 1024.0) } ?: unknown),
        stringResource(R.string.vista_health_heap) to String.format(Locale.getDefault(), "%.1f MiB",
            sample.heapUsedBytes / 1048576.0),
        stringResource(R.string.vista_health_cpu_total) to String.format(Locale.getDefault(), "%.2f s",
            sample.processCpuMs / 1000.0),
        stringResource(R.string.vista_health_cpu_delta) to (cpu?.let {
            String.format(Locale.getDefault(), "%.1f%%", it) } ?: unknown)
    )
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.vista_health_title)) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.vista_health_explanation),
                    style = MaterialTheme.typography.bodySmall)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (failed) Text(stringResource(R.string.vista_health_error),
                    color = MaterialTheme.colorScheme.error)
                rows.forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(value, style = MaterialTheme.typography.labelLarge)
                    }
                }
                OutlinedButton(onClick = ::capture, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("vista_health_capture")) {
                    Text(stringResource(R.string.vista_health_capture))
                }
                OutlinedButton(onClick = {
                    val report = "Vista Health\n" + rows.joinToString("\n") { (label, value) -> "$label: $value" }
                    val share = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, report)
                    runCatching { context.startActivity(Intent.createChooser(share, null)) }
                }, enabled = sample != null && !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.vista_health_share))
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.settings_cancel)) } },
    )
}
