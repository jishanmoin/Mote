package com.mote.app.features.wallpaper

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mote.app.core.common.toast
import com.mote.app.core.common.toastLong
import com.mote.app.core.design.BadgeTone
import com.mote.app.core.design.BodyText
import com.mote.app.core.design.ChipRow
import com.mote.app.core.design.LocalMoteStyle
import com.mote.app.core.design.LocalResumeTick
import com.mote.app.core.design.MoteBadge
import com.mote.app.core.design.MoteButton
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteChip
import com.mote.app.core.design.MoteScreen
import com.mote.app.core.design.NoteBox
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.design.SwitchRow
import com.mote.app.core.design.TitleText
import com.mote.app.core.preferences.ApplyTarget
import com.mote.app.core.preferences.LiveSource
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.core.preferences.RotationConfig
import com.mote.app.core.preferences.WallpaperItem
import com.mote.app.core.preferences.WallpaperKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WallpaperScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { MotePrefs.get(context) }
    val scope = rememberCoroutineScope()
    val style = LocalMoteStyle.current
    val tick = LocalResumeTick.current

    val last by prefs.lastWallpaper.collectAsStateWithLifecycle(initialValue = null)
    val playlist by prefs.playlist.collectAsStateWithLifecycle(initialValue = emptyList())
    val rotation by prefs.rotation.collectAsStateWithLifecycle(initialValue = RotationConfig())
    val liveSource by prefs.liveSource.collectAsStateWithLifecycle(initialValue = LiveSource())

    var selected by remember { mutableStateOf<WallpaperItem?>(null) }
    var busy by remember { mutableStateOf(false) }
    val liveActive = remember(tick) { WallpaperApplier.isMoteLiveActive(context) }
    val current: WallpaperItem? = selected ?: last

    val thumb by produceState<ImageBitmap?>(null, current) {
        val item = current
        value = if (item == null) null else withContext(Dispatchers.IO) {
            BitmapLoader.thumbnail(context, item, 720)?.asImageBitmap()
        }
    }

    val pickOne = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val item = MediaKinds.toItem(context, uri)
            if (item == null) {
                context.toast("Unsupported file. Use JPG, PNG, WebP, GIF, MP4 or WebM.")
            } else {
                selected = item
            }
        }
    }
    val pickMany = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        val added = uris.mapNotNull { MediaKinds.toItem(context, it) }
        if (uris.isNotEmpty() && added.size < uris.size) {
            context.toast("Some files were skipped because their type is not supported.")
        }
        if (added.isNotEmpty()) {
            scope.launch {
                val merged = (playlist + added).distinctBy { it.uri }
                prefs.setPlaylist(merged)
            }
        }
    }

    fun launchLivePicker() {
        try {
            context.startActivity(WallpaperApplier.liveWallpaperIntent(context))
        } catch (e: ActivityNotFoundException) {
            try {
                context.startActivity(WallpaperApplier.liveChooserIntent())
            } catch (e2: ActivityNotFoundException) {
                context.toastLong("This device has no live wallpaper picker.")
            }
        }
    }

    fun applyStatic(item: WallpaperItem, target: ApplyTarget) {
        busy = true
        scope.launch {
            val result = WallpaperApplier.applyStatic(context, Uri.parse(item.uri), target)
            busy = false
            when (result) {
                is ApplyResult.Success -> {
                    prefs.setLastWallpaper(item)
                    context.toast("Wallpaper applied (${target.label.lowercase()})")
                }
                is ApplyResult.Failure -> context.toastLong(result.message)
            }
        }
    }

    fun useLive(source: LiveSource, item: WallpaperItem?) {
        scope.launch {
            prefs.setLiveSource(source)
            if (item != null) prefs.setLastWallpaper(item)
            if (WallpaperApplier.isMoteLiveActive(context)) {
                context.toast("Live wallpaper updated")
            } else {
                launchLivePicker()
            }
        }
    }

    fun applyStill(item: WallpaperItem, target: ApplyTarget) {
        busy = true
        scope.launch {
            val dm = context.resources.displayMetrics
            val result = withContext(Dispatchers.IO) {
                val bmp = BitmapLoader.thumbnail(context, item, maxOf(dm.widthPixels, dm.heightPixels))
                if (bmp == null) ApplyResult.Failure("Could not read a frame from that file.")
                else WallpaperApplier.applyBitmap(context, bmp, target)
            }
            busy = false
            when (result) {
                is ApplyResult.Success -> context.toast("Still frame applied (${target.label.lowercase()})")
                is ApplyResult.Failure -> context.toastLong(result.message)
            }
        }
    }

    MoteScreen(title = "Wallpaper", onBack = onBack) {
        // ---- Preview -----------------------------------------------------------------------
        MoteCard(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(style.outline.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumb
                if (bmp != null) {
                    Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    BodyText(if (current == null) "No wallpaper chosen yet" else "Loading preview...", subtle = true)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (current != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        TitleText(current.name)
                    }
                    MoteBadge(current.kind.label)
                }
                Spacer(Modifier.height(10.dp))
            }
            MoteButton(
                text = "Choose image or video",
                onClick = { pickOne.launch(MediaKinds.PICKER_MIME) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // ---- Apply -------------------------------------------------------------------------
        val item = selected
        if (item != null) {
            SectionTitle("Apply")
            MoteCard(Modifier.fillMaxWidth()) {
                when (item.kind) {
                    WallpaperKind.IMAGE -> {
                        BodyText("Applies the image through Android's WallpaperManager.", subtle = true)
                        Spacer(Modifier.height(10.dp))
                        TargetButtons(enabled = !busy) { applyStatic(item, it) }
                    }
                    WallpaperKind.GIF, WallpaperKind.VIDEO -> {
                        BodyText(
                            "Animated wallpapers run through Mote's live wallpaper. Android shows its own " +
                                "confirmation screen the first time.",
                            subtle = true
                        )
                        Spacer(Modifier.height(10.dp))
                        MoteButton(
                            text = if (liveActive) "Update live wallpaper" else "Set as live wallpaper",
                            onClick = { useLive(LiveSource(item.kind, item.uri), item) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(14.dp))
                        BodyText("Or apply only the first frame as a normal still wallpaper:", subtle = true)
                        Spacer(Modifier.height(8.dp))
                        TargetButtons(enabled = !busy) { applyStill(item, it) }
                        if (item.kind == WallpaperKind.GIF) {
                            Spacer(Modifier.height(10.dp))
                            NoteBox("GIF animation needs Android 9 or newer. On Android 8 only the first frame is shown.")
                        }
                    }
                    WallpaperKind.EXPERIMENT -> Unit
                }
                Spacer(Modifier.height(10.dp))
                NoteBox(
                    "Live wallpapers always show on the home screen. Whether the lock screen can show one too " +
                        "depends on your device and Android version (Android 14+ usually lets you pick both in " +
                        "the system dialog). Use a still frame for a guaranteed lock-screen result."
                )
            }
        }

        // ---- Experiments -------------------------------------------------------------------
        SectionTitle("Interactive experiments")
        MoteCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TitleText("Touch-reactive live wallpapers")
            }
            Spacer(Modifier.height(4.dp))
            MoteBadge("Experimental", BadgeTone.WARN)
            Spacer(Modifier.height(8.dp))
            BodyText(
                "Drawn in real time and only while the wallpaper is visible. Touch the home screen to interact.",
                subtle = true
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoteChip(
                    "Dust",
                    liveSource.kind == WallpaperKind.EXPERIMENT && liveSource.uri == "dust" && liveActive,
                    { useLive(LiveSource(WallpaperKind.EXPERIMENT, "dust"), null) }
                )
                MoteChip(
                    "Dot grid",
                    liveSource.kind == WallpaperKind.EXPERIMENT && liveSource.uri == "grid" && liveActive,
                    { useLive(LiveSource(WallpaperKind.EXPERIMENT, "grid"), null) }
                )
            }
        }

        // ---- Playlist ----------------------------------------------------------------------
        SectionTitle("Playlist and rotation")
        MoteCard(Modifier.fillMaxWidth()) {
            if (playlist.isEmpty()) {
                BodyText("The playlist is empty. Add images, GIFs or videos to rotate between them.", subtle = true)
            }
            playlist.forEachIndexed { index, p ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        BodyText("${index + 1}. ${p.name}")
                        MoteBadge(p.kind.label)
                    }
                    MoteChip("Use", false, { selected = p })
                    Spacer(Modifier.width(6.dp))
                    MoteChip("Remove", false, {
                        scope.launch { prefs.setPlaylist(playlist.filterIndexed { i, _ -> i != index }) }
                    })
                }
                Spacer(Modifier.height(8.dp))
            }
            MoteButton(
                text = "Add to playlist",
                outlined = true,
                onClick = { pickMany.launch(MediaKinds.PICKER_MIME) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            SwitchRow(
                title = "Automatic rotation",
                subtitle = "Uses WorkManager. Minimum interval 15 minutes, paused on low battery.",
                checked = rotation.enabled,
                enabled = playlist.isNotEmpty(),
                onCheckedChange = { on ->
                    scope.launch {
                        val next = rotation.copy(enabled = on)
                        prefs.setRotation(next)
                        RotationScheduler.apply(context, next)
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            BodyText("Interval", subtle = true)
            Spacer(Modifier.height(6.dp))
            ChipRow {
                listOf(15L to "15 min", 60L to "1 hour", 360L to "6 hours", 1440L to "24 hours").forEach { (minutes, label) ->
                    MoteChip(label, rotation.intervalMinutes == minutes, {
                        scope.launch {
                            val next = rotation.copy(intervalMinutes = minutes)
                            prefs.setRotation(next)
                            RotationScheduler.apply(context, next)
                        }
                    })
                }
            }
            Spacer(Modifier.height(10.dp))
            BodyText("Apply still images to", subtle = true)
            Spacer(Modifier.height(6.dp))
            ChipRow {
                ApplyTarget.values().forEach { t ->
                    MoteChip(t.label, rotation.target == t, {
                        scope.launch { prefs.setRotation(rotation.copy(target = t)) }
                    })
                }
            }
            Spacer(Modifier.height(10.dp))
            MoteButton(
                text = "Rotate now",
                outlined = true,
                enabled = playlist.isNotEmpty() && !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        val ok = WallpaperRotation.rotateOnce(context)
                        busy = false
                        context.toast(if (ok) "Wallpaper changed" else "Nothing could be applied")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            NoteBox(
                "While Mote's live wallpaper is active, rotation switches between images, GIFs and videos. " +
                    "Otherwise only still images are applied and animated items are skipped."
            )
        }
    }
}

@Composable
private fun TargetButtons(enabled: Boolean, onApply: (ApplyTarget) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MoteButton("Home", { onApply(ApplyTarget.HOME) }, Modifier.weight(1f), enabled)
        MoteButton("Lock", { onApply(ApplyTarget.LOCK) }, Modifier.weight(1f), enabled)
        MoteButton("Both", { onApply(ApplyTarget.BOTH) }, Modifier.weight(1f), enabled)
    }
}
