package dev.podbridge.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type

// ───────────────────────────── Adaptive layout ─────────────────────────────

/** Widest a page's content gets; on tablets, foldables and landscape phones it is centred. */
val MaxContentWidth = 640.dp

/**
 * Fills the screen with [background], keeps content clear of side cut-outs and side
 * navigation bars in landscape, and centres it at [MaxContentWidth] on wide screens.
 */
@Composable
fun AdaptiveFrame(background: Color, fullBleed: Boolean = false, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(background), contentAlignment = Alignment.TopCenter) {
        if (fullBleed) content()
        else Box(
            Modifier.fillMaxHeight().widthIn(max = MaxContentWidth)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) { content() }
    }
}

// ───────────────────────────── Navigation bar ─────────────────────────────

@Composable
fun NavBar(title: String, backLabel: String?, onBack: (() -> Unit)?) {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 44.dp)) {
        if (onBack != null) {
            Row(
                Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBackIos, null, tint = p.accent, modifier = Modifier.size(18.dp))
                if (backLabel != null) Text(backLabel, style = Type.body, color = p.accent)
            }
        }
        Text(
            title, style = Type.headline, color = p.label, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = if (backLabel != null) 110.dp else 56.dp),
        )
    }
}

@Composable
fun LargeTitle(text: String, subtitle: String? = null) {
    val p = LocalPalette.current
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp)) {
        Text(text, style = Type.largeTitle, color = p.label, maxLines = 2)
        if (subtitle != null) Text(subtitle, style = Type.subhead, color = p.secondaryLabel)
    }
}

// ───────────────────────────── Grouped list ─────────────────────────────

@Composable
fun Section(
    header: String? = null,
    footer: String? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 18.dp)) {
        if (header != null) Text(
            header.uppercase(), style = Type.footnote, color = p.secondaryLabel,
            modifier = Modifier.padding(start = 16.dp, bottom = 7.dp),
        )
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.card)
                .alpha(if (enabled) 1f else 0.45f),
            content = content,
        )
        if (footer != null) Text(
            footer, style = Type.footnote, color = p.secondaryLabel,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp),
        )
    }
}

@Composable
fun Divider(inset: Dp = 16.dp) {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().padding(start = inset).height(0.5.dp).background(p.separator))
}

@Composable
fun IconTile(icon: ImageVector, color: Color) {
    Box(
        Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(color),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(19.dp)) }
}

@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconColor: Color = LocalPalette.current.accent,
    subtitle: String? = null,
    value: String? = null,
    chevron: Boolean = false,
    enabled: Boolean = true,
    titleColor: Color = LocalPalette.current.label,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(if (pressed) p.cardPressed else Color.Transparent, label = "rowPress")
    Row(
        modifier.fillMaxWidth().heightIn(min = 46.dp).background(bg)
            .then(
                if (onClick != null && enabled) Modifier.clickable(interaction, indication = null, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconTile(icon, iconColor)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.body, color = titleColor)
            if (subtitle != null) Text(subtitle, style = Type.footnote, color = p.secondaryLabel)
        }
        // Shares the width with the title so long values (or large text) never squeeze the title.
        if (value != null) Text(
            value, style = Type.body, color = p.secondaryLabel, maxLines = 1, textAlign = TextAlign.End,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).padding(start = 12.dp),
        )
        trailing?.invoke()
        if (chevron) Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = p.tertiaryLabel,
            modifier = Modifier.padding(start = 4.dp).size(22.dp),
        )
    }
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    iconColor: Color = LocalPalette.current.accent,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    ListRow(
        title = title, icon = icon, iconColor = iconColor, subtitle = subtitle, enabled = enabled,
        onClick = { onCheckedChange(!checked) },
        trailing = { PodSwitch(checked, onCheckedChange, enabled) },
    )
}

@Composable
fun CheckRow(title: String, checked: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    ListRow(title = title, enabled = enabled, onClick = onClick, trailing = {
        if (checked) Icon(Icons.Default.Check, null, tint = p.accent, modifier = Modifier.size(20.dp))
    })
}

/** iOS-style switch: 51×31 track, springy thumb, haptic tick. */
@Composable
fun PodSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val track by animateColorAsState(if (checked) p.green else p.fill, label = "track")
    val x by animateDpAsState(
        if (checked) 22.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow), label = "thumb",
    )
    Box(
        Modifier.size(width = 51.dp, height = 31.dp).clip(CircleShape).background(track)
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            },
    ) {
        Box(
            Modifier.offset(x = x, y = 2.dp).size(27.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(Color.White)
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PodSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    startLabel: String? = null,
    endLabel: String? = null,
    enabled: Boolean = true,
) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        val colors = SliderDefaults.colors(
            thumbColor = Color.White, activeTrackColor = p.accent, inactiveTrackColor = p.fill,
        )
        Slider(
            value = value, onValueChange = onValueChange, onValueChangeFinished = onValueChangeFinished,
            enabled = enabled,
            colors = colors,
            thumb = {
                Box(Modifier.size(28.dp).shadow(4.dp, CircleShape).clip(CircleShape).background(Color.White))
            },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state, modifier = Modifier.height(4.dp), colors = colors,
                    drawStopIndicator = null, thumbTrackGapSize = 0.dp,
                )
            },
        )
        if (startLabel != null || endLabel != null) Row(Modifier.fillMaxWidth()) {
            Text(startLabel ?: "", style = Type.footnote, color = p.secondaryLabel, modifier = Modifier.weight(1f))
            Text(endLabel ?: "", style = Type.footnote, color = p.secondaryLabel)
        }
    }
}

