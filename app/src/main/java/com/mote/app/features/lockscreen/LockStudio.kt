package com.mote.app.features.lockscreen

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mote.app.core.common.safely
import com.mote.app.core.common.toast
import com.mote.app.core.common.toastLong
import com.mote.app.core.design.BadgeTone
import com.mote.app.core.design.BodyText
import com.mote.app.core.design.ChipRow
import com.mote.app.core.design.ColorSwatches
import com.mote.app.core.design.DotMatrixText
import com.mote.app.core.design.LocalMoteStyle
import com.mote.app.core.design.MoteBadge
import com.mote.app.core.design.MoteButton
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteChip
import com.mote.app.core.design.MoteScreen
import com.mote.app.core.design.NoteBox
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.design.SliderRow
import com.mote.app.core.design.SwitchRow
import com.mote.app.core.design.TitleText
import com.mote.app.core.preferences.ApplyTarget
import com.mote.app.core.preferences.ClockStyle
import com.mote.app.core.preferences.LockStudioConfig
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.core.preferences.WeatherConfig
import com.mote.app.features.monitoring.SystemReader
import com.mote.app.features.wallpaper.ApplyResult
import com.mote.app.features.wallpaper.BitmapLoader
import com.mote.app.features.wallpaper.WallpaperApplier
import com.mote.app.features.weather.WeatherText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object LockFonts {
    val options: List<Pair<String, String>> = listOf(
        "default" to "Default",
        "serif" to "Serif",
        "mono" to "Mono",
        "cursive" to "Script",
        "condensed" to "Condensed",
        "custom" to "Custom file"
    )

    fun family(key: String, customPath: String): FontFamily = when (key) {
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        "cursive" -> FontFamily.Cursive
        "condensed" -> FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
        "custom" -> loadCustom(customPath) ?: FontFamily.SansSerif
        else -> FontFamily.SansSerif
    }

    private fun loadCustom(path: String): FontFamily? = safely<FontFamily?>(null) {
        if (path.isBlank()) return@safely null
        val file = File(path)
        if (!file.exists()) return@safely null
        val tf = Typeface.Builder(file).build() ?: return@safely null
        FontFamily(tf)
    }

    /** Copies a user-picked .ttf/.otf into app storage and checks that Android can load it. */
    fun importFont(context: Context, uri: Uri): String? = safely<String?>(null) {
        val target = File(context.filesDir, "custom_font.ttf")
        val input = context.contentResolver.openInputStream(uri) ?: return@safely null
        input.use { src -> target.outputStream().use { out -> src.copyTo(out) } }
        if (Typeface.Builder(target).build() == null) {
            target.delete()
            null
        } else {
            target.path
        }
    }
}

private fun timeParts(now: LocalDateTime, is24: Boolean): Pair<String, String> {
    val hour = if (is24) now.hour else (if (now.hour % 12 == 0) 12 else now.hour % 12)
    val hh = if (is24) String.format(Locale.US, "%02d", hour) else hour.toString()
    return hh to String.format(Locale.US, "%02d", now.minute)
}

