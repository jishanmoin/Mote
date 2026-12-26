package com.mote.app.core.design

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mote.app.R
import com.mote.app.core.preferences.ThemeStyle

/** Incremented by MainActivity every time the app returns to the foreground (permission re-checks). */
val LocalResumeTick = staticCompositionLocalOf { 0 }

// ------------------------------------------------------------------------------------------
// Interaction
// ------------------------------------------------------------------------------------------

@Composable
fun Modifier.moteClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduce = LocalMoteStyle.current.reduceMotion
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduce) 0.97f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "press"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

// ------------------------------------------------------------------------------------------
// Background and screen scaffolding
// ------------------------------------------------------------------------------------------

@Composable
fun MoteBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val s = LocalMoteStyle.current
    Box(modifier.fillMaxSize().background(s.background)) {
        if (s.style == ThemeStyle.GLASS) {
            GlassBlobs(dark = s.dark)
        }
        content()
    }
}

@Composable
private fun GlassBlobs(dark: Boolean) {
    // Soft colour fields behind the translucent cards. The extra blur is applied on Android 12+,
    // older versions render the same radial gradients without the blur pass.
    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(36.dp, BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }
    val c1 = if (dark) Color(0xFF4F7CFF) else Color(0xFF8FB0FF)
    val c2 = if (dark) Color(0xFF9A4DFF) else Color(0xFFD6B0FF)
    val c3 = if (dark) Color(0xFF00C2A8) else Color(0xFF8FE5D2)
    Canvas(Modifier.fillMaxSize().then(blurModifier)) {
        val w = size.width
        val h = size.height
        fun blob(color: Color, cx: Float, cy: Float, r: Float) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = if (dark) 0.50f else 0.60f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r
                ),
                radius = r,
                center = Offset(cx, cy)
            )
        }
        blob(c1, w * 0.12f, h * 0.10f, w * 0.75f)
        blob(c2, w * 0.95f, h * 0.45f, w * 0.80f)
        blob(c3, w * 0.20f, h * 0.90f, w * 0.75f)
    }
}

@Composable
fun MoteIcon(
    @DrawableRes id: Int,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalMoteStyle.current.onSurface
) {
    Icon(
        painter = painterResource(id),
        contentDescription = null,
        modifier = modifier.size(size),
        tint = tint
    )
}

@Composable
fun MoteTopBar(title: String, onBack: (() -> Unit)?) {
    val s = LocalMoteStyle.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).moteClickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                MoteIcon(R.drawable.ic_back)
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        if (s.dotHeadings) {
            DotMatrixText(text = title, dot = 2.dp)
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = s.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MoteScreen(
    title: String,
    onBack: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        MoteTopBar(title = title, onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }
}

// ------------------------------------------------------------------------------------------
// Cards, text, buttons
// ------------------------------------------------------------------------------------------

@Composable
fun MoteCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val s = LocalMoteStyle.current
    var m = modifier.clip(s.cardShape).background(s.cardBrush, s.cardShape)
    val border: BorderStroke? = s.cardBorder
    if (border != null) {
        m = m.border(border, s.cardShape)
    }
    if (onClick != null) {
        m = m.moteClickable(onClick = onClick)
    }
    Column(m.padding(padding), content = content)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    val s = LocalMoteStyle.current
    Text(
        text = text.uppercase(),
        modifier = modifier.padding(top = 8.dp, start = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = s.subtle,
        letterSpacing = 1.5.sp
    )
}

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier, subtle: Boolean = false) {
    val s = LocalMoteStyle.current
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = if (subtle) s.subtle else s.onSurface
    )
}

@Composable
fun TitleText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.titleMedium,
        color = LocalMoteStyle.current.onSurface
    )
}

