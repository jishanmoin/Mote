package com.mote.app.features.glass

import android.app.Activity
import android.app.DatePickerDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
import com.mote.app.core.design.NoteBox
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.preferences.MotePrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Editor for the Phase 2D widgets. Opens when a personal widget is added and again whenever one
 * is tapped. Data (card, events, habits, bookmarks, QR codes) is saved to this phone as soon as
 * you press its own Save button; "Add widget" then only stores which item and design this widget uses.
 */
class PersonalConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val kind = GlassKind.fromAppWidgetId(this, appWidgetId)
        if (kind == null || !kind.isPersonal) { finish(); return }

        val prefs = MotePrefs.get(this)
        val initialUi = runBlocking { prefs.ui.first() }
        val initialCfg = runBlocking { GlassStore.get(this@PersonalConfigActivity).config(appWidgetId) }
        val initialData = runBlocking { PersonalStore.get(this@PersonalConfigActivity).load() }
        val design = kind.designs.firstOrNull { it.id == initialCfg.design } ?: kind.designs.first()
        var cfg = initialCfg.copy(design = design.id)
        if (kind == GlassKind.TEXT_PLATE_WIDE || kind == GlassKind.TEXT_PLATE_SQUARE) {
            if (cfg.text.isBlank()) cfg = cfg.copy(text = "YOUR TEXT")
        }
        if (cfg.ref.isBlank() || !refExists(kind, initialData, cfg.ref)) {
            cfg = cfg.copy(ref = firstRef(kind, initialData))
        }
        val start = cfg

        setContent {
            val ui by prefs.ui.collectAsStateWithLifecycle(initialValue = initialUi)
            MoteTheme(ui) {
                MoteBackground {
                    Editor(kind, start, initialData, onCancel = { finish() }, onSave = { c -> save(kind, appWidgetId, c) })
                }
            }
        }
    }

    private fun save(kind: GlassKind, appWidgetId: Int, cfg: GlassConfig) {
        lifecycleScope.launch {
            try {
                GlassStore.get(this@PersonalConfigActivity).save(appWidgetId, cfg)
                GlassMidnight.schedule(this@PersonalConfigActivity)
                val glanceId = GlanceAppWidgetManager(this@PersonalConfigActivity).getGlanceIdBy(appWidgetId)
                kind.widget().update(this@PersonalConfigActivity, glanceId)
            } catch (e: Exception) {
                MoteLog.w("Personal widget configuration save failed", e)
            }
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}

private fun usesRef(kind: GlassKind) = kind == GlassKind.COUNTDOWN || kind == GlassKind.EVENT_COUNTDOWN || kind == GlassKind.HABIT_STREAK || kind == GlassKind.QR_CODE

private fun refExists(kind: GlassKind, d: PersonalData, ref: String): Boolean = when (kind) {
    GlassKind.COUNTDOWN, GlassKind.EVENT_COUNTDOWN -> d.event(ref) != null
    GlassKind.HABIT_STREAK -> d.habit(ref) != null
    GlassKind.QR_CODE -> d.qr(ref) != null
    else -> true
}

private fun firstRef(kind: GlassKind, d: PersonalData): String = when (kind) {
    GlassKind.COUNTDOWN, GlassKind.EVENT_COUNTDOWN -> d.events.firstOrNull()?.id.orEmpty()
    GlassKind.HABIT_STREAK -> d.habits.firstOrNull()?.id.orEmpty()
    GlassKind.QR_CODE -> d.qrs.firstOrNull()?.id.orEmpty()
    else -> ""
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, singleLine: Boolean = true, maxLen: Int = 200) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= maxLen) onChange(it) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = singleLine,
        label = { Text(label) }
    )
}

