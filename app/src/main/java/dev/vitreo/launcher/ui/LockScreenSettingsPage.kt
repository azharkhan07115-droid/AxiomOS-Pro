package dev.vitreo.launcher.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import dev.vitreo.launcher.core.Appearance
import dev.vitreo.launcher.core.LockScreenSettings
import dev.vitreo.launcher.core.WALLPAPER_NAMES
import dev.vitreo.launcher.graphics.HomeBackground
import dev.vitreo.launcher.graphics.WallpaperFrame
import dev.vitreo.launcher.graphics.WallpaperStore
import dev.vitreo.launcher.lock.LockScreenActivity
import dev.vitreo.launcher.lock.LockScreenRuntime
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun LockScreenSettingsPage(a: Appearance, onAppearance: (Appearance) -> Unit, onSetHome: () -> Unit) {
    val context = LocalContext.current
    val enabled by LockScreenRuntime.enabled.collectAsState()
    val options = a.lockScreen
    var error by remember { mutableStateOf<String?>(null) }
    var idleChoice by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    fun change(value: LockScreenSettings) { onAppearance(a.copy(lockScreen = value.sanitized())) }
    if (editing) LockScreenEditor(a, onCancel = { editing = false }, onSave = { change(it); editing = false })
    LockScreenPreviewCard(a) { LockScreenActivity.preview(context, a) }
    IosGroup { IosRow("Customize Lock Screen", "Font, color & wallpaper") { editing = true } }
    IosSectionLabel("On this device")
    IosGroup {
        IosToggleRow("Custom lock screen", enabled, modifier = Modifier.testTag("lock_enable")) {
            LockScreenRuntime.configure(a)
            error = LockScreenRuntime.setEnabled(context, it)
        }
        IosDivider()
        IosRow("Full-screen preview", onClick = { LockScreenActivity.preview(context, a) })
        IosDivider()
        IosToggleRow("Fingerprint shortcut", options.showSystemUnlock, modifier = Modifier.testTag("lock_fingerprint_option")) {
            change(options.copy(showSystemUnlock = it))
        }
    }
    LockFootnote(error ?: "Optional and off by default. Android / GrapheneOS keeps your PIN, password, fingerprint and security features. AxiomOS never reads or stores your credentials.")
    LockFootnote("Turn on Fingerprint shortcut to tap the icon or swipe up over the clock for the Android lock screen. Touch the sensor when Android shows it. Android may still require your PIN. Use PIN or password opens credential entry directly.")
    if (error != null) IosGroup {
        IosRow("Choose default launcher", onClick = onSetHome); IosDivider()
        IosRow("Android security settings", onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } })
    }
    IosGroup {
        IosRow("Return to Android after", "${options.idleTimeoutSeconds} seconds idle") { idleChoice = true }
    }
    LockFootnote("Returns to Android's secure lock screen after inactivity so the system can turn off the display normally. No wake lock or keep-screen-on flag is used.")
    if (idleChoice) AlertDialog(onDismissRequest = { idleChoice = false }, title = { Text("Idle lock screen") },
        text = { Column { listOf(5, 10, 15, 30).forEach { seconds -> TextButton(onClick = {
            change(options.copy(idleTimeoutSeconds = seconds)); idleChoice = false
        }) { Text("$seconds seconds") } } } }, confirmButton = { TextButton(onClick = { idleChoice = false }) { Text("Done") } })
    IosSectionLabel("Style")
    IosGroup {
        IosSegmented(listOf("Follow Home", "iOS", "Cyberpunk"), options.theme, Modifier.padding(12.dp)) { change(options.copy(theme = it)) }
        if (options.appearance(a).themePreset == 1) {
            IosDivider()
            IosToggleRow("Immersive HUD", options.immersive) { change(options.copy(immersive = it)) }
        }
    }
    LockFootnote("Cyberpunk Classic stays still. Immersive adds native rain, scanning light and HUD motion. Battery Saver and Reduce Motion pause these effects; the screen is never kept awake.")
    IosSectionLabel("Clock")
    IosGroup {
        IosToggleRow("Depth effect · Experimental", options.depthEffect, modifier = Modifier.testTag("lock_depth_option")) {
            change(options.copy(depthEffect = it))
        }
        IosDivider()
        Box(Modifier.padding(12.dp)) { LockClockStylePicker(options, options.appearance(a).themePreset == 1, ::change) }
        LockSlider("Size", options.clockSize, "${options.clockSize.roundToInt()} pt", 72f..132f) { change(options.copy(clockSize = it)) }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("Pearl" to 0xfff5f8ff, "Ice" to 0xffb9eaff, "Blush" to 0xffffcee3, "Gold" to 0xffffe0a6, "Neon" to 0xff63f5f7, "Graphite" to 0xff101b2b).forEach { (name, color) ->
                val selected = options.clockColor == color.toInt()
                Box(Modifier.size(42.dp).clip(CircleShape).background(Color(color)).semantics {
                    contentDescription = "$name clock"; this.selected = selected
                }.clickable { change(options.copy(clockColor = color.toInt())) }, contentAlignment = Alignment.Center) {
                    if (selected) Icon(Icons.Outlined.Check, null, tint = Color(0xff16202a))
                }
            }
        }
        if (options.appearance(a).let { it.themePreset != 1 && !it.iosClassic }) {
            IosToggleRow("Glass clock", options.glassClock) { change(options.copy(glassClock = it)) }
            LockSlider("Height", options.clockHeight, "${(options.clockHeight * 100).roundToInt()}%", 1f..2.4f) { change(options.copy(clockHeight = it)) }
        }
        IosDivider()
        IosToggleRow("Show date", options.showDate) { change(options.copy(showDate = it)) }
    }
    LockFootnote(if (options.appearance(a).let { it.themePreset == 0 && it.iosClassic })
        "iOS 16 uses a solid clock with its original proportions. Font, size and color remain customizable. Your iOS 26 glass and height preferences are retained when you switch themes."
        else "The clock follows Android's 12/24-hour setting and fits the available width. Customize Lock Screen lets you tap the clock, choose its font and color, or drag its lower-right handle to make it taller. Tall iOS clocks move accessories toward the bottom.")
    IosSectionLabel("Wallpaper")
    IosGroup {
        val separate = options.wallpaper != -1
        IosToggleRow("Separate wallpaper from Home", separate, modifier = Modifier.testTag("lock_separate_wallpaper")) { enabled ->
            change(options.copy(wallpaper = if (enabled) (if (options.wallpaper != -1) options.wallpaper else (if (a.palette in 0..WALLPAPER_NAMES.lastIndex) a.palette else 0)) else -1))
        }
        IosDivider()
        IosRow("Use Home wallpaper", if (options.wallpaper == -1) "Selected" else "Choose") { change(options.copy(wallpaper = -1)) }
        IosDivider()
        val previews by produceState<List<android.graphics.Bitmap>>(emptyList()) {
            value = withContext(Dispatchers.Default) { val store = WallpaperStore(context); WALLPAPER_NAMES.indices.map { store.thumbnail(it) } }
        }
        Row(Modifier.fillMaxWidth().testTag("lock_wallpaper_choices").horizontalScroll(rememberScrollState()).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WALLPAPER_NAMES.forEachIndexed { i, title ->
                OutlinedButton(
                    onClick = { change(options.copy(wallpaper = i)) },
                    modifier = Modifier.semantics { selected = options.wallpaper == i },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(6.dp),
                    border = BorderStroke(if (options.wallpaper == i) 2.dp else 1.dp, if (options.wallpaper == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = .4f))
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
                        Box(Modifier.size(76.dp, 100.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = .2f))) {
                            previews.getOrNull(i)?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                            if (options.wallpaper == i) {
                                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                                LauncherSymbol(Icons.Outlined.CheckCircle, "Selected", Modifier.align(Alignment.TopEnd).padding(6.dp), tint = Color.White)
                            }
                        }
                        Text(title, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        LockSlider("Dim", options.dim, "${(options.dim * 100).roundToInt()}%", 0f..0.65f) { change(options.copy(dim = it)) }
    }
    LockFootnote("Separate wallpaper keeps a distinct lock background from the collection. Turn off to follow your Home wallpaper, photo and crop.")
    LockFootnote("Depth effect places a detected person in front of part of the clock. Processing stays on this device and works without Google Play services. Use a portrait with the subject near the clock; landscapes and uncertain or overly large cutouts keep the normal wallpaper. Notifications and unlock controls remain clear.")
    IosSectionLabel("Status bar")
    LockFootnote("Uses Android’s status bar by default. Settings → Status Bar & Notifications → Custom status bar controls both Home and Lock Screen together.")
    IosSectionLabel("Notifications")
    IosGroup {
        IosToggleRow("Show notifications", options.showNotifications) { change(options.copy(showNotifications = it)) }; IosDivider()
        IosRow("Android notification access") { runCatching { context.startActivity(dev.vitreo.launcher.data.SystemBridge.accessIntent(context)) } }
    }
    LockFootnote("Shows real app icons, app names, times and notification counts after you grant access. Message text, titles, attachments and actions stay hidden. Notifications marked secret by the app or channel are excluded. Tap a card to open it after Android authentication.")
    IosSectionLabel("Widgets & privacy")
    IosGroup {
        LockWidgetOptions(options, ::change)
    }
    LockFootnote("The indicator and lock cards use Android notification access independently of Home Notification Center. Message text, artwork and actions remain hidden until you unlock. Third-party widgets are kept on Home and Today to protect private content.")
    IosSectionLabel("Pixel & GrapheneOS")
    LockFootnote("Use AxiomOS as your default Home and keep a secure Android lock enabled. The surface is prepared when you turn the display off after Android locks. Swipe up in the central clock / widget area or tap Use PIN or password to use Android authentication. The bottom edge stays free for Android gestures. The lock button, Back and Emergency always give you a route to the system screen.")
    LockFootnote("After a restart, if Android stops AxiomOS, during delayed locking, or while another app needs the lock screen, Android's native screen remains available. No Google Play services, overlay, accessibility or device-admin access is needed. Activation stays on this device and is never enabled by importing a backup.")
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun LockFootnote(value: String) {
    Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp))
}

@Composable
private fun LockSlider(title: String, value: Float, detail: String, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(Modifier.padding(horizontal = 17.dp, vertical = 12.dp)) {
        Row { Text(title, Modifier.weight(1f)); Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        IosSlider(value, onChange, valueRange = range)
    }
}

@Composable
private fun LockScreenPreviewCard(a: Appearance, onClick: () -> Unit) {
    val context = LocalContext.current
    val options = a.lockScreen
    val appearance = options.appearance(a)
    val frame by produceState<WallpaperFrame?>(null, appearance.palette, appearance.usePhoto, appearance.photoTransform) {
        value = withContext(Dispatchers.IO) { WallpaperStore(context).load(appearance.usePhoto, appearance.palette, appearance.photoTransform) }
    }
    val backdrop by produceState<android.graphics.Bitmap?>(null, frame, appearance.wallpaperDim, appearance.themePreset, options.immersive) {
        val source = frame
        delay(64) // Coalesce wallpaper slider changes before rendering another bitmap.
        if (source != null) value = withContext(Dispatchers.Default) { HomeBackground.render(source, appearance, 600, 470, 1.5f) }
    }
    Box(Modifier.fillMaxWidth().height(235.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xff101b2b))
        .clickable(onClickLabel = "Open lock screen preview", onClick = onClick).testTag("lock_preview"), contentAlignment = Alignment.Center) {
        Crossfade(backdrop, Modifier.fillMaxSize(), tween(if (LocalGlass.current.appearance.reducedEffects) 0 else 180), label = "Lock wallpaper preview") { image ->
            image?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        AxiomOSTheme(style = 2, preset = appearance.themePreset) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                if (options.showDate) Text(java.text.SimpleDateFormat("EEEE, MMMM d", java.util.Locale.ENGLISH).format(java.util.Date()), color = Color(options.clockColor), fontSize = 14.sp)
                LockClock(System.currentTimeMillis(), appearance.copy(lockScreen = options.copy(clockSize = minOf(82f, options.clockSize))), Modifier.fillMaxWidth())
                Text(if (appearance.themePreset == 1) "SECURE // PREVIEW" else "Tap to preview", color = Color.White.copy(alpha = .8f), fontSize = 13.sp)
            }
        }
    }
}

