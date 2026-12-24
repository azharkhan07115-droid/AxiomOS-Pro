package dev.vitreo.launcher.ui

import android.app.AlarmManager
import android.content.*
import android.os.BatteryManager
import android.os.PowerManager
import android.text.format.DateFormat
import androidx.compose.animation.core.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.vitreo.launcher.core.Appearance
import dev.vitreo.launcher.core.LockScreenGesture
import dev.vitreo.launcher.data.ControlCenterController
import dev.vitreo.launcher.data.SystemBridge
import dev.vitreo.launcher.graphics.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

/** Also used by the editor: one layout, the same type sizing, materials and privacy in both modes. */
@Composable
fun LockScreenSurface(home: Appearance, preview: Boolean, busy: Boolean, message: String?,
    onUnlock: () -> Unit, onSystemLock: () -> Unit, onCamera: () -> Unit, onEmergency: () -> Unit,
    onEditClock: (() -> Unit)? = null, onClockHeight: ((Float) -> Unit)? = null,
    editorHeader: (@Composable () -> Unit)? = null, onSystemUnlock: (() -> Unit)? = null,
    onNotification: (String) -> Unit = {}, onEditWidgets: (() -> Unit)? = null,
    onRemoveWidget: ((String) -> Unit)? = null) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var interactive by remember { mutableStateOf(context.getSystemService(PowerManager::class.java).isInteractive) }
    var saving by remember { mutableStateOf(context.getSystemService(PowerManager::class.java).isPowerSaveMode) }
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val initialBattery = remember(context) { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
    var battery by remember { mutableIntStateOf(((initialBattery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) * 100 /
        (initialBattery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)).coerceIn(0, 100)) }
    var charging by remember { mutableStateOf((initialBattery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0) }
    DisposableEffect(context, lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                interactive = c.getSystemService(PowerManager::class.java).isInteractive
                saving = c.getSystemService(PowerManager::class.java).isPowerSaveMode
                if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    battery = (intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale).coerceIn(0, 100)
                    charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                }
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED); addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF); addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver); lifecycle.removeObserver(observer) }
    }
    val options = home.lockScreen.presentation(home)
    val appearance = options.appearance(home).copy(reducedEffects = home.reducedEffects || saving || !interactive || !resumed)
    val cyber = appearance.themePreset == 1
    val active = resumed && interactive
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        while (active) { now = System.currentTimeMillis(); delay(60_000L - now % 60_000L) }
    }
    val frame by produceState<WallpaperFrame?>(null, appearance.usePhoto, appearance.palette, appearance.photoTransform) {
        value = withContext(Dispatchers.IO) { WallpaperStore(context).load(appearance.usePhoto, appearance.palette, appearance.photoTransform) }
    }
    val haptic = LocalHapticFeedback.current
    val metrics = LocalDensity.current
    var viewport by remember { mutableStateOf(Viewport()) }
    val ambient = cyberAmbientPhase(appearance, active)
    val background by produceState<android.graphics.Bitmap?>(null, frame, appearance.wallpaperDim, cyber, options.immersive, viewport.width, viewport.height) {
        val current = frame
        if (value != null) delay(100) // Coalesce editor dim changes; keep the previous frame visible.
        if (current != null && viewport.width > 1 && viewport.height > 1)
            value = withContext(Dispatchers.Default) { HomeBackground.render(current, appearance, viewport.width.toInt(), viewport.height.toInt(), metrics.density) }
    }
    val depthMask by produceState<android.graphics.Bitmap?>(null, options.depthEffect, frame) {
        value = null
        val source = frame?.sharp
        if (options.depthEffect && source != null)
            value = withTimeoutOrNull(5_000) { DepthWallpaper.mask(context, source) }
    }
    val foreground by produceState<android.graphics.Bitmap?>(null, depthMask, background) {
        value = null
        val mask = depthMask; val source = frame?.sharp; val backdrop = background
        if (options.depthEffect && mask != null && source != null && backdrop != null)
            value = withContext(Dispatchers.Default) {
                try { DepthWallpaper.foreground(mask, source, backdrop) }
                catch (_: RuntimeException) { null }
                catch (_: OutOfMemoryError) { null }
            }
    }
    var depthRoot by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var depthClock by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var clockRestBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val arrival = remember { Animatable(0f) }
    LaunchedEffect(interactive, resumed, background != null, home.reducedEffects, saving) {
        if (!interactive || background == null) arrival.snapTo(0f)
        else if (!resumed || appearance.reducedEffects) arrival.snapTo(1f)
        else arrival.animateTo(1f, spring(dampingRatio = 1f, stiffness = 300f))
    }
    val drag = remember { mutableFloatStateOf(0f) }
    var dragSettle by remember { mutableStateOf<Job?>(null) }
    val glassShaderReady = rememberGlassShaderReadiness { active && !busy && arrival.value >= .999f && drag.floatValue <= .001f }
    val scope = rememberCoroutineScope()
    // A dismissal request can open Android's credential entry directly. When the
    // fingerprint shortcut is enabled, let the native lock screen offer its sensors.
    val systemHandoff = onSystemUnlock.takeIf { options.showSystemUnlock }
    val onCurrentUnlock by rememberUpdatedState(systemHandoff ?: onUnlock)
    val unlockGesture = if (onEditClock != null) Modifier else Modifier.pointerInput(busy, appearance.reducedEffects) {
        val velocity = VelocityTracker()
        var distance = 0f
        fun settle() {
            dragSettle?.cancel()
            dragSettle = scope.launch {
                animate(drag.floatValue, 0f, animationSpec =
                    if (appearance.reducedEffects) tween(0) else spring(dampingRatio = 1f, stiffness = 500f)
                ) { value, _ -> drag.floatValue = value }
            }
        }
        detectVerticalDragGestures(
            onDragStart = {
                dragSettle?.cancel()
                distance = 0f
                velocity.resetTracking()
                drag.floatValue = 0f
            },
            onVerticalDrag = { change, delta ->
                if (!busy) {
                    change.consume()
                    distance = (distance - delta / metrics.density).coerceIn(0f, 300f)
                    velocity.addPosition(change.uptimeMillis, change.position)
                    drag.floatValue = distance
                }
            },
            onDragCancel = { settle() },
            onDragEnd = {
                if (!busy && LockScreenGesture.commits(distance, -velocity.calculateVelocity().y / metrics.density)) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCurrentUnlock()
                }
                settle()
            })
    }
    val controller = remember(context) { ControlCenterController(context) }
    var cameraId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(active, preview) {
        if (active && !preview) {
            cameraId = withContext(Dispatchers.IO) { controller.discoverTorch() }
            controller.start(cameraId)
        } else controller.stop()
    }
    DisposableEffect(controller) { onDispose { controller.stop() } }
    val device = controller.state
    val lockNotices = remember {
        SystemBridge.state.map { it.copy(media = dev.vitreo.launcher.data.NowPlaying()) }.distinctUntilChanged()
    }
    val bridge by lockNotices.collectAsState(initial = dev.vitreo.launcher.data.BridgeState())
    val notices = remember(bridge.notices) { dev.vitreo.launcher.data.lockNotices(bridge.notices) }
    val alarm = remember(now / 60_000) { context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime }
    var localMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) { localMessage = message }
    val palette = CyberColors.forFaction(appearance.cyberFaction)
    VitreoTheme(style = 2, preset = appearance.themePreset, appearance = appearance) {
        CompositionLocalProvider(LocalGlass provides GlassEnvironment(frame, viewport, appearance, drag, glassShaderReady), LocalCyberPhase provides ambient, LocalCyberPalette provides palette, LocalGlassContentColor provides Color.White) {
            Box(Modifier.fillMaxSize().background(Color(0xff101b2b)).onGloballyPositioned { depthRoot = it }.onSizeChanged {
                viewport = Viewport(it.width.toFloat(), it.height.toFloat())
            }.testTag("lock_screen")) {
                background?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1f + drag.floatValue / 4000f + (1f - arrival.value) * .025f; scaleY = scaleX
                    alpha = arrival.value
                }.testTag("lock_wallpaper"), contentScale = ContentScale.Crop) }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .40f), Color.Transparent, Color.Black.copy(alpha = .42f)))))
                if (cyber && options.immersive && active && !appearance.reducedEffects) CyberAmbient()
                Column(Modifier.fillMaxSize().windowInsetsPadding(if (appearance.homeStatusBar) WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom) else WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (editorHeader != null) editorHeader()
                    else if (appearance.homeStatusBar) LockScreenStatusBar(preview, onSystemLock, Modifier.graphicsLayer { alpha = arrival.value })
                    else Box(Modifier.fillMaxWidth().height(32.dp).testTag("lock_header"), contentAlignment = Alignment.Center) {
                        if (preview) TextButton(onClick = onSystemLock, modifier = Modifier.testTag("lock_close")) { Text("Close preview", color = Color.White) }
                        else IconButton(onClick = onSystemLock, modifier = Modifier.size(44.dp, 32.dp).testTag("lock_close")) {
                            StatusLock(Modifier.size(16.dp, 21.dp).testTag("lock_glyph"), "Use system lock screen", Color.White)
                        }
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(unlockGesture).testTag("lock_swipe").padding(horizontal = 22.dp)) {
                      val lockContentHeight = maxHeight
                      val tall = !cyber && options.clockHeight > 1.05f
                      var clockPixels by remember { mutableIntStateOf(0) }
                      var accessoryPixels by remember { mutableIntStateOf(0) }
                      val availableGap = with(metrics) { (maxHeight.toPx() - clockPixels - accessoryPixels).coerceAtLeast(0f).toDp() }
                      val accessoryGap by animateDpAsState(if ((options.widgetPlacement == 2 || options.widgetPlacement == 0 && tall) && clockPixels > 0 && accessoryPixels > 0) availableGap else 0.dp,
                          if (appearance.reducedEffects) tween(0) else tween(240), label = "Lock accessories position")
                      Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), enabled = onEditClock != null).heightIn(min = maxHeight).graphicsLayer {
                          translationY = (-drag.floatValue * .65f + (1f - arrival.value) * 16f) * metrics.density
                          alpha = arrival.value * (1f - drag.floatValue / 360f).coerceIn(.2f, 1f)
                      },
                          horizontalAlignment = Alignment.CenterHorizontally) {
                       Column(Modifier.onSizeChanged { clockPixels = it.height }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(22.dp))
                        if (options.showDate) Text(SimpleDateFormat(if (cyber) "EEEE, MMMM d" else "EEE MMM d", Locale.ENGLISH).format(Date(now)),
                            color = Color(options.clockColor), fontSize = 19.sp, fontWeight = FontWeight.Medium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        val canStretch = onClockHeight != null && !cyber && !appearance.iosClassic
                        val outline = RoundedCornerShape(16.dp)
                        Box(Modifier.fillMaxWidth().then(if (onEditClock != null)
                            Modifier.border(1.dp, Color.White.copy(alpha = .56f), outline) else Modifier)) {
                            LockClock(now, appearance, Modifier.fillMaxWidth()
                                .then(if (onEditClock != null) Modifier
                                    .clickable(onClickLabel = "Edit clock font and color", onClick = onEditClock)
                                    .testTag("lock_edit_clock") else Modifier)
                                .padding(bottom = if (canStretch) 12.dp else 0.dp)
                                .heightIn(max = (lockContentHeight - 56.dp).coerceAtLeast(92.dp))
                                .padding(vertical = 2.dp).onGloballyPositioned {
                                depthClock = it
                                depthRoot?.takeIf { root -> root.isAttached }?.let { root -> clockRestBounds = root.localBoundingBoxOf(it, clipBounds = false) }
                            })
                            if (canStretch) {
                                ClockResizeHandle(options.clockHeight, checkNotNull(onClockHeight), Modifier.align(Alignment.BottomEnd))
                            }
                        }
                       }
                       Spacer(Modifier.height(accessoryGap))
                       Column(Modifier.onSizeChanged { accessoryPixels = it.height }, horizontalAlignment = Alignment.CenterHorizontally) {
                        if (options.showBattery || options.showAlarm || onEditWidgets != null) {
                            Box(Modifier.fillMaxWidth().padding(top = 12.dp)
                                .then(if (onEditWidgets != null) Modifier.border(1.dp, Color.White.copy(alpha = .45f), RoundedCornerShape(18.dp))
                                    .clickable(onClickLabel = "Edit lock screen widgets", onClick = onEditWidgets) else Modifier)
                                .testTag("lock_widget_area")) {
                                if (!options.showBattery && !options.showAlarm) TextButton(onClick = { onEditWidgets?.invoke() },
                                    modifier = Modifier.align(Alignment.Center).heightIn(min = 54.dp).testTag("lock_add_widgets")) {
                                    Text("Add Widgets", color = Color.White)
                                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                                    val order = if (options.widgetsReversed) listOf("alarm", "battery") else listOf("battery", "alarm")
                                    order.filter { if (it == "battery") options.showBattery else options.showAlarm }.forEach { kind ->
                                        Box(Modifier.weight(1f).testTag("lock_widget:$kind")) {
                                            if (kind == "battery") LockAccessory(if (charging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryFull,
                                                "$battery%", "${if (charging) "Charging, " else ""}$battery percent battery", Modifier.fillMaxWidth(), battery, charging, saving)
                                            else LockAccessory(Icons.Outlined.Alarm,
                                                alarm?.let { DateFormat.getTimeFormat(context).format(Date(it)) } ?: "No alarm",
                                                alarm?.let { "Next alarm ${DateFormat.getTimeFormat(context).format(Date(it))}" } ?: "No alarm set", Modifier.fillMaxWidth())
                                            if (onRemoveWidget != null) IconButton(onClick = { onRemoveWidget(kind) },
                                                modifier = Modifier.align(Alignment.TopStart).size(32.dp).testTag("lock_remove_widget:$kind")) {
                                                Icon(Icons.Outlined.RemoveCircle, "Remove $kind widget", Modifier.size(20.dp), tint = Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(28.dp))
                        if (options.showNotifications && bridge.access && bridge.connected && notices.isNotEmpty()) {
                            LockNotificationCards(notices, Modifier.heightIn(max = minOf(240.dp,
                                (lockContentHeight - with(metrics) { clockPixels.toDp() } - 128.dp).coerceAtLeast(0.dp)))) {
                                if (!preview) onNotification(it) else localMessage = "Unlock to view notifications."
                            }
                        } else if (options.notificationCount && bridge.access && bridge.connected && notices.isNotEmpty()) {
                            GlassPanel(Modifier.fillMaxWidth().testTag("lock_notifications"), radius = 24f, tint = .22f) {
                                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                    LauncherSymbol(Icons.Outlined.NotificationsNone, null, tint = Color.White)
                                    Column(Modifier.padding(start = 12.dp)) {
                                        Text(if (notices.size == 1) "1 notification" else "${notices.size} notifications", color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text("Unlock to view", color = Color.White.copy(alpha = .7f), fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        if (cyber) Text("IDENTITY VERIFICATION // ANDROID", color = palette.cyan.copy(alpha = .7f),
                            fontFamily = CyberFont, fontSize = 12.sp, modifier = Modifier.padding(top = 22.dp))
                       }
                      }
                    }
                    if (onEditClock != null) Spacer(Modifier.height(96.dp)) else {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (systemHandoff != null) {
                            val fingerprint = remember(context) { context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FINGERPRINT) }
                            TextButton(onClick = systemHandoff, enabled = !busy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).then(unlockGesture).testTag("lock_system_unlock")) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(if (fingerprint) Icons.Outlined.Fingerprint else Icons.Outlined.Lock, null,
                                        Modifier.size(36.dp), tint = if (cyber) palette.cyan else Color.White)
                                    Text("Tap or swipe up for system unlock", color = Color.White, fontSize = 13.sp)
                                }
                            }
                        } else {
                            Icon(Icons.Outlined.KeyboardArrowUp, null, tint = Color.White.copy(alpha = .75f), modifier = Modifier.size(22.dp))
                            Text(if (cyber) "SWIPE ABOVE // AUTHENTICATE" else "Swipe up in the clock area", color = Color.White.copy(alpha = .8f), fontSize = 13.sp)
                        }
                    }
                    val notice = localMessage
                    if (notice != null) Text(notice, color = Color.White, fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp).testTag("lock_message"))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp).testTag("lock_shortcuts"), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        if (options.showFlashlight) LockShortcut(if (device.torchOn) Icons.Outlined.FlashlightOff else Icons.Outlined.FlashlightOn,
                            if (device.torchOn) "Turn flashlight off" else "Turn flashlight on", "lock_flashlight", active = device.torchOn) {
                            if (preview) localMessage = "Flashlight is available on the real lock screen."
                            else if (!controller.toggleTorch()) localMessage = "Flashlight is unavailable."
                        }
                        else Spacer(Modifier.size(54.dp))
                        TextButton(onClick = onEmergency, modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) { Text(if (preview) "Emergency preview" else "System / Emergency", color = Color.White.copy(alpha = .85f), fontSize = 13.sp) }
                        if (options.showCamera) LockShortcut(Icons.Outlined.PhotoCamera, "Secure camera", "lock_camera", onClick = onCamera)
                        else Spacer(Modifier.size(54.dp))
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 8.dp, bottom = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        TextButton(onClick = onUnlock, enabled = !busy, modifier = Modifier.testTag("lock_unlock")) {
                            Text(if (busy) "Continue on Android…" else "Use PIN or password", color = Color.White, fontSize = 14.sp)
                        }
                    }
                    }
                }
                if (options.depthEffect) foreground?.let { image ->
                    LockDepthLayer(image, depthClock, depthRoot, clockRestBounds,
                        scale = { 1f + drag.floatValue / 4000f + (1f - arrival.value) * .025f },
                        opacity = { arrival.value * (1f - drag.floatValue / 180f).coerceIn(0f, 1f) },
                        modifier = Modifier.matchParentSize().testTag("lock_depth_layer"))
                }
            }
        }
    }
}