@Composable
private fun Editor(kind: GlassKind, initial: GlassConfig, initialData: PersonalData, onCancel: () -> Unit, onSave: (GlassConfig) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cfg by remember { mutableStateOf(initial) }
    var data by remember { mutableStateOf(initialData) }
    val design = kind.designs.firstOrNull { it.id == cfg.design } ?: kind.designs.first()

    /** Changes the stored data, then redraws every placed widget so they all show it. */
    fun mutate(block: (PersonalData) -> PersonalData) {
        scope.launch {
            try {
                data = PersonalStore.get(context).update(block)
                if (usesRef(kind) && !refExists(kind, data, cfg.ref)) cfg = cfg.copy(ref = firstRef(kind, data))
                GlassKind.updateAllPlaced(context)
            } catch (e: Exception) {
                MoteLog.w("Saving personal data failed", e)
            }
        }
    }

    val canAdd = when {
        usesRef(kind) -> refExists(kind, data, cfg.ref) && cfg.ref.isNotBlank()
        kind == GlassKind.TEXT_PLATE_WIDE || kind == GlassKind.TEXT_PLATE_SQUARE -> PlateText.validate(cfg.text) == null
        else -> true
    }

    MoteScreen(title = kind.title, onBack = onCancel) {
        SectionTitle("Preview")
        PreviewCard(kind, cfg, data)
        if (kind.designs.size > 1) {
            ChipRow {
                kind.designs.forEach { d -> MoteChip(d.title, d.id == cfg.design, { cfg = cfg.copy(design = d.id, color = 0) }) }
            }
        }
        design.note?.let { BodyText(it, subtle = true) }

        when (kind) {
            GlassKind.PERSONAL_CARD -> CardEditor(data.card) { c -> mutate { it.copy(card = c) } }
            GlassKind.COUNTDOWN, GlassKind.EVENT_COUNTDOWN -> EventsEditor(data, cfg.ref, { cfg = cfg.copy(ref = it) }, ::mutate)
            GlassKind.TEXT_PLATE_WIDE, GlassKind.TEXT_PLATE_SQUARE -> {
                SectionTitle("Text")
                MoteCard(Modifier.fillMaxWidth()) {
                    Field("Your text (up to 3 lines)", cfg.text, { cfg = cfg.copy(text = it) }, singleLine = false, maxLen = 80)
                    PlateText.validate(cfg.text)?.let { Spacer(Modifier.height(6.dp)); BodyText(it, subtle = true) }
                }
            }
            GlassKind.HABIT_STREAK -> HabitsEditor(data, cfg.ref, { cfg = cfg.copy(ref = it) }, ::mutate)
            GlassKind.QR_CODE -> QrEditor(data, cfg.ref, { cfg = cfg.copy(ref = it) }, ::mutate)
            GlassKind.BOOKMARKS -> BookmarksEditor(data, ::mutate)
            else -> {}
        }

        MoteCard(Modifier.fillMaxWidth()) {
            BodyText("Colour (Auto = the design's own colour)", subtle = true)
            Spacer(Modifier.height(6.dp))
            ColorSwatches(selected = cfg.color, onPick = { cfg = cfg.copy(color = it) }, allowAuto = true)
        }
        if (usesRef(kind) && !canAdd) BodyText("Create and select an item above first.", subtle = true)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoteButton("Cancel", onCancel, Modifier.weight(1f), outlined = true)
            MoteButton("Save widget", { onSave(cfg) }, Modifier.weight(1f), enabled = canAdd)
        }
    }
}