@Composable
fun MoteButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = false
) {
    val s = LocalMoteStyle.current
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = s.buttonShape,
            border = BorderStroke(1.dp, if (enabled) s.accent else s.outline)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) s.accent else s.subtle,
                textAlign = TextAlign.Center
            )
        }
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = s.buttonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = s.accent,
                contentColor = s.onAccent
            )
        ) {
            Text(text = text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun MoteChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val s = LocalMoteStyle.current
    val bg = if (selected) s.accent else Color.Transparent
    val fg = if (selected) s.onAccent else s.onSurface
    Box(
        modifier
            .clip(s.chipShape)
            .background(bg, s.chipShape)
            .border(1.dp, if (selected) s.accent else s.outline, s.chipShape)
            .moteClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) fg else s.subtle,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}

/** A horizontally scrollable row of chips. */
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val s = LocalMoteStyle.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = s.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = s.subtle)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
fun SliderRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    modifier: Modifier = Modifier,
    steps: Int = 0
) {
    val s = LocalMoteStyle.current
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = s.onSurface)
            Text(valueText, style = MaterialTheme.typography.bodyMedium, color = s.subtle)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps
        )
    }
}

enum class BadgeTone { INFO, WARN, OK }

@Composable
fun MoteBadge(text: String, tone: BadgeTone = BadgeTone.INFO, modifier: Modifier = Modifier) {
    val s = LocalMoteStyle.current
    val color = when (tone) {
        BadgeTone.INFO -> s.subtle
        BadgeTone.WARN -> Color(0xFFFF9F0A)
        BadgeTone.OK -> Color(0xFF30D158)
    }
    Text(
        text = text.uppercase(),
        modifier = modifier
            .border(1.dp, color, CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1
    )
}

/** An explanatory note, used for limitations and permission explanations. */
@Composable
fun NoteBox(text: String, modifier: Modifier = Modifier, tone: BadgeTone = BadgeTone.INFO) {
    val s = LocalMoteStyle.current
    val accent = when (tone) {
        BadgeTone.INFO -> s.outline
        BadgeTone.WARN -> Color(0xFFFF9F0A)
        BadgeTone.OK -> Color(0xFF30D158)
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(s.chipShape)
            .border(1.dp, accent.copy(alpha = 0.6f), s.chipShape)
            .padding(12.dp)
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = s.onSurface)
    }
}

@Composable
fun KeyValueRow(label: String, value: String, modifier: Modifier = Modifier) {
    val s = LocalMoteStyle.current
    Row(
        modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label,
            modifier = Modifier.weight(0.42f),
            style = MaterialTheme.typography.bodyMedium,
            color = s.subtle
        )
        Text(
            value,
            modifier = Modifier.weight(0.58f),
            style = MaterialTheme.typography.bodyMedium,
            color = s.onSurface,
            textAlign = TextAlign.End
        )
    }
}

@Composable
fun MeterBar(fraction: Float, modifier: Modifier = Modifier) {
    val s = LocalMoteStyle.current
    val f = fraction.coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(s.outline.copy(alpha = 0.25f))
    ) {
        Box(
            Modifier
                .fillMaxWidth(f)
                .fillMaxSize()
                .clip(CircleShape)
                .background(s.accent)
        )
    }
}

// ------------------------------------------------------------------------------------------
// Colour picking
// ------------------------------------------------------------------------------------------

val SwatchColors: List<Int> = listOf(
    0xFFFFFFFF.toInt(),
    0xFF000000.toInt(),
    0xFFFF3B30.toInt(),
    0xFFFF9500.toInt(),
    0xFFFFD60A.toInt(),
    0xFF30D158.toInt(),
    0xFF64D2FF.toInt(),
    0xFF0A84FF.toInt(),
    0xFFBF5AF2.toInt(),
    0xFFFF6B9D.toInt()
)

@Composable
fun ColorSwatches(
    selected: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    allowAuto: Boolean = false
) {
    val s = LocalMoteStyle.current
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (allowAuto) {
            MoteChip(text = "Auto", selected = selected == 0, onClick = { onPick(0) })
        }
        for (argb in SwatchColors) {
            val isSelected = selected == argb
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) s.accent else s.outline,
                        shape = CircleShape
                    )
                    .clickable { onPick(argb) }
            )
        }
    }
}