@Composable
internal fun lockClockFont(cyber: Boolean, style: Int): FontFamily = remember(cyber, style) {
        if (style == 3) FontFamily.Serif
        else if (style == 4) FontFamily.Monospace
        else if (style == 5) FontFamily(androidx.compose.ui.text.font.Typeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)))
        else if (cyber && style != 1) CyberFont
        else if (!cyber && style == 0) FontFamily(androidx.compose.ui.text.font.Typeface(android.graphics.Typeface.create("sans-serif-rounded", android.graphics.Typeface.NORMAL)))
        else FontFamily.SansSerif
}

@Composable
private fun ClockResizeHandle(height: Float, onHeight: (Float) -> Unit, modifier: Modifier) {
    val currentHeight by rememberUpdatedState(height)
    val changeHeight by rememberUpdatedState(onHeight)
    val travel = with(LocalDensity.current) { 115.dp.toPx() }
    Spacer(modifier.size(48.dp).testTag("lock_clock_resize").semantics {
        contentDescription = "Clock height"
        progressBarRangeInfo = ProgressBarRangeInfo(height, 1f..2.4f)
        setProgress { changeHeight(it.coerceIn(1f, 2.4f)); true }
    }.pointerInput(travel) {
        var stretch = 1f
        detectVerticalDragGestures(
            onDragStart = { stretch = currentHeight },
            onVerticalDrag = { change, delta ->
                change.consume()
                stretch = (stretch + delta / travel).coerceIn(1f, 2.4f)
                changeHeight(stretch)
            },
        )
    }.drawWithCache {
        val right = size.width - 5.dp.toPx()
        val bottom = size.height - 5.dp.toPx()
        val radius = 9.dp.toPx()
        val corner = Path().apply {
            moveTo(right, bottom - 21.dp.toPx())
            lineTo(right, bottom - radius)
            quadraticTo(right, bottom, right - radius, bottom)
            lineTo(right - 21.dp.toPx(), bottom)
        }
        val outerStroke = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
        val innerStroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
        onDrawBehind {
            drawPath(corner, Color.Black.copy(alpha = .35f), style = outerStroke)
            drawPath(corner, Color.White, style = innerStroke)
        }
    })
}