@Composable
private fun PreviewCard(kind: GlassKind, cfg: GlassConfig, data: PersonalData) {
    val context = LocalContext.current
    val design = (kind.designs.firstOrNull { it.id == cfg.design } ?: kind.designs.first()) as? BitmapDesign ?: return
    val avatar = remember(data.card.photoStamp) { if (kind == GlassKind.PERSONAL_CARD && data.card.hasPhoto) PersonalPhoto.load(context) else null }
    val bmp = remember(design.id, cfg.color, cfg.ref, cfg.text, data) {
        val view = PersonalView.build(data, cfg, kind, avatar, Locale.getDefault())
        val first: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        val color = if (cfg.color != 0) cfg.color else design.defaultColor
        val dd = DesignData(LocalDate.now(), 0, first, Locale.getDefault(), color, null, view)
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

// ---------------------------------------------------------------------------------------------
// Personal card
// ---------------------------------------------------------------------------------------------

@Composable
private fun CardEditor(card: PersonalCard, onSave: (PersonalCard) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(card.name) }
    var bio by remember { mutableStateOf(card.bio) }
    var links by remember { mutableStateOf(card.links) }
    var stamp by remember { mutableStateOf(card.photoStamp) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val s = withContext(Dispatchers.IO) { PersonalPhoto.save(context, uri) }
            if (s == null) error = "That picture could not be read." else { stamp = s; error = null }
        }
    }

    SectionTitle("Your details")
    MoteCard(Modifier.fillMaxWidth()) {
        Field("Name", name, { name = it }, maxLen = Limits.NAME)
        Spacer(Modifier.height(8.dp))
        Field("Description", bio, { bio = it }, maxLen = Limits.BIO)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoteButton(if (stamp != 0L) "Change photo" else "Choose photo", {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, outlined = true)
            if (stamp != 0L) MoteButton("Remove photo", { PersonalPhoto.delete(context); stamp = 0L }, outlined = true)
        }
        BodyText("The photo is picked with the system picker (no storage permission), shrunk, and kept only inside Mote.", subtle = true)
    }
    SectionTitle("Round buttons (up to ${PersonalCard.MAX_LINKS})")
    MoteCard(Modifier.fillMaxWidth()) {
        links.forEachIndexed { i, l ->
            if (i > 0) Spacer(Modifier.height(12.dp))
            ChipRow {
                CardLinkKind.values().forEach { k -> MoteChip(k.label, l.kind == k, { links = links.toMutableList().also { it[i] = l.copy(kind = k) } }) }
            }
            Spacer(Modifier.height(6.dp))
            Field(
                when (l.kind) { CardLinkKind.WEB -> "Web address"; CardLinkKind.EMAIL -> "Email address"; CardLinkKind.PHONE -> "Phone number" },
                l.target, { links = links.toMutableList().also { list -> list[i] = l.copy(target = it) } }, maxLen = 200
            )
            Spacer(Modifier.height(4.dp))
            MoteButton("Remove button ${i + 1}", { links = links.toMutableList().also { it.removeAt(i) } }, outlined = true)
        }
        if (links.size < PersonalCard.MAX_LINKS) {
            if (links.isNotEmpty()) Spacer(Modifier.height(10.dp))
            MoteButton("Add a button", { links = links + CardLink(CardLinkKind.WEB, "") }, outlined = true)
        }
        BodyText("Each button opens a web page, email composer or dialler when you tap it on the home screen. Mote never contacts these addresses itself.", subtle = true)
    }
    error?.let { NoteBox(it) }
    MoteButton("Save card", {
        val c = PersonalCard(name.trim(), bio.trim(), links.map { it.copy(target = it.target.trim()) }.filter { it.target.isNotEmpty() }, stamp)
        val problem = PersonalCard.validate(c)
        if (problem != null) error = problem else { error = null; onSave(c) }
    }, Modifier.fillMaxWidth())
    MoteCard(Modifier.fillMaxWidth()) {
        BodyText("Everything on this screen (and your events, habits, bookmarks and QR codes) is stored only on this phone.", subtle = true)
        Spacer(Modifier.height(8.dp))
        if (!confirmDelete) MoteButton("Delete all my personal data", { confirmDelete = true }, outlined = true)
        else {
            BodyText("This erases the card, photo, events, habit history, bookmarks and QR codes. Widgets will show empty states.")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoteButton("Keep my data", { confirmDelete = false }, outlined = true)
                MoteButton("Erase everything", {
                    scope.launch {
                        PersonalStore.get(context).clearAll()
                        GlassKind.updateAllPlaced(context)
                        name = ""; bio = ""; links = emptyList(); stamp = 0L; confirmDelete = false
                    }
                })
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Events (countdown, anniversary, event countdown)
// ---------------------------------------------------------------------------------------------

private fun fmt(d: LocalDate): String = d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()))

@Composable
private fun DateRow(label: String, date: LocalDate, onPick: (LocalDate) -> Unit) {
    val context = LocalContext.current
    MoteButton("$label: ${fmt(date)}", {
        DatePickerDialog(context, { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) }, date.year, date.monthValue - 1, date.dayOfMonth).show()
    }, Modifier.fillMaxWidth(), outlined = true)
}

