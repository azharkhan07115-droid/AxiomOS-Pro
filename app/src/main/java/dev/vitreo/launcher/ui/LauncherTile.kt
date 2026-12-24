@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package dev.vitreo.launcher.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import dev.vitreo.launcher.core.HomeEntry
import dev.vitreo.launcher.data.AppCatalog
import dev.vitreo.launcher.data.AppRecord
import kotlinx.coroutines.launch
import kotlin.math.sin

fun entryLabel(entry: HomeEntry, apps: Map<String, AppRecord>): String = when (entry) {
    is HomeEntry.Folder -> entry.title
    is HomeEntry.App -> apps[entry.id]?.label ?: entry.id.substringBefore('/').substringAfterLast('.')
}

internal val LocalAppCatalog = staticCompositionLocalOf<AppCatalog?> { null }

@Composable
private fun systemArtwork(app: AppRecord?): Pair<android.graphics.Bitmap, android.graphics.Bitmap?>? {
    app ?: return null
    if (app.icon != null) return app.icon to app.monochromeIcon
    val catalog = LocalAppCatalog.current ?: return null
    val artwork = remember(catalog, app) { mutableStateOf(catalog.cachedArtwork(app)) }
    LaunchedEffect(catalog, app) {
        if (artwork.value == null) artwork.value = catalog.loadArtwork(app)
    }
    return artwork.value
}