/** The clock, date and info line as drawn in the preview. Pure UI; nothing here touches the system lock screen. */
@Composable
fun LockClockBlock(
    cfg: LockStudioConfig,
    scale: Float,
    color: Color,
    family: FontFamily,
    now: LocalDateTime,
    is24: Boolean,
    infoLine: String?
) {
    val (hh, mm) = timeParts(now, is24)
    val size = (cfg.sizeSp * scale)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        when (cfg.clockStyle) {
            ClockStyle.BOLD -> Text("$hh:$mm", color = color, fontSize = size.sp, fontWeight = FontWeight.Bold, fontFamily = family)
            ClockStyle.STACKED -> {
                Text(hh, color = color, fontSize = size.sp, fontWeight = FontWeight.Bold, fontFamily = family, lineHeight = (size * 0.9f).sp)
                Text(mm, color = color, fontSize = size.sp, fontWeight = FontWeight.Bold, fontFamily = family, lineHeight = (size * 0.9f).sp)
            }
            ClockStyle.DOT_MATRIX -> DotMatrixText("$hh:$mm", color = color, dot = (size / 10f).dp)
            ClockStyle.THIN -> Text("$hh:$mm", color = color, fontSize = size.sp, fontWeight = FontWeight.ExtraLight, fontFamily = family, letterSpacing = (-1).sp)
            ClockStyle.MONO -> Text(
                "$hh:$mm", color = color, fontSize = (size * 0.9f).sp, fontWeight = FontWeight.SemiBold,
                fontFamily = if (cfg.fontKey == "default") FontFamily.Monospace else family, letterSpacing = 2.sp
            )
        }
        if (cfg.showDate) {
            Text(
                now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())),
                color = color, fontSize = (16f * scale).coerceAtLeast(9f).sp, fontFamily = family, textAlign = TextAlign.Center
            )
        }
        if (infoLine != null) {
            Text(
                infoLine,
                color = color.copy(alpha = 0.85f), fontSize = (13f * scale).coerceAtLeast(8f).sp, fontFamily = family, textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun LockPreview(
    cfg: LockStudioConfig,
    wallpaper: ImageBitmap?,
    family: FontFamily,
    now: LocalDateTime,
    is24: Boolean,
    infoLine: String?,
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val color = if (cfg.colorArgb != 0) Color(cfg.colorArgb) else if (cfg.darkLayout) Color.White else Color(0xFF111111)
    val moveState = rememberUpdatedState(onMove)
    BoxWithConstraints(
        modifier
            .aspectRatio(9f / 19.5f)
            .clip(RoundedCornerShape(30.dp))
            .border(2.dp, LocalMoteStyle.current.outline, RoundedCornerShape(30.dp))
            .background(Color.Black)
    ) {
        val scale = maxWidth.value / 360f
        if (wallpaper != null) {
            Image(wallpaper, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        if (cfg.darkLayout) listOf(Color(0xFF16213E), Color(0xFF0F0F1A)) else listOf(Color(0xFFDDE8FF), Color(0xFFF5E8FF))
                    )
                )
            )
        }
        // Light layouts lighten the wallpaper, dark layouts dim it, so the text stays readable.
        Box(Modifier.fillMaxSize().background(if (cfg.darkLayout) Color.Black.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.30f)))

        Layout(
            content = { LockClockBlock(cfg, scale, color, family, now, is24, infoLine) },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        moveState.value(drag.x / size.width, drag.y / size.height)
                    }
                }
        ) { measurables, constraints ->
            val placeable = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(constraints.maxWidth, constraints.maxHeight) {
                val x = (cfg.posX * constraints.maxWidth - placeable.width / 2f).toInt()
                val y = (cfg.posY * constraints.maxHeight - placeable.height / 2f).toInt()
                placeable.place(x, y)
            }
        }

        // Simulated lock-screen furniture, clearly marked as such.
        Column(
            Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MoteBadge("Preview only", BadgeTone.WARN)
            Text("swipe up to unlock (simulated)", color = color.copy(alpha = 0.7f), fontSize = (11f * scale).coerceAtLeast(8f).sp)
        }
    }
}

@Composable
fun LockScreenScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { MotePrefs.get(context) }
    val loaded by produceState<LockStudioConfig?>(null) { value = prefs.lockConfig.first() }
    val initial = loaded
    if (initial == null) {
        MoteScreen(title = "Lock Screen Studio", onBack = onBack) {
            BodyText("Loading...", subtle = true)
        }
        return
    }
    LockStudioContent(initial, onBack)
}