@Composable
internal fun LockClock(now: Long, a: Appearance, modifier: Modifier) {
    val options = a.lockScreen.presentation(a)
    val cyber = a.themePreset == 1
    val locale = Locale.getDefault()
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val pattern = remember(locale, is24Hour) {
        DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hm").replace("a", "").trim()
    }
    val time = remember(now / 60_000L, pattern, locale) { SimpleDateFormat(pattern, locale).format(Date(now)) }
    val font = lockClockFont(cyber, options.clockStyle)
    val clockColor by animateColorAsState(Color(options.clockColor),
        if (LocalGlass.current.appearance.reducedEffects) tween(0) else tween(180), label = "Lock clock color")
    val weight = when (options.clockStyle) { 1 -> FontWeight.Light; 2 -> FontWeight.Bold; else -> FontWeight.SemiBold }
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val density = LocalDensity.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val available = (with(density) { maxWidth.toPx() } - 4f).coerceAtLeast(1f)
        fun typography(size: Float) = TextStyle(fontFamily = font, fontWeight = weight, fontSize = size.sp,
            lineHeight = (size * 1.2f).sp, letterSpacing = (-size * .025f).sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        // Measure the actual rendered style, including Android's nonlinear accessibility scaling.
        val size = remember(time, options.clockSize, font, weight, available, measurer) {
            fun fits(size: Float) = measurer.measure(time, typography(size), maxLines = 1, softWrap = false).size.width <= available
            if (fits(options.clockSize)) options.clockSize else {
                var low = 1f; var high = options.clockSize
                repeat(9) { val mid = (low + high) / 2; if (fits(mid)) low = mid else high = mid }
                low
            }
        }
        val shadow = Shadow(Color.Black.copy(alpha = .3f), Offset(0f, 3f), 18f)
        val glass = options.glassClock && !cyber && !a.opaquePanels
        val style = if (glass)
            typography(size).copy(brush = Brush.linearGradient(listOf(clockColor.copy(alpha = .75f), clockColor.copy(alpha = .28f), clockColor.copy(alpha = .62f))), shadow = shadow)
            else typography(size).copy(color = clockColor, shadow = shadow)
        // Scale one composed layer, so the glyph fill and its glass rim share geometry.
        Box(Modifier.fillMaxWidth()
            .layout { measurable, constraints ->
                val child = measurable.measure(constraints)
                val stretch = if (cyber) 1f else options.clockHeight
                val maxHeight = constraints.constrainHeight((child.height * 2.4f).roundToInt())
                // Allocate the whole drag range to the height that actually fits.
                // A capped preview must still respond when shrinking from maximum.
                val fraction = (stretch - 1f) / 1.4f
                val height = (child.height + (maxHeight - child.height) * fraction).roundToInt()
                val fittedStretch = if (child.height > 0) height.toFloat() / child.height else 1f
                layout(child.width, height) { child.placeRelativeWithLayer(0, (height - child.height) / 2) { scaleY = fittedStretch } }
            }.testTag("lock_clock_frame")) {
          BasicText(time, style = style, maxLines = 1, softWrap = false, modifier = Modifier.fillMaxWidth()
            .then(if (glass) Modifier.drawWithCache {
                val outline = measurer.measure(time, typography(size), maxLines = 1, softWrap = false,
                    constraints = androidx.compose.ui.unit.Constraints.fixedWidth(this.size.width.roundToInt()))
                val layerPaint = Paint()
                val layerBounds = androidx.compose.ui.geometry.Rect(Offset.Zero, this.size)
                val edge = .55.dp.toPx()
                val edgeOffsets = arrayOf(Offset(-edge, 0f), Offset(edge, 0f), Offset(0f, -edge), Offset(0f, edge))
                onDrawWithContent {
                    // Filled glyph silhouettes avoid stroking the overlapping contours
                    // inside bold/variable Android fonts (visible seams in 3, 4, etc.).
                    val canvas = drawContext.canvas
                    canvas.saveLayer(layerBounds, layerPaint)
                    val rimColor = clockColor.copy(alpha = .6f)
                    for (offset in edgeOffsets) {
                        drawText(outline, color = rimColor, topLeft = offset)
                    }
                    drawText(outline, color = Color.White, blendMode = BlendMode.DstOut)
                    canvas.restore()
                    drawContent()
                }
            } else Modifier).testTag("lock_clock"))
        }
    }
}

