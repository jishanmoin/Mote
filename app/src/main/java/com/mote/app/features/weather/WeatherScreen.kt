package com.mote.app.features.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mote.app.core.common.toast
import com.mote.app.core.design.BadgeTone
import com.mote.app.core.design.BodyText
import com.mote.app.core.design.KeyValueRow
import com.mote.app.core.design.LocalMoteStyle
import com.mote.app.core.design.MoteButton
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteChip
import com.mote.app.core.design.MoteIcon
import com.mote.app.core.design.MoteScreen
import com.mote.app.core.design.NoteBox
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.design.SwitchRow
import com.mote.app.core.design.TitleText
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.core.preferences.WeatherConfig
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun WeatherScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { MotePrefs.get(context) }
    val scope = rememberCoroutineScope()
    val style = LocalMoteStyle.current
    val config by prefs.weatherConfig.collectAsStateWithLifecycle(initialValue = WeatherConfig())
    val data by prefs.weatherData.collectAsStateWithLifecycle(initialValue = null)

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<GeoResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var searchNote by remember { mutableStateOf<String?>(null) }

    MoteScreen(title = "Weather", onBack = onBack) {
        if (!config.enabled || !config.hasLocation) {
            NoteBox(
                "Weather is not set up. Turn it on and choose a location below. Mote then contacts " +
                    "open-meteo.com for current conditions only. No account, no API key, no tracking. " +
                    "Until then Mote makes no weather network requests and widgets show this setup message.",
                tone = BadgeTone.WARN
            )
        }

        MoteCard(Modifier.fillMaxWidth()) {
            SwitchRow(
                title = "Enable weather",
                subtitle = "Allows internet access for weather requests",
                checked = config.enabled,
                onCheckedChange = { on ->
                    scope.launch {
                        WeatherRepository.applyConfig(context, config.copy(enabled = on))
                        if (on && config.hasLocation) {
                            WeatherRepository.refresh(context)
                        }
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Units",
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                color = style.subtle
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoteChip("Celsius", !config.fahrenheit, {
                    scope.launch { WeatherRepository.applyConfig(context, config.copy(fahrenheit = false)) }
                })
                MoteChip("Fahrenheit", config.fahrenheit, {
                    scope.launch { WeatherRepository.applyConfig(context, config.copy(fahrenheit = true)) }
                })
            }
        }

        SectionTitle("Location")
        MoteCard(Modifier.fillMaxWidth()) {
            if (config.hasLocation) {
                KeyValueRow("Selected", config.place)
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search city") },
                enabled = config.enabled
            )
            Spacer(Modifier.height(8.dp))
            MoteButton(
                text = if (searching) "Searching..." else "Search",
                enabled = config.enabled && !searching && query.trim().length >= 2,
                onClick = {
                    searching = true
                    searchNote = null
                    scope.launch {
                        results = WeatherRepository.search(query)
                        searchNote = if (results.isEmpty()) "No places found, or no internet connection." else null
                        searching = false
                    }
                }
            )
            if (searchNote != null) {
                Spacer(Modifier.height(8.dp))
                BodyText(searchNote ?: "", subtle = true)
            }
            for (r in results) {
                Spacer(Modifier.height(8.dp))
                MoteChip(
                    text = r.label,
                    selected = false,
                    onClick = {
                        scope.launch {
                            WeatherRepository.applyConfig(
                                context,
                                config.copy(enabled = true, place = r.label, lat = r.lat, lon = r.lon)
                            )
                            results = emptyList()
                            query = ""
                            refreshing = true
                            val ok = WeatherRepository.refresh(context)
                            refreshing = false
                            if (!ok) context.toast("Could not load weather. Check your connection.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        SectionTitle("Current conditions")
        MoteCard(Modifier.fillMaxWidth()) {
            val d = data
            if (!config.enabled || !config.hasLocation) {
                BodyText("Nothing to show yet.", subtle = true)
            } else if (d == null) {
                BodyText(if (refreshing) "Loading..." else "No data yet. Tap refresh.", subtle = true)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MoteIcon(WeatherText.icon(d.code), size = 48.dp)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        TitleText(WeatherText.temperature(d.tempC, config.fahrenheit))
                        BodyText(WeatherText.describe(d.code), subtle = true)
                    }
                }
                Spacer(Modifier.height(10.dp))
                KeyValueRow("Feels like", WeatherText.temperature(d.feelsC, config.fahrenheit))
                KeyValueRow("Humidity", "${d.humidity}%")
                KeyValueRow(
                    "Updated",
                    DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(d.updatedAt))
                )
            }
            Spacer(Modifier.height(10.dp))
            MoteButton(
                text = if (refreshing) "Refreshing..." else "Refresh now",
                outlined = true,
                enabled = config.enabled && config.hasLocation && !refreshing,
                onClick = {
                    refreshing = true
                    scope.launch {
                        val ok = WeatherRepository.refresh(context)
                        refreshing = false
                        context.toast(if (ok) "Weather updated" else "Could not load weather")
                    }
                }
            )
        }

        Column(Modifier.padding(bottom = 4.dp)) {
            BodyText(
                "Background refresh runs about every 3 hours, only while weather is enabled and a network connection exists.",
                subtle = true
            )
        }
    }
}