@Composable
fun EntryIcon(entry: HomeEntry, apps: Map<String, AppRecord>, size: Dp, modifier: Modifier = Modifier) {
    val appearance = LocalGlass.current.appearance
    val cyber = LocalCyber.current
    val palette = LocalCyberPalette.current
    val shape = if (cyber) CyberShape else IconShape
    val inDock = LocalInDock.current
    val hasBackplate = !inDock || !cyber
    Box(modifier.size(size).testTag("icon_art:${entry.id}").then(
        if (hasBackplate) Modifier.shadow(size * .05f, shape, ambientColor = Color.Black.copy(alpha = .2f),
            spotColor = Color.Black.copy(alpha = .22f)).clip(shape)
            .then(if (cyber) Modifier.background(palette.panel).border(1.dp, palette.structural.copy(alpha = .7f), shape) else Modifier)
        else Modifier.clip(shape)
    )) {
        if (entry is HomeEntry.Folder) {
            GlassPanel(Modifier.fillMaxSize(), radius = size.value * .235f, tint = if (appearance.iosClassic) .38f else .18f) {}
            Column(Modifier.fillMaxSize().padding(size * .10f), verticalArrangement = Arrangement.SpaceEvenly) {
                repeat(3) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        repeat(3) { column ->
                            val id = entry.apps.getOrNull(row * 3 + column)
                            val cell = size * .22f
                            if (id == null) Spacer(Modifier.size(cell))
                            else EntryIcon(HomeEntry.App(id), apps, cell)
                        }
                    }
                }
            }
        } else {
            val app = apps[entry.id]
            val external = if (appearance.iconOverrides[entry.id]?.isTheme == true) null else packIcon(entry.id)
            val override = appearance.iconOverrides[entry.id]
            val themeKind = override?.takeIf { it.isTheme }?.drawable
            val bundled = if (cyber) cyberArtwork(themeKind ?: commonIconKind(app?.packageName.orEmpty())) else null
            val kind = themeKind ?: if (appearance.iosIcons) commonIconKind(app?.packageName.orEmpty()) else null
            val style = if (appearance.iosClassic) 0 else appearance.iconStyle
            val artwork = if (external == null && (if (cyber) bundled == null else kind == null))
                systemArtwork(app) else null
            if (external != null) {
                Image(external.asImageBitmap(), null, Modifier.fillMaxSize().padding(if (cyber) size * .08f else 0.dp)
                    .testTag("external_icon:${entry.id}"), contentScale = ContentScale.Fit)
            } else if (cyber) {
                if (bundled != null) {
                    Image(painterResource(bundled), null, Modifier.fillMaxSize().padding(size * .08f)
                        .then(if (themeKind != null) Modifier.testTag("theme_icon:${entry.id}:$themeKind") else Modifier),
                        colorFilter = ColorFilter.tint(palette.cyan))
                } else if (artwork != null) {
                    Canvas(Modifier.fillMaxSize()) {
                        val strokeW = 1.dp.toPx()
                        val tickLen = 6.dp.toPx()
                        drawLine(palette.structural.copy(alpha = .18f), Offset(this.size.width * .22f, 0f), Offset(this.size.width * .22f, this.size.height), strokeW)
                        drawLine(palette.structural.copy(alpha = .18f), Offset(this.size.width * .78f, 0f), Offset(this.size.width * .78f, this.size.height), strokeW)
                        drawLine(palette.accent.copy(alpha = .65f), Offset(2.dp.toPx(), 2.dp.toPx()), Offset(2.dp.toPx() + tickLen, 2.dp.toPx()), strokeW)
                        drawLine(palette.accent.copy(alpha = .65f), Offset(2.dp.toPx(), 2.dp.toPx()), Offset(2.dp.toPx(), 2.dp.toPx() + tickLen), strokeW)
                        drawLine(palette.info.copy(alpha = .65f), Offset(this.size.width - 2.dp.toPx() - tickLen, this.size.height - 2.dp.toPx()), Offset(this.size.width - 2.dp.toPx(), this.size.height - 2.dp.toPx()), strokeW)
                        drawLine(palette.info.copy(alpha = .65f), Offset(this.size.width - 2.dp.toPx(), this.size.height - 2.dp.toPx() - tickLen), Offset(this.size.width - 2.dp.toPx(), this.size.height - 2.dp.toPx()), strokeW)
                    }
                    Image(artwork.first.asImageBitmap(), null, Modifier.fillMaxSize().padding(size * .14f), contentScale = ContentScale.Fit)
                } else {
                    Icon(Icons.Outlined.Android, null, Modifier.align(Alignment.Center).size(size * .6f), tint = palette.cyan)
                }
            } else if (kind != null) {
                IosAppIcon(kind, style, Color(appearance.tintColor), Modifier.fillMaxSize()
                    .then(if (themeKind != null) Modifier.testTag("theme_icon:${entry.id}:$themeKind") else Modifier))
            } else {
                val monochrome = artwork?.second?.takeIf { style != 0 }
                if (monochrome != null) {
                    if (style == 3) GlassPanel(Modifier.fillMaxSize(), radius = size.value * .25f, tint = .08f) {}
                    else Box(Modifier.fillMaxSize().background(Color(0xff1e2229)))
                    val ink = if (style == 2) Color(appearance.tintColor) else Color.White
                    Image(monochrome.asImageBitmap(), null, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(ink))
                } else {
                    Box(Modifier.fillMaxSize().background(Color.White))
                    val original = artwork?.first
                    if (original != null) Image(original.asImageBitmap(), null, Modifier.fillMaxSize())
                    else Icon(Icons.Outlined.Android, null, Modifier.size(size * .58f).align(Alignment.Center),
                        tint = Color(0xff7c8999))
                }
            }
        }
        if (cyber && dev.vitreo.launcher.core.CYBER_EFFECT_TIER_PIPS in appearance.cyberNightEffects && entry is HomeEntry.App) {
            val tier = (entry.id.hashCode().ushr(1)) % 5
            val tierColor = when (tier) {
                0 -> Color(0xffcfd8dc)
                1 -> Color(0xff00ff66)
                2 -> palette.cyan
                3 -> Color(0xffbc55ff)
                else -> palette.accent
            }
            Spacer(Modifier.align(Alignment.TopStart).size(size * .28f).drawWithCache {
                val w = this.size.width
                val h = this.size.height
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(0f, h)
                    close()
                }
                val startLine = Offset(w * .12f, h * .88f)
                val endLine = Offset(w * .88f, h * .12f)
                val dotCenter = Offset(w * .28f, h * .28f)
                val strokeW = 1.dp.toPx()
                val dotR = 1.2.dp.toPx()
                val fill = tierColor.copy(alpha = .92f)
                onDrawBehind {
                    drawPath(path, fill)
                    drawLine(Color.Black.copy(alpha = .6f), startLine, endLine, strokeW)
                    drawCircle(Color.White, dotR, dotCenter)
                }
            })
        }
    }
}

