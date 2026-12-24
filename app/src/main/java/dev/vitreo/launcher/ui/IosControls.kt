package dev.vitreo.launcher.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlin.math.*

/** Keep Material's keyboard, accessibility and drag handling, with an iOS-sized track and thumb. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IosSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f, enabled: Boolean = true, onDark: Boolean = false) {
    val cyber = LocalCyber.current
    val thumbShape = if (cyber) CyberShape else CircleShape
    val active = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = .25f)
    val inactive = if (onDark) Color.White.copy(alpha = .22f) else MaterialTheme.colorScheme.onSurface.copy(alpha = .13f)
    val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    Slider(value, onChange, modifier.heightIn(min = 44.dp), enabled = enabled, valueRange = valueRange,
        thumb = {
            Box(Modifier.size(27.dp).shadow(if (enabled && !cyber) 3.dp else 0.dp, thumbShape)
                .background(if (cyber) active else if (enabled) Color.White else Color(0xffdedee3), thumbShape)
                .border(.5.dp, Color.Black.copy(alpha = .08f), thumbShape))
        }, track = {
            Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                val y = size.height / 2f
                drawLine(inactive, Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
                drawLine(active, Offset(0f, y), Offset(size.width * fraction, y), 4.dp.toPx(), StrokeCap.Round)
            }
        })
}

/** Continuous corners, independent of the Android device's adaptive icon mask.
 * 192-point superellipse provides smooth G2-like continuous curvature without polygonal faceting. */
object IconShape : Shape {
    private const val STEPS = 192
    private val UNIT_X = FloatArray(STEPS + 1)
    private val UNIT_Y = FloatArray(STEPS + 1)
    private val pathCache = object : LinkedHashMap<Long, Path>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Path>?): Boolean = size > 16
    }

    init {
        for (index in 0..STEPS) {
            val angle = index * 2.0 * PI / STEPS
            val x = cos(angle); val y = sin(angle)
            UNIT_X[index] = (1.0 + sign(x) * abs(x).pow(.42)).toFloat()
            UNIT_Y[index] = (1.0 + sign(y) * abs(y).pow(.42)).toFloat()
        }
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val key = (size.width.toRawBits().toLong() shl 32) or (size.height.toRawBits().toLong() and 0xffffffffL)
        val cached = synchronized(pathCache) { pathCache[key] }
        if (cached != null) return Outline.Generic(cached)
        val halfW = size.width * .5f
        val halfH = size.height * .5f
        val path = Path().apply {
            moveTo(halfW * UNIT_X[0], halfH * UNIT_Y[0])
            for (index in 1..STEPS) {
                lineTo(halfW * UNIT_X[index], halfH * UNIT_Y[index])
            }
            close()
        }
        synchronized(pathCache) { pathCache[key] = path }
        return Outline.Generic(path)
    }
}

@Composable
fun IosSwitch(checked: Boolean, enabled: Boolean = true) {
    val cyber = LocalCyber.current
    val palette = LocalCyberPalette.current
    val shape = if (cyber) CyberShape else CircleShape
    val reduced = LocalGlass.current.appearance.reducedEffects
    val x by animateDpAsState(if (checked) 22.dp else 2.dp,
        if (reduced) tween(0) else spring(dampingRatio = 1f, stiffness = 750f), label = "switch")
    Box(Modifier.size(51.dp, 31.dp).clip(shape).background(
        if (checked) (if (cyber) palette.accent else Color(0xff34c759)).copy(alpha = if (enabled) 1f else .45f)
        else MaterialTheme.colorScheme.onSurface.copy(alpha = .15f))) {
        Box(Modifier.offset { IntOffset(x.roundToPx(), 2.dp.roundToPx()) }.size(27.dp).shadow(if (cyber) 0.dp else 2.dp, shape)
            .background(if (cyber) palette.cyan else Color.White, shape))
    }
}

@Composable
fun IosGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (LocalCyber.current) { CyberPanel(modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth(), content = content) }; return }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(if (LocalGlass.current.appearance.iosClassic) 10.dp else 22.dp))
        .background(MaterialTheme.colorScheme.surface), content = content)
}

@Composable
fun IosRow(title: String, detail: String? = null, enabled: Boolean = true,
           destructive: Boolean = false, onClick: (() -> Unit)? = null) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (pressed) .07f else 0f))
        .then(if (onClick != null) Modifier.clickable(interactions, null, enabled = enabled, onClick = onClick) else Modifier)
        .heightIn(min = 52.dp).padding(horizontal = 17.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = if (LocalGlass.current.appearance.iosClassic) 17.sp else 16.sp,
            color = if (destructive) Color(0xffff453a) else MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else .45f))
        detail?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp).padding(start = 8.dp)) }
        if (onClick != null) LauncherSymbol(Icons.Outlined.ChevronRight, null, Modifier.size(19.dp).padding(start = 3.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .5f))
    }
}

@Composable
fun IosToggleRow(title: String, checked: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier,
                 onChange: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
        .heightIn(min = 54.dp).padding(horizontal = 17.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).padding(end = 12.dp).alpha(if (enabled) 1f else .5f), fontSize = 16.sp)
        IosSwitch(checked, enabled)
    }
}

@Composable
fun IosDivider() {
    HorizontalDivider(Modifier.padding(start = 17.dp), thickness = .5.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = .1f))
}

@Composable
fun IosSectionLabel(text: String) {
    val palette = LocalCyberPalette.current
    Text(text.uppercase(), Modifier.padding(start = 17.dp, top = 24.dp, bottom = 8.dp),
        color = if (LocalCyber.current) palette.structural else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, letterSpacing = .4.sp)
}

@Composable
fun IosSegmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val cyber = LocalCyber.current
    val palette = LocalCyberPalette.current
    val shape = if (cyber) CyberShape else RoundedCornerShape(11.dp)
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val progress = animateFloatAsState(selected.toFloat(),
        if (LocalGlass.current.appearance.reducedEffects) tween(0) else spring(dampingRatio = .85f, stiffness = 650f), label = "segment")
    BoxWithConstraints(modifier.fillMaxWidth().clip(shape)
        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = .07f)).padding(3.dp)) {
        val segmentWidth = maxWidth / options.size
        Box(Modifier.matchParentSize().graphicsLayer {
            translationX = direction * segmentWidth.toPx() * progress.value.coerceIn(0f, (options.size - 1).toFloat())
        }.padding(end = segmentWidth * (options.size - 1))
            .shadow(if (cyber) 0.dp else 1.dp, shape).background(if (cyber) palette.cyan.copy(alpha = .18f) else MaterialTheme.colorScheme.surface, shape))
        Row(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, title ->
            Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                .selectable(selected = selected == index, role = Role.Tab, onClick = { onSelect(index) })
                .padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text(title, fontSize = 12.sp, fontWeight = if (selected == index) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
        }
    }
}