@Composable
private fun LockAccessory(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String, modifier: Modifier,
    batteryLevel: Int? = null, charging: Boolean = false, saving: Boolean = false) {
    if (!LocalCyber.current) {
        Row(modifier.heightIn(min = 54.dp)
            .clearAndSetSemantics { contentDescription = label }.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            if (batteryLevel != null) Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawArc(Color.White.copy(alpha = .18f), -90f, 360f, false, style = Stroke(2.dp.toPx()))
                    drawArc(if (saving) Color(0xffffd60a) else if (charging) Color(0xff30d158) else Color.White,
                        -90f, 360f * batteryLevel.coerceIn(0, 100) / 100, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
                StatusBattery(batteryLevel, charging, Modifier.size(20.dp, 10.dp), percentage = false, tint = Color.White, powerSave = saving)
            } else ControlSymbol(icon, null, Modifier.size(25.dp), Color.White)
            Text(value, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    GlassPanel(modifier.heightIn(min = 64.dp).clearAndSetSemantics { contentDescription = label }, radius = 22f, tint = .15f) {
        Row(Modifier.align(Alignment.Center).padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (batteryLevel != null) StatusBattery(batteryLevel, charging, percentage = false, tint = Color.White, powerSave = saving)
            else ControlSymbol(icon, null, Modifier.size(23.dp), tint = Color.White)
            Text(value, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LockShortcut(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tag: String,
    active: Boolean = false, onClick: () -> Unit) {
    val view = LocalView.current
    val click = { view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM); onClick() }
    val interactions = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed && !LocalGlass.current.appearance.reducedEffects) .90f else 1f,
        LauncherMotion.iconPress(), label = "Lock shortcut press")
    if (!LocalCyber.current) {
        IconButton(onClick = click, interactionSource = interactions, modifier = Modifier.size(54.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }.clip(CircleShape)
            .background(if (active) Color.White else Color.Black.copy(alpha = .25f)).border(.7.dp, Color.White.copy(alpha = .24f), CircleShape).testTag(tag)) {
            Icon(if (tag == "lock_camera") StatusSymbols.camera else StatusSymbols.flashlight, label, Modifier.size(25.dp), tint = if (active) Color.Black else Color.White)
        }
        return
    }
    GlassPanel(Modifier.size(54.dp), radius = 27f, interactive = true) {
        IconButton(onClick = click, interactionSource = interactions, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale.value; scaleY = scale.value }.testTag(tag)) {
            ControlSymbol(icon, label, Modifier.size(25.dp), tint = if (active) Color.Black else Color.White)
        }
    }
}