@Composable
private fun LockStudioContent(initial: LockStudioConfig, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { MotePrefs.get(context) }
    val scope = rememberCoroutineScope()

    var cfg by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(cfg) {
        delay(400)
        prefs.setLockConfig(cfg)
    }

    val customPath by prefs.customFontPath.collectAsStateWithLifecycle(initialValue = "")
    val family = remember(cfg.fontKey, customPath) { LockFonts.family(cfg.fontKey, customPath) }
    val is24 = remember { DateFormat.is24HourFormat(context) }

    val clockFlow = remember { flow { while (true) { emit(LocalDateTime.now()); delay(15_000L) } } }
    val now by clockFlow.collectAsStateWithLifecycle(initialValue = LocalDateTime.now())
    val batteryFlow = remember { flow { while (true) { emit(SystemReader.battery(context).percent); delay(30_000L) } } }
    val battery by batteryFlow.collectAsStateWithLifecycle(initialValue = SystemReader.battery(context).percent)

    val weatherCfg by prefs.weatherConfig.collectAsStateWithLifecycle(initialValue = WeatherConfig())
    val weatherData by prefs.weatherData.collectAsStateWithLifecycle(initialValue = null)

    val wallpaper by produceState<ImageBitmap?>(null, cfg.wallpaperUri) {
        value = if (cfg.wallpaperUri.isBlank()) null else withContext(Dispatchers.IO) {
            BitmapLoader.decode(context, Uri.parse(cfg.wallpaperUri), 720, 1560)?.asImageBitmap()
        }
    }

    val infoLine: String? = run {
        val parts = ArrayList<String>()
        if (cfg.showWeather) {
            val d = weatherData
            if (!weatherCfg.enabled || d == null) {
                parts.add("Weather: not set up")
            } else {
                parts.add("${WeatherText.temperature(d.tempC, weatherCfg.fahrenheit)} ${WeatherText.describe(d.code)}")
            }
        }
        if (cfg.showBattery) parts.add("Battery $battery%")
        if (parts.isEmpty()) null else parts.joinToString("   |   ")
    }

    val pickWallpaper = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            safely(Unit) {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            cfg = cfg.copy(wallpaperUri = uri.toString())
        }
    }
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) { LockFonts.importFont(context, uri) }
                if (path == null) {
                    context.toastLong("That file is not a usable font. Pick a .ttf or .otf file.")
                } else {
                    prefs.setCustomFontPath(path)
                    cfg = cfg.copy(fontKey = "custom")
                    context.toast("Font loaded")
                }
            }
        }
    }

    fun applyWallpaper(target: ApplyTarget) {
        if (cfg.wallpaperUri.isBlank()) return
        busy = true
        scope.launch {
            val result = WallpaperApplier.applyStatic(context, Uri.parse(cfg.wallpaperUri), target)
            busy = false
            when (result) {
                is ApplyResult.Success -> context.toast("Wallpaper applied (${target.label.lowercase()})")
                is ApplyResult.Failure -> context.toastLong(result.message)
            }
        }
    }

    MoteScreen(title = "Lock Screen Studio", onBack = onBack) {
        NoteBox(
            "Android does not let normal apps replace the secure lock screen, and Mote never touches your PIN, " +
                "password, fingerprint or face unlock. What Mote can really do is set the lock-screen WALLPAPER. " +
                "The clock, date, weather and battery below are a design PREVIEW only.",
            tone = BadgeTone.WARN
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            LockPreview(
                cfg = cfg,
                wallpaper = wallpaper,
                family = family,
                now = now,
                is24 = is24,
                infoLine = infoLine,
                onMove = { dx, dy ->
                    cfg = cfg.copy(
                        posX = (cfg.posX + dx).coerceIn(0.08f, 0.92f),
                        posY = (cfg.posY + dy).coerceIn(0.06f, 0.94f)
                    )
                },
                modifier = Modifier.fillMaxWidth(0.62f)
            )
        }
        BodyText("Drag inside the preview to position the clock.", subtle = true)

        SectionTitle("Applied to the system")
        MoteCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TitleText("Lock-screen wallpaper")
                Spacer(Modifier.padding(start = 8.dp))
                MoteBadge("Real", BadgeTone.OK)
            }
            Spacer(Modifier.height(6.dp))
            BodyText("Choose an image, then apply it through Android's WallpaperManager.", subtle = true)
            Spacer(Modifier.height(10.dp))
            MoteButton(
                text = if (cfg.wallpaperUri.isBlank()) "Choose wallpaper image" else "Change wallpaper image",
                onClick = { pickWallpaper.launch(arrayOf("image/jpeg", "image/png", "image/webp")) },
                outlined = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoteButton("Set lock screen", { applyWallpaper(ApplyTarget.LOCK) }, Modifier.weight(1f), enabled = !busy && cfg.wallpaperUri.isNotBlank())
                MoteButton("Home and lock", { applyWallpaper(ApplyTarget.BOTH) }, Modifier.weight(1f), enabled = !busy && cfg.wallpaperUri.isNotBlank())
            }
        }

        SectionTitle("Preview design (not applied)")
        MoteCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TitleText("Clock")
                Spacer(Modifier.padding(start = 8.dp))
                MoteBadge("Preview only", BadgeTone.WARN)
            }
            Spacer(Modifier.height(8.dp))
            ChipRow {
                ClockStyle.values().forEach { s ->
                    MoteChip(s.label, cfg.clockStyle == s, { cfg = cfg.copy(clockStyle = s) })
                }
            }
            Spacer(Modifier.height(8.dp))
            SliderRow(
                label = "Clock size",
                value = cfg.sizeSp,
                onValueChange = { cfg = cfg.copy(sizeSp = it) },
                valueRange = 40f..180f,
                valueText = "${cfg.sizeSp.toInt()} sp"
            )
            BodyText("Font", subtle = true)
            Spacer(Modifier.height(6.dp))
            ChipRow {
                LockFonts.options.forEach { (key, label) ->
                    if (key != "custom" || customPath.isNotBlank()) {
                        MoteChip(label, cfg.fontKey == key, { cfg = cfg.copy(fontKey = key) })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            MoteButton(
                text = "Import font file (.ttf / .otf)",
                outlined = true,
                onClick = { pickFont.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            BodyText("Color", subtle = true)
            Spacer(Modifier.height(6.dp))
            ColorSwatches(selected = cfg.colorArgb, onPick = { cfg = cfg.copy(colorArgb = it) }, allowAuto = true)
            Spacer(Modifier.height(10.dp))
            SwitchRow("Dark layout", "Off gives a light layout with dark text", cfg.darkLayout, { cfg = cfg.copy(darkLayout = it) })
            SwitchRow("Date and day", null, cfg.showDate, { cfg = cfg.copy(showDate = it) })
            SwitchRow("Weather", "Uses the Weather feature's saved data", cfg.showWeather, { cfg = cfg.copy(showWeather = it) })
            SwitchRow("Battery percentage", null, cfg.showBattery, { cfg = cfg.copy(showBattery = it) })
        }
        BodyText("Your design settings are saved on this device automatically.", subtle = true)
    }
}