/** Shared editor/settings controls: appearance only, never notification permission or auth. */
@Composable
internal fun LockWidgetOptions(options: dev.vitreo.launcher.core.LockScreenSettings,
    change: (dev.vitreo.launcher.core.LockScreenSettings) -> Unit) {
    IosToggleRow("Battery", options.showBattery) { change(options.copy(showBattery = it)) }
    IosToggleRow("Next alarm", options.showAlarm) { change(options.copy(showAlarm = it)) }
    IosToggleRow("Notification indicator", options.notificationCount) { change(options.copy(notificationCount = it)) }
    Text("Widget position", Modifier.padding(12.dp), fontSize = 13.sp)
    IosSegmented(listOf("Automatic", "Below clock", "Bottom"), options.widgetPlacement,
        Modifier.padding(horizontal = 8.dp).testTag("lock_widget_position")) { change(options.copy(widgetPlacement = it)) }
    IosToggleRow("Reverse widget order", options.widgetsReversed) { change(options.copy(widgetsReversed = it)) }
    TextButton(onClick = { change(options.copy(showBattery = false, showAlarm = false, notificationCount = false)) },
        modifier = Modifier.testTag("lock_remove_all_widgets")) { Text("Remove All Widgets") }
    IosDivider()
    IosToggleRow("Flashlight shortcut", options.showFlashlight) { change(options.copy(showFlashlight = it)) }
    IosToggleRow("Camera shortcut", options.showCamera) { change(options.copy(showCamera = it)) }
}