@Composable
private fun EventsEditor(data: PersonalData, selected: String, onSelect: (String) -> Unit, mutate: ((PersonalData) -> PersonalData) -> Unit) {
    var editing by remember { mutableStateOf<EventItem?>(null) }
    var creating by remember { mutableStateOf(data.events.isEmpty()) }
    val today = LocalDate.now()
    SectionTitle("Events")
    if (data.events.isEmpty()) BodyText("No events yet. Add one below.", subtle = true)
    data.events.forEach { e ->
        val r = CountdownMath.remaining(today, e)
        MoteCard(Modifier.fillMaxWidth(), onClick = { onSelect(e.id) }) {
            BodyText((if (e.id == selected) "\u2713 " else "") + e.name.ifBlank { "Event" } + (if (e.yearly) "  (every year)" else ""))
            BodyText(
                fmt(r.target) + " - " + when {
                    r.isToday -> "today"
                    r.isPast -> "${-r.days} days ago"
                    else -> "${r.days} days to go"
                }, subtle = true
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoteButton("Edit", { editing = e; creating = false }, outlined = true)
                MoteButton("Delete", { mutate { d -> d.copy(events = d.events.filter { it.id != e.id }) }; if (editing?.id == e.id) editing = null }, outlined = true)
            }
        }
    }
    if (editing == null && !creating) MoteButton("Add event", { creating = true }, Modifier.fillMaxWidth(), outlined = true)
    if (editing != null || creating) {
        EventForm(editing, data.events.size, today) { saved ->
            mutate { d ->
                val exists = d.events.any { it.id == saved.id }
                d.copy(events = if (exists) d.events.map { if (it.id == saved.id) saved else it } else d.events + saved)
            }
            onSelect(saved.id)
            editing = null; creating = false
        }
    }
}

@Composable
private fun EventForm(initial: EventItem?, count: Int, today: LocalDate, onSave: (EventItem) -> Unit) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var date by remember(initial?.id) { mutableStateOf(initial?.date ?: today.plusDays(30)) }
    var yearly by remember(initial?.id) { mutableStateOf(initial?.yearly ?: false) }
    var start by remember(initial?.id) { mutableStateOf(initial?.start ?: today) }
    var error by remember { mutableStateOf<String?>(null) }
    MoteCard(Modifier.fillMaxWidth()) {
        BodyText(if (initial == null) "New event" else "Edit event")
        Spacer(Modifier.height(8.dp))
        Field("Name", name, { name = it }, maxLen = Limits.NAME)
        Spacer(Modifier.height(8.dp))
        DateRow("Date", date) { date = it }
        Spacer(Modifier.height(8.dp))
        ChipRow {
            MoteChip("One time", !yearly, { yearly = false })
            MoteChip("Every year", yearly, { yearly = true })
        }
        if (!yearly) {
            Spacer(Modifier.height(8.dp))
            DateRow("Counting from", start) { start = it }
            BodyText("The progress bar goes from this date to the event.", subtle = true)
        } else if (date.monthValue == 2 && date.dayOfMonth == 29) {
            BodyText("29 February is observed on 28 February in years that are not leap years.", subtle = true)
        }
        error?.let { Spacer(Modifier.height(6.dp)); BodyText(it, subtle = true) }
        Spacer(Modifier.height(8.dp))
        MoteButton("Save event", {
            val problem = CountdownMath.validate(name, if (initial == null) count else 0)
            if (problem != null) error = problem
            else onSave(EventItem(initial?.id ?: EventItem().id, name.trim(), date, yearly, if (yearly) null else start))
        }, Modifier.fillMaxWidth())
    }
}

