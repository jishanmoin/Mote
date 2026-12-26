package com.mote.app.features.monitoring

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mote.app.core.common.formatBytes
import com.mote.app.core.design.BodyText
import com.mote.app.core.design.KeyValueRow
import com.mote.app.core.design.MeterBar
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteScreen
import com.mote.app.core.design.NoteBox
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.design.TitleText
import java.util.Locale

@Composable
fun MonitorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val device = remember { SystemReader.device() }
    val flow = remember { SystemReader.snapshots(context, 2000L) }
    val snapshot by flow.collectAsStateWithLifecycle(initialValue = null)

    MoteScreen(title = "System Monitor", onBack = onBack) {
        MoteCard(Modifier.fillMaxWidth()) {
            TitleText("Device")
            Spacer(Modifier.height(6.dp))
            KeyValueRow("Model", "${device.manufacturer} ${device.model}")
            KeyValueRow("Android", device.androidVersion)
            KeyValueRow("SDK level", device.sdk.toString())
            KeyValueRow("Security patch", device.securityPatch)
        }

        val s = snapshot
        if (s == null) {
            BodyText("Reading system values...", subtle = true)
            return@MoteScreen
        }

        SectionTitle("Memory and storage")
        MoteCard(Modifier.fillMaxWidth()) {
            TitleText("RAM")
            Spacer(Modifier.height(8.dp))
            MeterBar(s.memory.usedFraction)
            Spacer(Modifier.height(8.dp))
            KeyValueRow("Total", if (s.memory.totalBytes > 0) formatBytes(s.memory.totalBytes) else "N/A")
            KeyValueRow("Available", formatBytes(s.memory.availBytes))
            KeyValueRow("Used", formatBytes(s.memory.usedBytes))
            KeyValueRow("Low memory", if (s.memory.lowMemory) "Yes" else "No")
        }
        MoteCard(Modifier.fillMaxWidth()) {
            TitleText("Internal storage")
            Spacer(Modifier.height(8.dp))
            MeterBar(s.storage.usedFraction)
            Spacer(Modifier.height(8.dp))
            KeyValueRow("Total", formatBytes(s.storage.totalBytes))
            KeyValueRow("Used", formatBytes(s.storage.usedBytes))
            KeyValueRow("Free", formatBytes(s.storage.freeBytes))
        }

        SectionTitle("Battery")
        MoteCard(Modifier.fillMaxWidth()) {
            MeterBar(s.battery.percent / 100f)
            Spacer(Modifier.height(8.dp))
            KeyValueRow("Level", "${s.battery.percent}%")
            KeyValueRow("Status", s.battery.status)
            KeyValueRow("Power source", s.battery.plugged)
            KeyValueRow(
                "Temperature",
                s.battery.tempC?.let { String.format(Locale.US, "%.1f \u00B0C", it) } ?: "N/A"
            )
            KeyValueRow("Health", s.battery.health)
        }

        SectionTitle("Processor")
        MoteCard(Modifier.fillMaxWidth()) {
            KeyValueRow("CPU model", s.cpu.model ?: "N/A")
            KeyValueRow("Cores", s.cpu.cores.toString())
            KeyValueRow("Architecture", s.cpu.abi)
            KeyValueRow("Supported ABIs", s.cpu.allAbis)
            KeyValueRow("Max frequency", s.cpu.maxFreqMhz?.let { "$it MHz" } ?: "N/A")
            KeyValueRow("Current frequency", s.cpu.curFreqMhz?.let { "$it MHz" } ?: "N/A")
            KeyValueRow("CPU usage", s.cpuUsagePercent?.let { "$it%" } ?: "N/A")
            KeyValueRow("GPU usage", "N/A")
            Spacer(Modifier.height(6.dp))
            NoteBox(
                "Since Android 8 the system blocks normal apps from reading CPU load and GPU load. " +
                    "Mote shows N/A instead of guessing. Frequencies are shown only when the device exposes them."
            )
        }

        SectionTitle("Network")
        MoteCard(Modifier.fillMaxWidth()) {
            KeyValueRow("Connection", s.network.type)
            KeyValueRow("Internet validated", if (s.network.connected) (if (s.network.validated) "Yes" else "No") else "N/A")
            KeyValueRow("Metered", s.network.metered?.let { if (it) "Yes" else "No" } ?: "N/A")
            KeyValueRow("Link down (estimate)", s.network.downKbps?.let { formatKbps(it) } ?: "N/A")
            KeyValueRow("Link up (estimate)", s.network.upKbps?.let { formatKbps(it) } ?: "N/A")
            KeyValueRow("Received since boot", s.network.rxBytes?.let { formatBytes(it) } ?: "N/A")
            KeyValueRow("Sent since boot", s.network.txBytes?.let { formatBytes(it) } ?: "N/A")
        }
        Column(Modifier.padding(bottom = 4.dp)) {
            BodyText("Values refresh every 2 seconds while this screen is open and stop when you leave the app.", subtle = true)
        }
    }
}

fun formatKbps(kbps: Int): String =
    if (kbps >= 1000) String.format(Locale.US, "%.1f Mbps", kbps / 1000f) else "$kbps Kbps"
