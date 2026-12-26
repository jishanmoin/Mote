package com.mote.app.features.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mote.app.core.common.safely
import com.mote.app.core.common.toast
import com.mote.app.core.common.toastLong
import com.mote.app.core.design.BodyText
import com.mote.app.core.design.LocalResumeTick
import com.mote.app.core.design.MoteBadge
import com.mote.app.core.design.MoteButton
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteScreen
import com.mote.app.core.design.NoteBox
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.design.TitleText

@Composable
fun WidgetStudioScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val tick = LocalResumeTick.current
    val manager = remember { AppWidgetManager.getInstance(context) }
    val pinSupported = remember { safely(false) { manager.isRequestPinAppWidgetSupported } }

    MoteScreen(title = "Widget Studio", onBack = onBack) {
        NoteBox(
            "Ten native home-screen widgets, each configured on its own: size, transparency, text color, font size, " +
                "corner radius, light/dark and layout preset. Add one below (or long-press your home screen > Widgets > Mote). " +
                "Android asks for the configuration when you place it; long-press a placed widget to reconfigure."
        )
        SectionTitle("Widgets")
        for (type in WidgetType.values()) {
            val placed = remember(tick, type) {
                safely(0) { manager.getAppWidgetIds(ComponentName(context, type.receiverClass)).size }
            }
            MoteCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        TitleText(type.title)
                    }
                    if (placed > 0) MoteBadge("$placed on home")
                }
                Spacer(Modifier.height(4.dp))
                BodyText(type.description, subtle = true)
                Spacer(Modifier.height(10.dp))
                MoteButton(
                    text = "Add to home screen",
                    outlined = true,
                    onClick = {
                        val ok = safely(false) {
                            pinSupported && manager.requestPinAppWidget(ComponentName(context, type.receiverClass), null, null)
                        }
                        if (!ok) {
                            context.toastLong("Your launcher does not support adding from here. Long-press the home screen, open Widgets and pick Mote.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        SectionTitle("How updates work")
        MoteCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BodyText("Clock: the system ticks it, Mote does no work.", subtle = true)
                BodyText("Battery, CPU, RAM, storage, network, calendar: refreshed by Android about every 30 minutes, when you tap the widget, and when you open Mote.", subtle = true)
                BodyText("Music: updates when the track or play state changes (needs notification access).", subtle = true)
                BodyText("Weather: shows cached data fetched about every 3 hours, only if weather is enabled.", subtle = true)
                BodyText("Corner radius is exact on Android 12 and newer; older versions may show square corners.", subtle = true)
            }
        }
    }
}