// ---------------------------------------------------------------------------------------------
// Habits
// ---------------------------------------------------------------------------------------------

@Composable
private fun HabitsEditor(data: PersonalData, selected: String, onSelect: (String) -> Unit, mutate: ((PersonalData) -> PersonalData) -> Unit) {
    var newName by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Habit?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val today = LocalDate.now()
    SectionTitle("Habits")
    if (data.habits.isEmpty()) BodyText("No habits yet. Add one below.", subtle = true)
    data.habits.forEach { h ->
        val streak = HabitMath.currentStreak(h.done, today.toEpochDay())
        MoteCard(Modifier.fillMaxWidth(), onClick = { onSelect(h.id) }) {
            BodyText((if (h.id == selected) "\u2713 " else "") + h.name.ifBlank { "Habit" })
            BodyText("Streak ${HabitMath.streakText(streak).lowercase()}, best ${HabitMath.longestStreak(h.done)}", subtle = true)
            if (h.id == selected) {
                Spacer(Modifier.height(8.dp))
                BodyText("Last 14 days (tap to mark or unmark):", subtle = true)
                val days = (13 downTo 0).map { today.minusDays(it.toLong()) }
                ChipRow {
                    days.forEach { d ->
                        MoteChip("${d.dayOfMonth}", d.toEpochDay() in h.done, {
                            mutate { dd -> dd.copy(habits = dd.habits.map { x -> if (x.id == h.id) x.copy(done = HabitMath.toggle(x.done, d.toEpochDay(), today.toEpochDay())) else x }) }
                        })
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoteButton("Rename", { renaming = h; newName = h.name }, outlined = true)
                MoteButton("Delete", { mutate { d -> d.copy(habits = d.habits.filter { it.id != h.id }) } }, outlined = true)
            }
        }
    }
    MoteCard(Modifier.fillMaxWidth()) {
        Field(if (renaming == null) "New habit name" else "New name", newName, { newName = it }, maxLen = Limits.NAME)
        error?.let { Spacer(Modifier.height(4.dp)); BodyText(it, subtle = true) }
        Spacer(Modifier.height(8.dp))
        MoteButton(if (renaming == null) "Add habit" else "Save name", {
            val n = newName.trim()
            val r = renaming
            when {
                n.isEmpty() -> error = "Give the habit a name."
                r == null && data.habits.size >= Limits.HABITS -> error = "You can keep up to ${Limits.HABITS} habits."
                r != null -> { mutate { d -> d.copy(habits = d.habits.map { if (it.id == r.id) it.copy(name = n) else it }) }; renaming = null; newName = ""; error = null }
                else -> { val h = Habit(name = n); mutate { d -> d.copy(habits = d.habits + h) }; onSelect(h.id); newName = ""; error = null }
            }
        }, Modifier.fillMaxWidth())
    }
}

// ---------------------------------------------------------------------------------------------
// QR codes
// ---------------------------------------------------------------------------------------------

@Composable
private fun QrEditor(data: PersonalData, selected: String, onSelect: (String) -> Unit, mutate: ((PersonalData) -> PersonalData) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<QrItem?>(null) }
    var creating by remember { mutableStateOf(data.qrs.isEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<QrCode?>(null) }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val code = pending
        if (uri != null && code != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try { context.contentResolver.openOutputStream(uri)?.use { it.write(QrExport.png(code)) } != null } catch (e: Exception) { false }
            }
            message = if (ok) "QR image saved." else "The image could not be saved."
        }
    }

    SectionTitle("QR codes")
    if (data.qrs.isEmpty()) BodyText("No QR codes yet. Create one below.", subtle = true)
    data.qrs.forEach { q ->
        val code = q.code()
        MoteCard(Modifier.fillMaxWidth(), onClick = { onSelect(q.id) }) {
            BodyText((if (q.id == selected) "\u2713 " else "") + q.title.ifBlank { q.kind.label })
            BodyText(q.payload().value?.take(60) ?: (q.payload().error ?: ""), subtle = true)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoteButton("Edit", { editing = q; creating = false }, outlined = true)
                MoteButton("Delete", { mutate { d -> d.copy(qrs = d.qrs.filter { it.id != q.id }) } }, outlined = true)
            }
            if (code != null) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoteButton("Save image", { pending = code; saver.launch("mote-qr.png") }, outlined = true)
                    MoteButton("Share", {
                        val i = QrExport.shareIntent(context, code)
                        if (i != null) context.startActivity(i) else message = "The image could not be prepared."
                    }, outlined = true)
                }
            }
        }
    }
    message?.let { NoteBox(it) }
    if (editing == null && !creating) MoteButton("New QR code", { creating = true }, Modifier.fillMaxWidth(), outlined = true)
    if (editing != null || creating) {
        QrForm(editing, data.qrs.size) { saved ->
            mutate { d ->
                val exists = d.qrs.any { it.id == saved.id }
                d.copy(qrs = if (exists) d.qrs.map { if (it.id == saved.id) saved else it } else d.qrs + saved)
            }
            onSelect(saved.id)
            editing = null; creating = false
        }
    }
}