@Composable
fun LauncherTile(entry: HomeEntry, apps: Map<String, AppRecord>, iconSize: Dp, labels: Boolean,
    modifier: Modifier = Modifier, editing: Boolean = false, dragging: Boolean = false,
    onClick: (Rect?) -> Unit, onActions: (Rect?) -> Unit, onBounds: (Rect) -> Unit = {}, onRemove: (() -> Unit)? = null, groupingHover: Boolean = false, groupingTarget: Boolean = false) {
    val appearance = LocalGlass.current.appearance
    val cyber = LocalCyber.current
    val isJiggling = editing && !dragging && !appearance.reducedEffects && !cyber
    val hash = entry.id.hashCode()
    val angle: State<Float>
    val jitterX: State<Float>
    val jitterY: State<Float>
    if (isJiggling) {
        val jiggleTransition = rememberInfiniteTransition(label = "jiggle")
        val duration = 135 + (hash.ushr(1) % 35)
        val angleRange = if (hash % 2 == 0) 2.2f else -2.2f
        angle = jiggleTransition.animateFloat(
            initialValue = -angleRange,
            targetValue = angleRange,
            animationSpec = infiniteRepeatable(tween(duration, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "iconAngle"
        )
        val xOffset = if (hash % 3 == 0) .55f else -.55f
        jitterX = jiggleTransition.animateFloat(
            initialValue = -xOffset,
            targetValue = xOffset,
            animationSpec = infiniteRepeatable(tween(duration + 18, easing = LinearEasing), RepeatMode.Reverse),
            label = "iconJitterX"
        )
        val yOffset = if (hash % 4 == 0) .42f else -.42f
        jitterY = jiggleTransition.animateFloat(
            initialValue = -yOffset,
            targetValue = yOffset,
            animationSpec = infiniteRepeatable(tween(duration - 14, easing = LinearEasing), RepeatMode.Reverse),
            label = "iconJitterY"
        )
    } else {
        angle = rememberUpdatedState(0f)
        jitterX = rememberUpdatedState(0f)
        jitterY = rememberUpdatedState(0f)
    }
    val label = entryLabel(entry, apps)
    val palette = LocalCyberPalette.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    var iconBounds by remember { mutableStateOf<Rect?>(null) }
    val glitchTrigger = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(pressed) {
        if (pressed && cyber && dev.vitreo.launcher.core.CYBER_EFFECT_PRESS_GLITCH in appearance.cyberNightEffects) {
            glitchTrigger.snapTo(1f)
        } else if (!pressed && glitchTrigger.value > 0f) {
            glitchTrigger.animateTo(0f, tween(180, easing = LinearEasing))
        }
    }
    val scale = animateFloatAsState(if (pressed && !editing && !appearance.reducedEffects) (if (cyber) .97f else .92f) else 1f,
        if (appearance.reducedEffects) tween(0) else if (cyber) tween(90) else LauncherMotion.iconPress(), label = "icon press")
    val groupScale by animateFloatAsState(if (groupingTarget) 1.13f else if (groupingHover) 1.06f else 1f,
        if (appearance.reducedEffects) tween(0) else spring(dampingRatio = .86f, stiffness = 550f), label = "folder drop target")
    val contentColor = LocalGlassContentColor.current
    Column(modifier.onGloballyPositioned { onBounds(it.boundsInRoot()) }
        .semantics {
            if (!labels) contentDescription = label
            if (entry is HomeEntry.App && apps[entry.id] == null) stateDescription = "Unavailable"
        }.combinedClickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = {
            if (cyber && dev.vitreo.launcher.core.CYBER_EFFECT_PRESS_GLITCH in appearance.cyberNightEffects) {
                coroutineScope.launch {
                    glitchTrigger.snapTo(1f)
                    glitchTrigger.animateTo(0f, tween(160, easing = LinearEasing))
                }
            }
            onClick(iconBounds)
        },
            onLongClickLabel = "Actions for $label", onLongClick = if (editing) null else ({ onActions(iconBounds) }))
        .alpha(if (dragging) 0f else if (entry is HomeEntry.App && apps[entry.id] == null) .5f else 1f)
        .padding(top = 7.dp, bottom = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.onGloballyPositioned { iconBounds = it.boundsInRoot() }.graphicsLayer {
            translationX = if (groupingHover) 0f else jitterX.value.dp.toPx()
            translationY = if (groupingHover) 0f else jitterY.value.dp.toPx()
            rotationZ = if (groupingHover) 0f else angle.value
            scaleX = scale.value * groupScale
            scaleY = scale.value * groupScale
        }) {
            EntryIcon(entry, apps, iconSize)
            val glitch = if (pressed) 1f else glitchTrigger.value
            if (cyber && dev.vitreo.launcher.core.CYBER_EFFECT_PRESS_GLITCH in appearance.cyberNightEffects && (pressed || glitch > 0f)) {
                val glitchOffset = 3.5.dp * glitch
                Box(Modifier.matchParentSize().offset(x = -glitchOffset, y = -1.dp).clip(CyberShape)
                    .background(palette.red.copy(alpha = .42f * glitch)))
                Box(Modifier.matchParentSize().offset(x = glitchOffset, y = 1.dp).clip(CyberShape)
                    .background(palette.cyan.copy(alpha = .38f * glitch)))
                Box(Modifier.matchParentSize().clip(CyberShape)
                    .background(palette.accent.copy(alpha = .22f * glitch)))
                Canvas(Modifier.matchParentSize().clip(CyberShape)) {
                    val sliceY = this.size.height * (.35f + .3f * sin(glitch * 14f))
                    drawRect(Color.White.copy(alpha = .5f * glitch), Offset(0f, sliceY), Size(this.size.width, 2.5.dp.toPx()))
                }
            } else if (pressed && !editing && !appearance.reducedEffects) {
                Box(Modifier.matchParentSize().clip(if (cyber) CyberShape else IconShape)
                    .background(Color.Black.copy(alpha = if (cyber) .10f else .16f)))
            }
            if (groupingHover) Box(Modifier.matchParentSize().border(if (groupingTarget) 3.dp else 1.dp,
                if (cyber) palette.cyan else Color.White.copy(alpha = if (groupingTarget) .95f else .5f),
                if (cyber) CyberShape else IconShape).testTag(if (groupingTarget) "folder_drop_ready" else "folder_drop_hover"))
            if (editing && onRemove != null) Box(Modifier.offset((-5).dp, (-5).dp).size(23.dp)
                .background(Color(0xffd5d7db), CircleShape).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Remove, "Remove $label", Modifier.size(17.dp), tint = Color(0xff303238))
            }
        }
        if (labels) Text(label, Modifier.fillMaxWidth().padding(top = 6.dp, start = 1.dp, end = 1.dp)
            .then(if (cyber) Modifier.background(palette.background.copy(alpha = .86f), androidx.compose.foundation.shape.CutCornerShape(3.dp))
                .padding(horizontal = 3.dp, vertical = 1.dp) else Modifier),
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            style = TextStyle(fontSize = 12.sp, lineHeight = if (cyber) TextUnit.Unspecified else 14.sp, color = contentColor, fontFamily = if (cyber) CyberFont else null,
                shadow = if (contentColor == Color.White) Shadow(Color.Black.copy(alpha = .6f), blurRadius = 6f) else null))
    }
}
