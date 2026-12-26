package com.mote.app.features.glass

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.mote.app.core.common.MoteLog
import com.mote.app.core.design.BodyText
import com.mote.app.core.design.ChipRow
import com.mote.app.core.design.ColorSwatches
import com.mote.app.core.design.MoteBackground
import com.mote.app.core.design.MoteButton
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteChip
import com.mote.app.core.design.MoteScreen
import com.mote.app.core.design.MoteTheme
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.preferences.MotePrefs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Editor for the Phase 2E widgets: steps, water and Bluetooth. Opens when one is added, when the
 * launcher's "Reconfigure" is chosen, and when a steps widget needs a permission. Permissions are
 * requested here, with a plain explanation, and nowhere else.
 */
class SensorConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val kind = GlassKind.fromAppWidgetId(this, appWidgetId)
        if (kind == null || !(kind.isHealth || kind.isBluetooth)) { finish(); return }

        val prefs = MotePrefs.get(this)
        val initialUi = runBlocking { prefs.ui.first() }
        val initialCfg = runBlocking { GlassStore.get(this@SensorConfigActivity).config(appWidgetId) }
        val design = kind.designs.firstOrNull { it.id == initialCfg.design } ?: kind.designs.first()
        val start = initialCfg.copy(design = design.id)

        setContent {
            val ui by prefs.ui.collectAsStateWithLifecycle(initialValue = initialUi)
            MoteTheme(ui) {
                MoteBackground {
                    SensorEditor(kind, start, onCancel = { finish() }, onSave = { c -> save(kind, appWidgetId, c) })
                }
            }
        }
    }

    private fun save(kind: GlassKind, appWidgetId: Int, cfg: GlassConfig) {
        lifecycleScope.launch {
            try {
                GlassStore.get(this@SensorConfigActivity).save(appWidgetId, cfg)
                GlassMidnight.schedule(this@SensorConfigActivity)
                val glanceId = GlanceAppWidgetManager(this@SensorConfigActivity).getGlanceIdBy(appWidgetId)
                kind.widget().update(this@SensorConfigActivity, glanceId)
                if (kind.isBluetooth) BtRepository.enqueue(applicationContext)
            } catch (e: Exception) {
                MoteLog.w("Sensor widget configuration save failed", e)
            }
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}

private fun granted(context: android.content.Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) onChange(it) },
        label = { androidx.compose.material3.Text(label) },
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SensorEditor(kind: GlassKind, initial: GlassConfig, onCancel: () -> Unit, onSave: (GlassConfig) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cfg by remember { mutableStateOf(initial) }
    var data by remember { mutableStateOf(HealthData()) }
    var hv by remember { mutableStateOf<HealthView?>(null) }
    var bv by remember { mutableStateOf<BtView?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val design = kind.designs.firstOrNull { it.id == cfg.design } ?: kind.designs.first()

    // Real values for the preview. Nothing is made up; unavailable data is drawn as unavailable.
    LaunchedEffect(refresh) {
        try {
            data = HealthStore.get(context).load()
            if (kind.isHealth) hv = HealthRepository.view(context)
            if (kind.isBluetooth) bv = BtRepository.view(context, allowBatteryRead = false)
        } catch (e: Exception) {
            MoteLog.w("Editor data read failed", e)
        }
    }

    fun mutate(block: (HealthData) -> HealthData) {
        scope.launch {
            try {
                HealthStore.get(context).update(block)
                GlassKind.updateHealth(context)
            } catch (e: Exception) {
                MoteLog.w("Saving health data failed", e)
            }
            refresh++
        }
    }

    val activityPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val btPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        BtRepository.enqueue(context.applicationContext); refresh++
    }

    MoteScreen(title = kind.title, onBack = onCancel) {
        SectionTitle("Preview")
        SensorPreview(kind, cfg, hv, bv)
        if (kind.designs.size > 1) {
            ChipRow {
                kind.designs.forEach { d -> MoteChip(d.title, d.id == cfg.design, { cfg = cfg.copy(design = d.id, color = 0) }) }
            }
        }
        design.note?.let { BodyText(it, subtle = true) }

        when {
            kind == GlassKind.STEPS_PILL || kind == GlassKind.STEPS_SQUARE -> {
                SectionTitle("Step counter")
                MoteCard(Modifier.fillMaxWidth()) {
                    val problem = hv?.stepsProblem
                    when (problem) {
                        StepsProblem.NO_SENSOR -> BodyText("This phone has no step-counter sensor, so the widget cannot count steps. It will show N/A.", subtle = true)
                        StepsProblem.NEEDS_PERMISSION -> {
                            BodyText("Steps come from your phone's own step sensor. Android calls the permission \"Physical activity\". It is used only to read the step count on this phone; nothing is uploaded.", subtle = true)
                            Spacer(Modifier.height(8.dp))
                            MoteButton("Allow activity access", { activityPermission.launch(Manifest.permission.ACTIVITY_RECOGNITION) }, Modifier.fillMaxWidth())
                        }
                        StepsProblem.NO_READING -> BodyText("Permission is granted. The first reading has not arrived yet; steps taken before the first reading of a day are not counted.", subtle = true)
                        null -> BodyText("Counting from the first reading each day. Steps taken before that reading (for example before you added the widget today) are not included.", subtle = true)
                    }
                    Spacer(Modifier.height(10.dp))
                    var goal by remember(data.stepGoal) { mutableStateOf(data.stepGoal.toString()) }
                    NumberField("Daily step goal (${StepMath.MIN_GOAL}-${StepMath.MAX_GOAL})", goal) { goal = it }
                    Spacer(Modifier.height(6.dp))
                    val g = goal.toIntOrNull()
                    MoteButton("Save goal", { if (g != null && StepMath.goalOk(g)) mutate { it.copy(stepGoal = g) } }, Modifier.fillMaxWidth(), enabled = g != null && StepMath.goalOk(g))
                }
            }
            kind.isHealth -> {
                SectionTitle("Water log")
                MoteCard(Modifier.fillMaxWidth()) {
                    val ml = hv?.waterMl ?: 0
                    BodyText("Today: ${HealthFmt.millilitres(ml)} of ${HealthFmt.millilitres(data.waterGoal)}. Tapping the widget adds one serving (${HealthFmt.millilitres(data.serving)}). The log is typed in by you; nothing is measured.", subtle = true)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MoteButton("Add serving", { scope.launch { HealthRepository.addWater(context); GlassKind.updateHealth(context); refresh++ } }, Modifier.weight(1f))
                        MoteButton("Undo serving", { scope.launch { HealthRepository.addWater(context, -1); GlassKind.updateHealth(context); refresh++ } }, Modifier.weight(1f), outlined = true)
                    }
                    Spacer(Modifier.height(10.dp))
                    var exact by remember(refresh) { mutableStateOf("") }
                    NumberField("Set today's total exactly (ml)", exact) { exact = it }
                    val e = exact.toIntOrNull()
                    Spacer(Modifier.height(6.dp))
                    MoteButton("Set total", { if (e != null) mutate { it.copy(water = WaterMath.set(LocalDate.now().toEpochDay(), e)) } }, Modifier.fillMaxWidth(), enabled = e != null, outlined = true)
                    Spacer(Modifier.height(10.dp))
                    var goal by remember(data.waterGoal) { mutableStateOf(data.waterGoal.toString()) }
                    var serving by remember(data.serving) { mutableStateOf(data.serving.toString()) }
                    NumberField("Daily goal in ml (${WaterMath.MIN_GOAL}-${WaterMath.MAX_GOAL})", goal) { goal = it }
                    Spacer(Modifier.height(6.dp))
                    NumberField("Serving size in ml (${WaterMath.MIN_SERVING}-${WaterMath.MAX_SERVING})", serving) { serving = it }
                    Spacer(Modifier.height(6.dp))
                    val g = goal.toIntOrNull(); val s = serving.toIntOrNull()
                    val ok = g != null && s != null && g in WaterMath.MIN_GOAL..WaterMath.MAX_GOAL && s in WaterMath.MIN_SERVING..WaterMath.MAX_SERVING
                    MoteButton("Save goal and serving", { if (ok) mutate { it.copy(waterGoal = g!!, serving = s!!) } }, Modifier.fillMaxWidth(), enabled = ok)
                    Spacer(Modifier.height(6.dp))
                    BodyText("Careful: a stray tap on the widget logs a serving. Use Undo serving here to take it back.", subtle = true)
                }
            }
            kind.isBluetooth -> {
                SectionTitle("Bluetooth")
                MoteCard(Modifier.fillMaxWidth()) {
                    val v = bv
                    BodyText(
                        when {
                            v == null -> "Reading Bluetooth state…"
                            v.adapterOn == false -> "Bluetooth is switched off."
                            v.adapterOn == null -> "This phone has no Bluetooth."
                            v.connected -> "Connected: ${v.deviceName ?: "Bluetooth audio device"}. Battery: ${BtMath.text(v.battery)}."
                            else -> "No Bluetooth audio device is connected."
                        }, subtle = true
                    )
                    Spacer(Modifier.height(8.dp))
                    val needs = Build.VERSION.SDK_INT >= 31 && !granted(context, Manifest.permission.BLUETOOTH_CONNECT)
                    if (needs) {
                        BodyText("To show the device name reliably and read its battery, Android needs the \"Nearby devices\" permission. It is used only to look at your paired audio device; nothing is uploaded.", subtle = true)
                        Spacer(Modifier.height(8.dp))
                        MoteButton("Allow nearby devices", { btPermission.launch(Manifest.permission.BLUETOOTH_CONNECT) }, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                    }
                    BodyText("Battery is shown only if the device exposes the standard Bluetooth battery service. Many earbuds do not; then the widget shows N/A. Android has no public way to read each earbud or the charging case, so those are not shown. If a device reports several values, the lowest is shown.", subtle = true)
                }
            }
        }

        if (kind.isHealth) {
            MoteButton("Delete my health data", {
                scope.launch {
                    try { HealthStore.get(context).clearAll(); GlassKind.updateHealth(context); GlassKind.updateBluetooth(context) } catch (e: Exception) { MoteLog.w("Clearing health data failed", e) }
                    refresh++
                }
            }, Modifier.fillMaxWidth(), outlined = true)
        }

        MoteCard(Modifier.fillMaxWidth()) {
            BodyText("Colour (Auto = the design's own colour)", subtle = true)
            Spacer(Modifier.height(6.dp))
            ColorSwatches(selected = cfg.color, onPick = { cfg = cfg.copy(color = it) }, allowAuto = true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoteButton("Cancel", onCancel, Modifier.weight(1f), outlined = true)
            MoteButton("Save widget", { onSave(cfg) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SensorPreview(kind: GlassKind, cfg: GlassConfig, hv: HealthView?, bv: BtView?) {
    val context = LocalContext.current
    val design = (kind.designs.firstOrNull { it.id == cfg.design } ?: kind.designs.first()) as? BitmapDesign ?: return
    val bmp = remember(design.id, cfg.color, hv, bv) {
        val first: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        val color = if (cfg.color != 0) cfg.color else design.defaultColor
        val dd = DesignData(LocalDate.now(), 0, first, Locale.getDefault(), color, null, null, hv, bv)
        val wPx = 640
        val hPx = (wPx * design.vh / design.vw).toInt()
        GlassRender.render(context, wPx, hPx, wPx / (design.vw * 0.85f), design.vw, design.vh) { sc -> design.draw(sc, dd) }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(), contentDescription = design.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(design.vw / design.vh), contentScale = ContentScale.Fit
        )
    }
}