@Composable
private fun QrForm(initial: QrItem?, count: Int, onSave: (QrItem) -> Unit) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var kind by remember(initial?.id) { mutableStateOf(initial?.kind ?: QrKind.URL) }
    var fields by remember(initial?.id) { mutableStateOf(initial?.fields ?: emptyMap()) }
    var ecc by remember(initial?.id) { mutableStateOf(initial?.ecc ?: QrEcc.MEDIUM) }
    var error by remember { mutableStateOf<String?>(null) }
    fun f(k: String) = fields[k].orEmpty()
    fun set(k: String, v: String) { fields = fields + (k to v) }

    MoteCard(Modifier.fillMaxWidth()) {
        BodyText(if (initial == null) "New QR code" else "Edit QR code")
        Spacer(Modifier.height(8.dp))
        Field("Title (shown above the code)", title, { title = it }, maxLen = Limits.TITLE)
        Spacer(Modifier.height(8.dp))
        ChipRow { QrKind.values().forEach { k -> MoteChip(k.label, kind == k, { kind = k; error = null }) } }
        Spacer(Modifier.height(8.dp))
        when (kind) {
            QrKind.TEXT -> Field("Text", f("text"), { set("text", it) }, singleLine = false, maxLen = QrPayload.MAX_BYTES)
            QrKind.URL -> Field("Web address", f("url"), { set("url", it) }, maxLen = 500)
            QrKind.EMAIL -> { Field("Email address", f("to"), { set("to", it) }); Spacer(Modifier.height(8.dp)); Field("Subject (optional)", f("subject"), { set("subject", it) }, maxLen = 120) }
            QrKind.PHONE -> Field("Phone number", f("number"), { set("number", it) }, maxLen = 30)
            QrKind.WIFI -> {
                Field("Network name", f("ssid"), { set("ssid", it) }, maxLen = 32)
                Spacer(Modifier.height(8.dp))
                ChipRow {
                    MoteChip("WPA/WPA2/WPA3", f("security") != "nopass", { set("security", "WPA") })
                    MoteChip("Open network", f("security") == "nopass", { set("security", "nopass") })
                    MoteChip(if (f("hidden") == "true") "Hidden: yes" else "Hidden: no", f("hidden") == "true", { set("hidden", if (f("hidden") == "true") "false" else "true") })
                }
                if (f("security") != "nopass") { Spacer(Modifier.height(8.dp)); Field("Password", f("password"), { set("password", it) }, maxLen = 63) }
                BodyText("The password is stored on this phone only, and is readable by anyone who scans the widget.", subtle = true)
            }
        }
        Spacer(Modifier.height(8.dp))
        BodyText("Error correction (higher = more damage tolerated, denser code)", subtle = true)
        ChipRow { QrEcc.values().forEach { e -> MoteChip(e.label, ecc == e, { ecc = e }) } }
        val check = QrPayload.build(kind, fields)
        val sizeInfo = check.value?.let { QrCode.encode(it, ecc)?.let { c -> "Version ${c.version}, ${c.size}x${c.size} modules" } }
        BodyText(sizeInfo ?: check.error ?: "", subtle = true)
        error?.let { BodyText(it, subtle = true) }
        Spacer(Modifier.height(8.dp))
        MoteButton("Save QR code", {
            val c = QrPayload.build(kind, fields)
            when {
                !c.ok -> error = c.error
                initial == null && count >= Limits.QRS -> error = "You can keep up to ${Limits.QRS} QR codes."
                QrCode.encode(c.value!!, ecc) == null -> error = "That is too long for this error-correction level."
                else -> onSave(QrItem(initial?.id ?: QrItem().id, title.trim(), kind, fields, ecc))
            }
        }, Modifier.fillMaxWidth())
    }
}

