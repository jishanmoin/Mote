package com.mote.app.features.music

import android.content.ActivityNotFoundException
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mote.app.R
import com.mote.app.core.common.toast
import com.mote.app.core.design.BadgeTone
import com.mote.app.core.design.BodyText
import com.mote.app.core.design.LocalMoteStyle
import com.mote.app.core.design.LocalResumeTick
import com.mote.app.core.design.MoteBadge
import com.mote.app.core.design.MoteButton
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteIcon
import com.mote.app.core.design.MoteScreen
import com.mote.app.core.design.NoteBox
import com.mote.app.core.design.TitleText
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MusicScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val style = LocalMoteStyle.current
    val tick = LocalResumeTick.current
    val granted = remember(tick) { MusicAccess.isGranted(context) }
    val snapshot by MusicMonitor.state.collectAsStateWithLifecycle()

    MoteScreen(title = "Music", onBack = onBack) {
        MoteCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TitleText("Notification access")
                Spacer(Modifier.width(10.dp))
                MoteBadge(if (granted) "Granted" else "Needed", if (granted) BadgeTone.OK else BadgeTone.WARN)
            }
            Spacer(Modifier.height(8.dp))
            BodyText(
                "Android only lets an app control other apps' music players if it has notification access. " +
                    "Mote uses it for exactly one thing: reading the current track and sending play, pause, " +
                    "next and previous. It never reads notification text, and nothing leaves your phone.",
                subtle = true
            )
            Spacer(Modifier.height(10.dp))
            MoteButton(
                text = if (granted) "Review access in Settings" else "Open notification access settings",
                onClick = {
                    try {
                        context.startActivity(MusicAccess.settingsIntent(context))
                    } catch (e: ActivityNotFoundException) {
                        try {
                            context.startActivity(MusicAccess.fallbackSettingsIntent())
                        } catch (e2: ActivityNotFoundException) {
                            context.toast("Could not open settings on this device")
                        }
                    }
                }
            )
            if (!granted) {
                Spacer(Modifier.height(10.dp))
                NoteBox(
                    "Installed Mote from a downloaded APK? On Android 13 and newer the switch may be greyed out. " +
                        "Open Android Settings > Apps > Mote, tap the three-dot menu and choose \"Allow restricted settings\", " +
                        "then return here.",
                    tone = BadgeTone.WARN
                )
                Spacer(Modifier.height(8.dp))
                MoteButton(
                    text = "Open Mote app info",
                    outlined = true,
                    onClick = {
                        try {
                            context.startActivity(MusicAccess.appInfoIntent(context))
                        } catch (e: ActivityNotFoundException) {
                            context.toast("Could not open app info")
                        }
                    }
                )
            }
        }

        MoteCard(Modifier.fillMaxWidth()) {
            TitleText("Now playing")
            Spacer(Modifier.height(10.dp))
            if (!granted) {
                BodyText("Grant notification access to see and control playback.", subtle = true)
            } else if (!snapshot.hasTrack) {
                BodyText("Nothing is playing right now. Start music in any player app.", subtle = true)
            } else {
                val art by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, snapshot.title, snapshot.hasArt) {
                    value = if (!snapshot.hasArt) null else withContext(Dispatchers.IO) {
                        BitmapFactory.decodeFile(MusicMonitor.artFile(context).path)?.asImageBitmap()
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(style.outline.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = art
                        if (bmp != null) {
                            Image(bmp, null, Modifier.size(72.dp), contentScale = ContentScale.Crop)
                        } else {
                            MoteIcon(R.drawable.ic_music, size = 32.dp, tint = style.subtle)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        TitleText(snapshot.title)
                        BodyText(if (snapshot.artist.isBlank()) "Unknown artist" else snapshot.artist, subtle = true)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TransportButton(R.drawable.ic_prev) { MusicMonitor.send(context, MusicCommand.PREVIOUS) }
                    TransportButton(if (snapshot.playing) R.drawable.ic_pause else R.drawable.ic_play) {
                        MusicMonitor.send(context, MusicCommand.PLAY_PAUSE)
                    }
                    TransportButton(R.drawable.ic_next) { MusicMonitor.send(context, MusicCommand.NEXT) }
                }
            }
        }
        BodyText(
            "Add the Music Player widget from Widget Studio, or enable floating music controls in Floating Widgets.",
            subtle = true
        )
    }
}

@Composable
private fun TransportButton(icon: Int, onClick: () -> Unit) {
    val style = LocalMoteStyle.current
    Box(
        Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(style.accent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        MoteIcon(icon, size = 26.dp, tint = style.onAccent)
    }
}