// ───────────────────────────── Segmented noise control ─────────────────────────────

data class Segment<T>(val value: T, val label: String, val icon: @Composable (Color) -> Unit)

/** A sliding-pill segmented control with an icon above each label. */
@Composable
fun <T> IconSegmented(
    segments: List<Segment<T>>,
    selected: T?,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val index = segments.indexOfFirst { it.value == selected }
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(14.dp)).background(p.fill.copy(alpha = 0.18f)).padding(3.dp)
    ) {
        val w = maxWidth / segments.size
        val x by animateDpAsState(
            w * index.coerceAtLeast(0),
            animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "pill",
        )
        val density = androidx.compose.ui.platform.LocalDensity.current
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val labelScale = remember(segments, w, density) {
            val widest = segments.flatMap { it.label.split(' ') }
                .maxOfOrNull { measurer.measure(it, Type.captionBold, softWrap = false).size.width } ?: 0
            val room = with(density) { (w - 8.dp).toPx() }
            if (widest <= 0) 1f else (room / widest).coerceIn(0.5f, 1f)
        }
        var rowHeight by remember { androidx.compose.runtime.mutableStateOf(78.dp) }
        if (index >= 0) Box(
            Modifier.offset(x = x).width(w).height(rowHeight).shadow(2.dp, RoundedCornerShape(11.dp))
                .clip(RoundedCornerShape(11.dp)).background(if (p.dark) Color(0xFF3A3A3C) else Color.White)
        )
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                .onSizeChanged { rowHeight = with(density) { it.height.toDp() } },
        ) {
            segments.forEachIndexed { i, seg ->
                val isSel = i == index
                val tint = if (isSel) p.accent else p.secondaryLabel
                Column(
                    Modifier.weight(1f).heightIn(min = 78.dp).fillMaxHeight().clip(RoundedCornerShape(11.dp))
                        .clickable(remember { MutableInteractionSource() }, indication = null, enabled = enabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSelect(seg.value)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { seg.icon(tint) }
                    Spacer(Modifier.height(6.dp))
                    // One word per line; all labels share a size that fits the longest word, so
                    // small screens or large text shrink them instead of breaking "Transparency".
                    val style = if (isSel) Type.captionBold else Type.caption
                    Text(
                        seg.label.replace(' ', '\n'),
                        style = style.copy(fontSize = style.fontSize * labelScale),
                        color = if (isSel) p.label else p.secondaryLabel, textAlign = TextAlign.Center,
                        softWrap = false, maxLines = 2,
                    )
                }
            }
        }
    }
}

// ───────────────────────────── Battery ring ─────────────────────────────

@Composable
fun BatteryRing(label: String, level: Int?, charging: Boolean, size: Dp = 64.dp, center: @Composable () -> Unit) {
    val p = LocalPalette.current
    val progress by animateFloatAsState((level ?: 0) / 100f, animationSpec = spring(stiffness = Spring.StiffnessVeryLow), label = "ring")
    val color = when {
        level == null -> p.gray
        charging -> p.green
        level <= 20 -> p.red
        else -> p.green
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(size)) {
                val stroke = 5.dp.toPx()
                val inset = stroke / 2
                drawArc(p.fill, 0f, 360f, false, topLeft = Offset(inset, inset),
                    size = Size(this.size.width - stroke, this.size.height - stroke), style = Stroke(stroke))
                drawArc(color, -90f, 360f * progress, false, topLeft = Offset(inset, inset),
                    size = Size(this.size.width - stroke, this.size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
            }
            center()
            if (charging) Box(
                Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(p.card),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Bolt, null, tint = p.green, modifier = Modifier.size(15.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Text(level?.let { "$it%" } ?: "—", style = Type.headline, color = p.label)
        Text(label, style = Type.footnote, color = p.secondaryLabel)
    }
}

// ───────────────────────────── Buttons ─────────────────────────────

@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, color: Color = LocalPalette.current.accent, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "btn")
    Box(
        modifier.fillMaxWidth().heightIn(min = 52.dp)
            .graphicsScale(scale)
            .clip(RoundedCornerShape(14.dp)).background(color)
            .clickable(interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.headline, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
}

fun Modifier.graphicsScale(s: Float) = this.graphicsLayer { scaleX = s; scaleY = s }

val ScreenPadding = PaddingValues(bottom = 40.dp)