// ---------------------------------------------------------------------------------------------
// Bookmarks
// ---------------------------------------------------------------------------------------------

@Composable
private fun BookmarksEditor(data: PersonalData, mutate: ((PersonalData) -> PersonalData) -> Unit) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    SectionTitle("Bookmarks")
    if (data.bookmarks.isEmpty()) BodyText("No bookmarks yet. Add your first one below. The widget shows the first four.", subtle = true)
    data.bookmarks.forEachIndexed { i, b ->
        MoteCard(Modifier.fillMaxWidth()) {
            BodyText(b.title.ifBlank { UrlRules.displayHost(b.url) })
            BodyText(b.url, subtle = true)
            Spacer(Modifier.height(6.dp))
            ChipRow {
                MoteChip("Open", false, { try { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(b.url)).addCategory(Intent.CATEGORY_BROWSABLE)) } catch (e: Exception) { error = "No app can open this link." } })
                MoteChip("Edit", false, { editing = b; title = b.title; url = b.url; error = null })
                if (i > 0) MoteChip("Move up", false, { mutate { d -> d.copy(bookmarks = d.bookmarks.toMutableList().also { l -> l.add(i - 1, l.removeAt(i)) }) } })
                MoteChip("Delete", false, { mutate { d -> d.copy(bookmarks = d.bookmarks.filter { it.id != b.id }) }; if (editing?.id == b.id) { editing = null; title = ""; url = "" } })
            }
        }
    }
    MoteCard(Modifier.fillMaxWidth()) {
        BodyText(if (editing == null) "New bookmark" else "Edit bookmark")
        Spacer(Modifier.height(8.dp))
        Field("Title (optional)", title, { title = it }, maxLen = Limits.TITLE)
        Spacer(Modifier.height(8.dp))
        Field("Web address", url, { url = it }, maxLen = 500)
        error?.let { Spacer(Modifier.height(4.dp)); BodyText(it, subtle = true) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoteButton("Save bookmark", {
                val r = Bookmark.check(editing?.id, title, url, data.bookmarks.size)
                if (!r.ok) error = r.error else {
                    val saved = r.value!!
                    mutate { d ->
                        val exists = d.bookmarks.any { it.id == saved.id }
                        d.copy(bookmarks = if (exists) d.bookmarks.map { if (it.id == saved.id) saved else it } else d.bookmarks + saved)
                    }
                    editing = null; title = ""; url = ""; error = null
                }
            })
            if (editing != null) MoteButton("Cancel", { editing = null; title = ""; url = ""; error = null }, outlined = true)
        }
    }
}
