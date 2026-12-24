@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package dev.vitreo.launcher.ui

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.provider.AlarmClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.input.pointer.util.VelocityTracker
import dev.vitreo.launcher.data.SystemBridge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vitreo.launcher.BuildConfig
import dev.vitreo.launcher.LauncherViewModel
import dev.vitreo.launcher.core.*
import dev.vitreo.launcher.data.AppRecord
import dev.vitreo.launcher.data.WidgetController
import dev.vitreo.launcher.graphics.Viewport
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt
import kotlin.math.abs

val LauncherReadyKey = SemanticsPropertyKey<Boolean>("LauncherReady")
val AppReturnSerialKey = SemanticsPropertyKey<Int>("AppReturnSerial")
val AppOpeningKey = SemanticsPropertyKey<Boolean>("AppOpening")
val HomeRowsKey = SemanticsPropertyKey<Int>("HomeRows")
val HomeRevealSerialKey = SemanticsPropertyKey<Int>("HomeRevealSerial")
val DockVisibilityKey = SemanticsPropertyKey<Float>("DockVisibility")
private sealed interface Sheet {
    data object Search : Sheet
    data object LibrarySearch : Sheet
    data object Settings : Sheet
    data object Licenses : Sheet
    data object Widgets : Sheet
    data class Widget(val id: Int) : Sheet
    data object Controls : Sheet
    data object Notifications : Sheet
    data object Wallpaper : Sheet
    data class IconPicker(val app: String) : Sheet
    data class Folder(val id: String) : Sheet
    data class Category(val title: String, val apps: List<AppRecord>) : Sheet
    data object NewFolder : Sheet
    data class PairWith(val app: String) : Sheet
    data class AddToFolder(val app: String) : Sheet
    data class BuiltinWidget(val kind: String) : Sheet
    data class AppPickerForWidget(val kind: String) : Sheet
}
private class DragSession(val entry: HomeEntry, point: Offset, val grabOffset: Offset, val originalCenter: Offset) {
    var position by mutableStateOf(point)
    val center get() = position - grabOffset
}
private class IconLanding(val entry: HomeEntry, from: Offset, val target: Offset) {
    val point = Animatable(from, Offset.VectorConverter)
}
private data class AppDragTarget(val slot: HomeDropSlot, val page: Int, val group: String?)
private data class HomeCellKey(val page: Int, val id: String)
private data class WidgetDragSession(val placement: HomeWidgetPlacement, val position: Offset)

@Composable
fun LauncherScreen(model: LauncherViewModel, homeSerial: Int, appReturnSerial: Int, defaultHome: Boolean,
    onSetHome: () -> Unit, onLaunch: (String, Rect?) -> Boolean, onShortcut: (ShortcutInfo, Rect?) -> Boolean, onAppInfo: (String) -> Unit,
    onConfigureWidget: (AppWidgetHost, Int, (Boolean) -> Unit) -> Unit) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val frame by model.wallpaper.collectAsStateWithLifecycle()
    val background by model.background.collectAsStateWithLifecycle()
    val systemBackground by model.systemBackgroundVisible.collectAsStateWithLifecycle()
    val localBackgroundAlpha = animateFloatAsState(if (systemBackground) 0f else 1f, tween(180), label = "system wallpaper handoff")
    val photoDraft by model.photoDraft.collectAsStateWithLifecycle()
    val photoBusy by model.photoBusy.collectAsStateWithLifecycle()
    val apps = remember(ui.apps) { ui.apps.associateBy { it.id } }
    val suggestions = remember(ui.apps, ui.recentApps, ui.layout.dock) {
        (ui.recentApps + ui.layout.dock + ui.apps.map { it.id }).distinct().mapNotNull(apps::get)
    }
    val appearance = ui.layout.appearance.copy(reducedEffects = ui.layout.appearance.reducedEffects || ui.powerSaver)
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var navigatingForward by remember { mutableStateOf(true) }
    val pageHistory = remember { mutableStateListOf<Sheet>() }
    val savedPages = rememberSaveableStateHolder()
    var actionTarget by remember { mutableStateOf<AppActionTarget?>(null) }
    var choiceSheet by remember { mutableStateOf<Sheet?>(null) }
    var actionReturn by remember { mutableStateOf<AppActionTarget?>(null) }
    var launching by remember { mutableStateOf(false) }
    var launchOrigin by remember { mutableStateOf<String?>(null) }
    val departure = remember { Animatable(0f) }
    val panelOpeningProgress = remember { mutableStateOf<Float?>(null) }
    var panelBackdrop by remember { mutableStateOf(false) }
    val surfaceProgress = remember { mutableFloatStateOf(0f) }
    val modalPresent = sheet != null || actionTarget != null || choiceSheet != null
    var editing by remember { mutableStateOf(false) }
    var todayEditing by remember { mutableStateOf(false) }
    var viewport by remember { mutableStateOf(Viewport()) }
    var rootPosition by remember { mutableStateOf(Offset.Zero) }
    var workspaceSize by remember { mutableStateOf(IntSize(1080, 1800)) }
    var workspaceWasEditing by remember { mutableStateOf(false) }
    var workspaceBounds by remember { mutableStateOf(Rect.Zero) }
    var dockBounds by remember { mutableStateOf(Rect.Zero) }
    var drag by remember { mutableStateOf<DragSession?>(null) }
    var previewHome by remember { mutableStateOf<List<HomeEntry>?>(null) }
    var landing by remember { mutableStateOf<IconLanding?>(null) }
    var widgetDrag by remember { mutableStateOf<WidgetDragSession?>(null) }
    var widgetGalleryHomePage by remember { mutableStateOf<Int?>(0) }
    var revealWidget by remember { mutableIntStateOf(-1) }
    var folderTarget by remember { mutableStateOf<String?>(null) }
    var folderAnchor by remember { mutableStateOf(TransformOrigin.Center) }
    val cellBounds = remember { mutableStateMapOf<HomeCellKey, Rect>() }
    val homeContents = remember { mutableStateMapOf<Int, Rect>() }
    fun recordBounds(id: String, rect: Rect?, page: Int) {
        val key = HomeCellKey(page, id)
        if (rect != null) cellBounds[key] = rect else cellBounds.remove(key)
    }
    val context = LocalContext.current
    val localView = LocalView.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val widgets = remember { WidgetController(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var homeResumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) homeResumed = true
            if (event == Lifecycle.Event.ON_STOP) {
                homeResumed = false
                drag = null; widgetDrag = null; previewHome = null; landing = null; folderTarget = null
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(widgets, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) { widgets.refresh(); widgets.host.startListening() }
            if (event == Lifecycle.Event.ON_STOP) widgets.host.stopListening()
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) widgets.host.startListening()
        onDispose { lifecycle.removeObserver(observer); widgets.host.stopListening() }
    }
    val geometry = remember(workspaceSize, workspaceWasEditing, appearance.iconSize, appearance.themePreset, density.density, density.fontScale) {
        // The edit toolbar uses 33dp more space. Keep the same rows/pages when
        // entering edit mode, and only tighten their spacing in that space.
        workspaceGeometry(workspaceSize.width / density.density - if (appearance.themePreset == 1) 36f else IosDesign.HomeInset * 2,
            workspaceSize.height / density.density + if (workspaceWasEditing) 33f else 0f,
            LayoutPreset(iconSize = appearance.iconSize), density.fontScale)
    }
    val rowHeight = if (workspaceWasEditing) (geometry.cells.rowHeight - 33f / geometry.rows)
        .coerceAtLeast(geometry.iconSize + 20f * density.fontScale + 8f) else geometry.cells.rowHeight
    val withWidgets = appearance.showWidgets && geometry.rows >= 4
    val visibleHome = previewHome ?: ui.layout.home
    val homeGrid = remember(visibleHome, widgets.homePlacements.toList(), geometry.rows, withWidgets, appearance.showClockWidget, appearance.showCalendarWidget) {
        planHomeGrid(visibleHome, widgets.homePlacements.toList(), geometry.rows, withWidgets,
            builtinClock = appearance.showClockWidget, builtinCalendar = appearance.showCalendarWidget)
    }
    val homePages = homeGrid.size + if (widgetDrag != null) 1 else 0
    val pager = rememberPagerState(initialPage = 1, pageCount = { homePages + 2 })
    LaunchedEffect(landing) {
        val item = landing ?: return@LaunchedEffect
        item.point.animateTo(item.target, if (appearance.reducedEffects) tween(0) else spring(dampingRatio = .88f, stiffness = 950f))
        withFrameNanos { } // Let the committed layout reach composition before revealing its icon.
        if (landing === item) { landing = null; previewHome = null }
    }
    LaunchedEffect(widgets.lastAddedId) { if (widgets.lastAddedId >= 0) revealWidget = widgets.lastAddedId }
    LaunchedEffect(revealWidget, homeGrid) {
        if (revealWidget >= 0) {
            val index = homeGrid.indexOfFirst { page -> page.widgets.any { it.id == revealWidget } }
            pager.animateScrollToPage(if (index >= 0) index + 1 else 0)
            revealWidget = -1
        }
    }
    val onHomePage = pager.currentPage in 1..homePages
    val animateWorkspace = onHomePage && !modalPresent && !editing && !appearance.reducedEffects
    val homeUnlock = model.homeUnlock
    val homeRevealSerial = homeUnlock.serial
    val arrivalProgress = homeUnlock.progress
    SideEffect {
        homeUnlock.sceneReady = animateWorkspace && ui.ready && viewport.width > 1f && viewport.height > 1f
    }
    val dockHeight = if (appearance.themePreset == 1) maxOf(91f, geometry.iconSize + 28f) else IosDesign.dockHeight(geometry.iconSize)
    val footerHeight = (dockHeight + if (appearance.themePreset == 1) 51f else 54f).dp
    val dockVisibility = remember { Animatable(1f) }
    val dockHidden by remember { derivedStateOf { dockVisibility.value <= .001f } }
    LaunchedEffect(pager, homePages, appearance.reducedEffects) {
        snapshotFlow { homeChromeVisibility(pager.currentPage + pager.currentPageOffsetFraction, homePages) to pager.isScrollInProgress }
            .collectLatest { (visible, followingFinger) ->
                if (followingFinger || appearance.reducedEffects) dockVisibility.snapTo(visible)
                else dockVisibility.animateTo(visible, LauncherMotion.close())
            }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { model.preparePhoto(it) } }
    LaunchedEffect(photoDraft) {
        if (photoDraft != null) sheet = Sheet.Wallpaper
        else if (sheet == Sheet.Wallpaper) sheet = Sheet.Settings
    }
    val backupExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(model::exportLayout) }
    val backupImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::importLayout) }
    val reportExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(model::exportDiagnostics) }
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycle, appearance.reducedEffects) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val interval = if (appearance.reducedEffects) 60_000L else 1_000L
            while (true) { now.longValue = System.currentTimeMillis(); delay(interval - now.longValue % interval) }
        }
    }
    fun openSearch(alphabetical: Boolean = false) {
        searchQuery = ""; editing = false
        sheet = if (alphabetical) Sheet.LibrarySearch else Sheet.Search
    }
    fun system(action: String) {
        try { context.startActivity(Intent(action)) }
        catch (_: Exception) {
            val fallback = when (action) {
                "android.settings.TETHER_SETTINGS" -> Settings.ACTION_WIRELESS_SETTINGS
                "android.settings.ZEN_MODE_SETTINGS" -> Settings.ACTION_SOUND_SETTINGS
                else -> null
            }
            if (fallback != null) runCatching { context.startActivity(Intent(fallback)) }
                .onFailure { model.message("No app is available for this action.") }
            else model.message("No app is available for this action.")
        }
    }
    fun launch(id: String, source: Rect? = null) {
        if (launching) return
        focusManager.clearFocus(); keyboard?.hide()
        if (onLaunch(id, source)) {
            launching = true; actionTarget = null; editing = false
            if (onHomePage && sheet == null && !appearance.reducedEffects) {
                launchOrigin = id.takeIf { source != null }
                scope.launch { departure.animateTo(1f, tween(180, easing = LinearOutSlowInEasing)) }
            }
        }
    }
    fun utility(kind: String) {
        val intent = when (kind) {
            "timer" -> Intent(AlarmClock.ACTION_SHOW_TIMERS)
            "alarms" -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            "calculator" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
            "music" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
            "camera" -> Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            else -> null
        }
        sheet = null
        if (intent != null) {
            // Honour Android's app categories/defaults before the catalog fallback;
            // app labels may be localized or have no word such as "music" in them.
            try { context.startActivity(intent); return } catch (_: Exception) { /* Try a known launcher activity. */ }
        }
        val family = when (kind) { "timer", "alarms" -> "clock"; else -> kind }
        val app = ui.apps.firstOrNull { family in searchKey(it.label) || family in it.packageName.lowercase() }
        if (app != null) launch(app.id)
        else model.message("No $family app is available in this profile.")
    }
    fun actions(id: String, source: Rect?) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        actionTarget = AppActionTarget(HomeEntry.App(id), source)
    }
    fun origin(bounds: Rect?) = bounds?.center?.let {
        TransformOrigin(((it.x - rootPosition.x) / viewport.width).coerceIn(0f, 1f),
            ((it.y - rootPosition.y) / viewport.height).coerceIn(0f, 1f))
    } ?: TransformOrigin.Center
    fun pushPage(next: Sheet) {
        navigatingForward = true
        if (next == Sheet.Widgets) widgetGalleryHomePage = if (pager.currentPage in 1..homePages) pager.currentPage - 1 else null
        sheet?.let { if (it != next) pageHistory.add(it) }
        sheet = next
    }
    fun closeSurface() {
        navigatingForward = false
        when {
            choiceSheet != null -> { choiceSheet = null; actionTarget = actionReturn; actionReturn = null }
            actionTarget != null -> actionTarget = null
            sheet == Sheet.Wallpaper -> if (!photoBusy) { model.discardPhoto(); sheet = Sheet.Settings }
            else -> {
                if (sheet == Sheet.Settings) savedPages.removeState("settings")
                sheet = if (pageHistory.isNotEmpty()) pageHistory.removeAt(pageHistory.lastIndex) else null
            }
        }
    }
    LaunchedEffect(appReturnSerial, homeResumed) {
        if (homeResumed) {
            launching = false
            if (animateWorkspace) departure.animateTo(0f, spring(dampingRatio = 1f, stiffness = 550f))
            else departure.snapTo(0f)
            launchOrigin = null
        }
    }
    LaunchedEffect(launching) {
        if (launching) {
            delay(1_500)
            // Recover if an OEM refused the task switch without throwing an exception.
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                launching = false
                departure.animateTo(0f, LauncherMotion.close())
                launchOrigin = null
            }
        }
    }
    fun openClockWidget() {
        if ((context as? Activity)?.hasWindowFocus() == false) return
        val customApp = appearance.clockApp.trim()
        if (customApp.isNotEmpty()) {
            val app = ui.apps.firstOrNull { it.id == customApp || it.packageName == customApp }
            if (app != null) {
                launch(app.id, null)
                return
            }
        }
        try {
            context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            return
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM))
                return
            } catch (_: Exception) { /* Fall through to catalog search */ }
        }
        val app = ui.apps.firstOrNull {
            val p = it.packageName.lowercase()
            val l = searchKey(it.label)
            "clock" in p || "deskclock" in p || "reloj" in l || "clock" in l || "alarm" in l || "alarma" in l
        }
        if (app != null) {
            launch(app.id, null)
        } else {
            model.message("No clock app found. Choose an app to link.")
            pushPage(Sheet.AppPickerForWidget("clock"))
        }
    }

    fun openCalendarWidget() {
        if ((context as? Activity)?.hasWindowFocus() == false) return
        val customApp = appearance.calendarApp.trim()
        if (customApp.isNotEmpty()) {
            val app = ui.apps.firstOrNull { it.id == customApp || it.packageName == customApp }
            if (app != null) {
                launch(app.id, null)
                return
            }
        }
        try {
            val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
            context.startActivity(intent)
            return
        } catch (_: Exception) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).setData(
                    android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
                )
                context.startActivity(intent)
                return
            } catch (_: Exception) { /* Fall through to catalog search */ }
        }
        val app = ui.apps.firstOrNull {
            val p = it.packageName.lowercase()
            val l = searchKey(it.label)
            "calendar" in p || "calendario" in l || "calendar" in l || "agenda" in l
        }
        if (app != null) {
            launch(app.id, null)
        } else {
            model.message("No calendar app found. Choose an app to link.")
            pushPage(Sheet.AppPickerForWidget("calendar"))
        }
    }
    val opaqueScreen = sheet == Sheet.NewFolder || sheet == Sheet.Settings || sheet == Sheet.Widgets || sheet is Sheet.Widget || sheet is Sheet.IconPicker || sheet == Sheet.Licenses || sheet == Sheet.Wallpaper ||
        sheet is Sheet.PairWith || sheet is Sheet.AddToFolder || sheet is Sheet.BuiltinWidget || sheet is Sheet.AppPickerForWidget
    val lightWallpaper = appearance.themePreset != 1 && (frame?.brightness ?: 0f) * (1f - appearance.wallpaperDim) > .62f
    val lightChrome = opaqueScreen && sheet != Sheet.Wallpaper && MaterialTheme.colorScheme.background.luminance() > .5f ||
        sheet == null && lightWallpaper
    LaunchedEffect(appearance) { dev.vitreo.launcher.island.NotificationIsland.configure(appearance) }
    val integratedBar = appearance.homeStatusBar && !opaqueScreen
    val customBarHeight = statusBandHeight(appearance)
    val lockEnabled by dev.vitreo.launcher.lock.LockScreenRuntime.enabled.collectAsState()
    val readNotices = appearance.notificationCenter || lockEnabled && (appearance.lockScreen.showNotifications || appearance.lockScreen.notificationCount)
    LaunchedEffect(ui.ready, readNotices, appearance.mediaIntegration) {
        if (ui.ready) SystemBridge.configure(context, readNotices, appearance.mediaIntegration)
    }
    val currentReady by rememberUpdatedState(ui.ready)
    DisposableEffect(lifecycle, readNotices, appearance.mediaIntegration) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME && currentReady)
            SystemBridge.configure(context, readNotices, appearance.mediaIntegration) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(integratedBar, localView) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, localView) }
        if (integratedBar) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.statusBars())
        } else controller?.show(WindowInsetsCompat.Type.statusBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.statusBars()) }
    }
    LaunchedEffect(sheet) { if (sheet == Sheet.Controls || sheet == Sheet.Notifications) panelBackdrop = true }
    LaunchedEffect(sheet) { if (sheet == null) { snapshotFlow { surfaceProgress.floatValue }.first { it <= .001f }; panelBackdrop = false } }
    LaunchedEffect(appearance.notificationCenter) { if (!appearance.notificationCenter && sheet == Sheet.Notifications) sheet = null }
    SideEffect {
        (context as? Activity)?.let { activity -> WindowCompat.getInsetsController(activity.window, localView).apply {
            isAppearanceLightStatusBars = lightChrome; isAppearanceLightNavigationBars = lightChrome
        }
            if (sheet != Sheet.Controls && activity.window.attributes.screenBrightness != appearance.homeBrightness)
                activity.window.attributes = activity.window.attributes.apply { screenBrightness = appearance.homeBrightness }
        }
    }
    LaunchedEffect(appearance.controlCenter, sheet) {
        if (!appearance.controlCenter) {
            pageHistory.removeAll { it == Sheet.Controls }
            if (sheet == Sheet.Controls) sheet = null
        }
    }
    LaunchedEffect(systemBackground) {
        if (systemBackground) runCatching {
            android.app.WallpaperManager.getInstance(context).setWallpaperOffsets(localView.windowToken, .5f, .5f)
        }
    }
    LaunchedEffect(Unit) { model.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(sheet, actionTarget) {
        if (sheet != Sheet.Search && sheet != Sheet.LibrarySearch || actionTarget != null) { focusManager.clearFocus(); keyboard?.hide() }
    }
    val imeInsets = WindowInsets.ime
    val imeRaised by remember(imeInsets, density) { derivedStateOf { imeInsets.getBottom(density) > 0 } }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(modalPresent, imeRaised, windowFocused) {
        if (!modalPresent && imeRaised && windowFocused) {
            // Android can finish an in-flight IME show after the search's hide was cancelled.
            // Wait for real inset delivery, then dismiss it on bare Home. Do not intercept
            // keyboards belonging to another activity or any of our editable panels.
            focusManager.clearFocus(force = true)
            localView.windowInsetsController?.hide(android.view.WindowInsets.Type.ime())
        }
    }
    LaunchedEffect(homeSerial) { sheet = null; pageHistory.clear(); savedPages.removeState("settings"); actionTarget = null; choiceSheet = null; actionReturn = null; model.discardPhoto(); editing = false; todayEditing = false; drag = null; landing = null; previewHome = null; widgetDrag = null; focusManager.clearFocus(); keyboard?.hide(); pager.scrollToPage(1) }
    var previousHomePages by remember { mutableIntStateOf(homePages) }
    LaunchedEffect(pager.currentPage, homePages, editing) {
        val shrank = homePages < previousHomePages
        previousHomePages = homePages
        if (pager.currentPage != 0) todayEditing = false
        if (editing && shrank && pager.currentPage > homePages) pager.scrollToPage(homePages)
        else if (pager.currentPage !in 1..homePages) { editing = false; drag = null; landing = null; previewHome = null; widgetDrag = null; folderTarget = null }
    }
    BackHandler {
        when {
            modalPresent -> closeSurface()
            editing -> { editing = false; drag = null; landing = null; previewHome = null; widgetDrag = null }
            todayEditing -> todayEditing = false
            pager.currentPage != 1 -> scope.launch { pager.animateScrollToPage(1) }
        }
    }
    val openEntry: (HomeEntry, Rect?) -> Unit = { entry, source ->
        if (editing) actionTarget = AppActionTarget(entry, source)
        else when (entry) {
            is HomeEntry.App -> launch(entry.id, source)
            is HomeEntry.Folder -> {
                folderAnchor = origin(source)
                sheet = Sheet.Folder(entry.id)
            }
        }
    }
    fun locateDrag(session: DragSession, releasing: Boolean = false): AppDragTarget? {
        if (!releasing && pager.isScrollInProgress || dockBounds.contains(session.center)) return null
        val page = (if (releasing && pager.isScrollInProgress) pager.targetPage else pager.currentPage) - 1
        val content = homeContents[page + 1] ?: return null
        val inset = (if (appearance.themePreset == 1) 18f else IosDesign.HomeInset) * density.density
        val x = session.center.x - workspaceBounds.left - inset
        val y = session.center.y - content.top
        val count = visibleHome.size + if (visibleHome.none { it.id == session.entry.id }) 1 else 0
        val slot = homeDropSlot(homeGrid, page, geometry.rows, content.width, rowHeight * density.density, x, y, count - 1) ?: return null
        val other = homeGrid[page].apps.firstOrNull { it.column == slot.column && it.row == slot.row }?.entry
        val center = Offset((slot.column + .5f) * content.width / GRID_COLUMNS,
            slot.row * rowHeight * density.density + (7f + geometry.iconSize / 2) * density.density)
        val group = other?.takeIf { session.entry is HomeEntry.App && it.id != session.entry.id &&
            (it !is HomeEntry.Folder || it.apps.size < MAX_FOLDER_APPS) &&
            (Offset(x, y) - center).getDistance() < folderHoverRadius(geometry.iconSize) * density.density }?.id
        return AppDragTarget(slot, page, group)
    }
    val dragTarget by remember(drag, homeGrid, geometry, workspaceBounds, dockBounds, rowHeight, density.density) {
        derivedStateOf { drag?.let { locateDrag(it) } }
    }
    val hovered = dragTarget?.group
    LaunchedEffect(hovered, drag?.entry?.id) {
        folderTarget = null
        val session = drag
        if (hovered != null && session != null) {
            delay(500)
            if (drag === session && locateDrag(session)?.group == hovered) {
                folderTarget = hovered; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }
    val reorderIndex = dragTarget?.takeIf { it.group == null }?.slot?.index
    LaunchedEffect(reorderIndex, drag) {
        val session = drag ?: return@LaunchedEffect
        val index = reorderIndex ?: return@LaunchedEffect
        delay(90)
        if (drag !== session || locateDrag(session)?.let { it.slot.index != index || it.group != null } != false) return@LaunchedEffect
        previewHome = previewHomeMove(previewHome ?: ui.layout.home, session.entry, index)
    }
    val edge by remember(drag, widgetDrag, workspaceBounds, density.density) { derivedStateOf {
        val point = drag?.position ?: widgetDrag?.position
        when {
            point == null || point.y !in workspaceBounds.top..workspaceBounds.bottom -> 0
            point.x < workspaceBounds.left + 32 * density.density -> -1
            point.x > workspaceBounds.right - 32 * density.density -> 1
            else -> 0
        }
    } }
    LaunchedEffect(edge, drag?.entry?.id, widgetDrag?.placement?.id) {
        if (edge == 0) return@LaunchedEffect
        while (true) {
            delay(450)
            if (drag == null && widgetDrag == null || edge == 0) break
            val target = (pager.currentPage + edge).coerceIn(1, (pager.pageCount - 2).coerceAtLeast(1))
            if (target == pager.currentPage) break
            folderTarget = null
            // The page index changes halfway through a scroll. Its animation belongs
            // to the screen, so changing edge/ending the drag cannot strand it there.
            scope.launch { pager.animateScrollToPage(target, animationSpec = tween(260, easing = FastOutSlowInEasing)) }.join()
        }
    }
    fun homeCenter(entry: HomeEntry, entries: List<HomeEntry>): Offset? {
        val grid = planHomeGrid(entries, widgets.homePlacements.toList(), geometry.rows, withWidgets,
            appearance.showClockWidget, appearance.showCalendarWidget)
        grid.forEachIndexed { index, page -> page.apps.firstOrNull { it.entry.id == entry.id }?.let { cell ->
            val inset = (if (appearance.themePreset == 1) 18f else IosDesign.HomeInset) * density.density
            val content = homeContents[index + 1]
            val width = content?.width ?: (workspaceBounds.width - 2 * inset)
            return Offset(workspaceBounds.left + inset + (cell.column + .5f) * width / GRID_COLUMNS,
                (content?.top ?: workspaceBounds.top) + cell.row * rowHeight * density.density + (7f + geometry.iconSize / 2) * density.density)
        } }
        return null
    }
    fun cancelDrag() {
        drag?.let { session -> landing = IconLanding(session.entry, session.center, homeCenter(session.entry, ui.layout.home) ?: session.originalCenter) }
        drag = null; widgetDrag = null; folderTarget = null; previewHome = null
    }
    val drop by rememberUpdatedState<() -> Unit>({
        widgetDrag?.let { session ->
            if (workspaceBounds.contains(session.position)) {
                val inset = (if (appearance.themePreset == 1) 18f else IosDesign.HomeInset) * density.density
                val width = workspaceBounds.width - inset * 2
                val column = ((session.position.x - workspaceBounds.left - inset) / (width / GRID_COLUMNS)).toInt()
                val row = ((session.position.y - workspaceBounds.top) / (rowHeight * density.density)).toInt()
                widgets.placeOnHome(session.placement.copy(page = pager.currentPage - 1,
                    column = column.coerceIn(0, GRID_COLUMNS - session.placement.columns), row = row.coerceAtLeast(0)))
                revealWidget = session.placement.id
            }
        }
        drag?.let { session ->
            val entry = session.entry
            val hit = locateDrag(session, releasing = true)
            val target = visibleHome.firstOrNull { !pager.isScrollInProgress && it.id == folderTarget && it.id == hit?.group }
            var destination: Offset? = null
            var grouped = false
            when {
                dockBounds.contains(session.position) && entry is HomeEntry.App -> {
                    val slot = ((session.position.x - dockBounds.left) / (dockBounds.width / DOCK_SLOTS)).toInt().coerceIn(0, DOCK_SLOTS - 1)
                    model.dockDrop(entry.id, slot)
                    val rect = ui.layout.dock.getOrNull(slot)?.let { cellBounds[HomeCellKey(0, it)] }
                    destination = rect?.let { Offset(it.center.x, it.top + (7f + geometry.iconSize / 2) * density.density) }
                        ?: Offset(dockBounds.left + dockBounds.width * (slot + .5f) / DOCK_SLOTS,
                            dockBounds.top + (15f + geometry.iconSize / 2) * density.density)
                    previewHome = null
                }
                entry is HomeEntry.App && target is HomeEntry.Folder -> { model.addToFolder(entry.id, target.id, visibleHome.map { it.id }); grouped = true; previewHome = null }
                entry is HomeEntry.App && target is HomeEntry.App -> { model.folder(entry.id, target.id, visibleHome.map { it.id }); grouped = true; previewHome = null }
                workspaceBounds.contains(session.position) -> {
                    if (hit != null) {
                        val next = previewHomeMove(visibleHome, entry, hit.slot.index)
                        previewHome = next
                        model.applyHomeOrder(next.map { it.id }, entry.id.takeIf { it in ui.layout.dock })
                        destination = homeCenter(entry, next)
                    }
                }
            }
            if (!grouped) landing = IconLanding(entry, session.center, destination ?: homeCenter(entry, ui.layout.home) ?: session.originalCenter)
            if (destination == null) previewHome = null
        }
        drag = null; widgetDrag = null; folderTarget = null
    })
    val startDrag by rememberUpdatedState<(Offset) -> Unit>({ point ->
        val global = point + rootPosition
        val picked = cellBounds.entries.firstOrNull { (key, bounds) ->
            (key.page == pager.currentPage || key.page == 0) && bounds.contains(global)
        }
        val id = picked?.key?.id
        if (id?.startsWith("widget:") == true) {
            val widgetId = id.removePrefix("widget:").toIntOrNull()
            val allWidgets = homeGrid.flatMap { page ->
                page.widgets + listOfNotNull(page.clockPlacement, page.calendarPlacement)
            }
            allWidgets.firstOrNull { it.id == widgetId }?.let {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                widgetDrag = WidgetDragSession(it, global)
            }
        }
        val entry = ui.layout.home.firstOrNull { it.id == id } ?: id?.takeIf { it in ui.layout.dock }?.let(HomeEntry::App)
        if (entry != null) {
            val rect = picked?.value
            val center = rect?.let { Offset(it.center.x, it.top + (7f + geometry.iconSize / 2) * density.density) } ?: global
            landing = null; previewHome = ui.layout.home
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            drag = DragSession(entry, global, global - center, center)
            editing = true
        }
    })
    val currentPage by rememberUpdatedState(pager.currentPage)
    val currentHomePages by rememberUpdatedState(homePages)
    val currentSheet by rememberUpdatedState(sheet)
    val controlsEnabled by rememberUpdatedState(appearance.controlCenter)
    val currentTodayEditing by rememberUpdatedState(todayEditing)
    val currentEditing by rememberUpdatedState(editing)
    val currentModal by rememberUpdatedState(modalPresent || launching)
    val currentAppearance by rememberUpdatedState(appearance)
    val safePanelTop by rememberUpdatedState(if (integratedBar) 8f else WindowInsets.statusBars.getTop(density) / density.density)
    val cancelCurrentDrag by rememberUpdatedState<() -> Unit>({ cancelDrag() })
    val finishCurrentDrag by rememberUpdatedState<() -> Unit>({ drop() })
    val gestureModifier = Modifier.pointerInput(Unit) {
        // Observe before the home scroll container. It otherwise owns vertical
        // drags even when all rows fit, preventing the Spotlight gesture.
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (currentModal || currentSheet != null) return@awaitEachGesture
            val a = currentAppearance
            val panel = if (currentTodayEditing && currentPage == 0) null else homePanelAt(
                down.position.x / size.width, down.position.y / density.density, safePanelTop,
                a.panelGestureHeight, controlsEnabled, a.notificationCenter)
            if (panel == null && currentPage !in 1..currentHomePages) return@awaitEachGesture
            if (panel == null && !currentEditing && cellBounds.any { (key, bounds) ->
                key.page == currentPage && key.id.startsWith("widget:") && !isBuiltinWidget(key.id.removePrefix("widget:").toIntOrNull() ?: 0) && bounds.contains(down.position + rootPosition)
            }) return@awaitEachGesture
            val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
            val editingAtDown = currentEditing
            var pulling = false
            var distanceY = 0f
            var released = false
            var iconDragging = false
            val picked = cellBounds.entries.firstOrNull { (key, bounds) ->
                (key.page == currentPage || key.page == 0) && bounds.contains(down.position + rootPosition)
            }?.key?.id
            val startedOnIcon = picked != null && !picked.startsWith("widget:")
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    tracker.addPosition(change.uptimeMillis, change.position)
                    if (!change.pressed) {
                        // Compose represents Android ACTION_CANCEL as an already-consumed
                        // synthetic release. It must discard the preview, never commit it.
                        if (change.isConsumed) break
                        released = true
                        if (iconDragging) { change.consume(); finishCurrentDrag(); editing = true }
                        else if (pulling) change.consume()
                        break
                    }
                    val distance = change.position - down.position
                    if (!pulling && (iconDragging || picked != null && distance.getDistance() > viewConfiguration.touchSlop &&
                            (editingAtDown || startedOnIcon && change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis))) {
                        if (!iconDragging) {
                            actionTarget = null; choiceSheet = null; actionReturn = null
                            startDrag(down.position); iconDragging = drag != null || widgetDrag != null
                        }
                        if (iconDragging) {
                            change.consume()
                            drag?.position = change.position + rootPosition
                            widgetDrag = widgetDrag?.copy(position = change.position + rootPosition)
                            continue
                        }
                    }
                    if (!pulling && homeHorizontalSwipe(distance.x, distance.y, viewConfiguration.touchSlop)) break
                    distanceY = distance.y
                    if (panel != null && (pulling || distance.y > 24.dp.toPx() && distance.y > abs(distance.x))) {
                        change.consume()
                        if (!pulling) {
                            pulling = true
                            panelOpeningProgress.value = 0f
                            sheet = if (panel == HomePanel.Controls) Sheet.Controls else Sheet.Notifications
                        }
                        panelOpeningProgress.value = ((distance.y - 24.dp.toPx()) / (size.height * .34f)).coerceIn(0f, 1f)
                    } else if (panel == null && distance.y > 50.dp.toPx() && distance.y > abs(distance.x)) {
                        change.consume(); openSearch(); break
                    }
                }
            } finally {
                if (iconDragging && !released) cancelCurrentDrag()
                if (pulling) {
                    val velocity = if (released) tracker.calculateVelocity().y / density.density else 0f
                    if (!released || !shouldOpenHomePanel(distanceY / density.density, velocity)) sheet = null
                    else haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    panelOpeningProgress.value = null
                }
            }
        }
    }
    val menuBlur = animateFloatAsState(if (actionTarget != null) 1f else 0f,
        if (appearance.reducedEffects) tween(0) else LauncherMotion.close(), label = "menu backdrop")
    val palette = CyberColors.forFaction(appearance.cyberFaction)
    val wallpaperText = if (appearance.themePreset == 1) palette.text else if (lightWallpaper) Color(0xff151518) else Color.White
    val cyberPhase = cyberAmbientPhase(appearance, sheet == null && !launching && !editing)
    val glassMotion = remember(pager, arrivalProgress) { derivedStateOf {
        listOf(pager.currentPage + pager.currentPageOffsetFraction, dockVisibility.value, departure.value, arrivalProgress.value)
    } }
    val glassShaderReady = rememberGlassShaderReadiness {
        val reveal = surfaceProgress.floatValue
        homeResumed && !launching && !pager.isScrollInProgress && arrivalProgress.value >= 1f &&
            (reveal <= .001f || reveal >= .999f)
    }
    val workspaceBlur = remember(density.density) {
        List(12) { index ->
            val radius = with(density) { 20.dp.toPx() } * (index + 1) / 12
            BlurEffect(radius, radius, TileMode.Clamp)
        }
    }
    val menuBlurEffects = remember(density.density) {
        List(12) { index ->
            val radius = with(density) { 9.dp.toPx() } * (index + 1) / 12
            BlurEffect(radius, radius, TileMode.Clamp)
        }
    }
    androidx.activity.compose.ReportDrawnWhen { ui.ready && viewport.width > 1f && background != null }
    // Panels sit over an already shaded backdrop. Keep their samples in that
    // exposure family instead of showing the undimmed wallpaper through them.
    val controlMaterial = appearance.copy(frost = maxOf(.88f, appearance.frost),
        wallpaperDim = if (appearance.themePreset == 1) appearance.wallpaperDim
            else 1f - (1f - appearance.wallpaperDim) * .65f)
    CompositionLocalProvider(LocalAppCatalog provides model.catalog, LocalCyberPhase provides cyberPhase, LocalGlass provides GlassEnvironment(frame, viewport, appearance, glassMotion, glassShaderReady),
        LocalCyberPalette provides palette, LocalHomeClock provides now,
        LocalGlassContentColor provides wallpaperText, LocalIconPacks provides PackEnvironment(model.iconPacks, ui.iconRevision),
        LocalHomeArrival provides HomeArrivalEnvironment(arrivalProgress, viewport.width, viewport.height,
            animateWorkspace, departure.asState(), launchOrigin)) {
        Box(Modifier.fillMaxSize().testTag("launcher_root").semantics {
            this[LauncherReadyKey] = ui.ready && frame != null && background != null
            this[HomeRowsKey] = geometry.rows
            this[AppReturnSerialKey] = appReturnSerial
            this[AppOpeningKey] = launching
            this[HomeRevealSerialKey] = homeRevealSerial
            this[DockVisibilityKey] = dockVisibility.value
        }
            .then(gestureModifier).onGloballyPositioned { coordinates ->
                val screen = IntArray(2); val window = IntArray(2)
                localView.getLocationOnScreen(screen); localView.getLocationInWindow(window)
                val origin = coordinates.positionInWindow()
                viewport = Viewport(coordinates.size.width.toFloat(), coordinates.size.height.toFloat(),
                    origin.x + screen[0] - window[0], origin.y + screen[1] - window[1])
                val bounds = (context as? Activity)?.windowManager?.currentWindowMetrics?.bounds
                model.wallpaperViewport(bounds?.width() ?: coordinates.size.width, bounds?.height() ?: coordinates.size.height)
                rootPosition = coordinates.positionInRoot()
            }) {
            background?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { alpha = localBackgroundAlpha.value }, contentScale = ContentScale.Crop) }
            if (appearance.themePreset == 1) {
                Box(Modifier.fillMaxSize().testTag("cyber_backdrop"))
                if (appearance.cyberImmersive && appearance.cyberEffects && !appearance.reducedEffects && sheet == null) CyberAmbient()
            }
            Box(Modifier.fillMaxSize().windowInsetsPadding(if (integratedBar) WindowInsets.navigationBars.union(
                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)) else WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(top = (if (integratedBar) customBarHeight else 0.dp) + if (editing) 42.dp else 9.dp)
                .then(if (modalPresent) Modifier.clearAndSetSemantics {} else Modifier)
                .graphicsLayer {
                    if (animateWorkspace) {
                        val depth = departure.value
                        scaleX = 1f - depth * .022f
                        scaleY = scaleX
                        translationY = depth * 3.dp.toPx()
                    }
                    // Read the animation in the drawing phase. Rebuilding the entire
                    // workspace for every blur frame causes avoidable layout/recomposition.
                    alpha = if (opaqueScreen && surfaceProgress.floatValue >= .999f) 0f else 1f
                    val blur = if (appearance.reducedEffects || opaqueScreen) 0f else maxOf(surfaceProgress.floatValue, menuBlur.value)
                    renderEffect = workspaceBlur.getOrNull((blur * workspaceBlur.size).roundToInt() - 1)
                }) {
                Box(Modifier.fillMaxSize().testTag("home_workspace")
                    .pointerInput(onHomePage, modalPresent) {
                        if (!modalPresent && onHomePage) detectTapGestures(onLongPress = {
                            editing = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        })
                    }) {
                    // Measure one stationary Home rectangle. Measuring each pager child
                    // would let an offscreen page overwrite the drag/drop coordinates.
                    Box(Modifier.fillMaxSize().padding(bottom = footerHeight)
                        .onSizeChanged { workspaceSize = it; workspaceWasEditing = editing }
                        .onGloballyPositioned { workspaceBounds = it.boundsInRoot() })
                    if (!ui.ready) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                    else HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = drag == null && widgetDrag == null && !modalPresent && !launching,
                        flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = if (appearance.reducedEffects) tween(0) else spring(dampingRatio = 1f, stiffness = 650f)),
                        key = { page -> when (page) { 0 -> "today"; homePages + 1 -> "library"; else -> "home:$page" } },
                        beyondViewportPageCount = dev.vitreo.launcher.graphics.DevicePerformanceTier.beyondViewportPageCount) { page ->
                        // Keep adjacent pages warm without exposing their controls to
                        // accessibility while another page owns the viewport.
                        Box(Modifier.fillMaxSize().then(if (page != pager.currentPage) Modifier.clearAndSetSemantics {} else Modifier)) {
                        when (page) {
                            0 -> TodayPage(widgets, suggestions, apps, ui.layout.appearance, model::appearance,
                                todayEditing, { todayEditing = it }, onSearch = ::openSearch,
                                onSettings = { sheet = Sheet.Settings }, onWidgets = { widgetGalleryHomePage = null; sheet = Sheet.Widgets },
                                onControls = { if (appearance.controlCenter) sheet = Sheet.Controls },
                                onClock = ::openClockWidget,
                                onCalendar = ::openCalendarWidget, onLaunch = ::launch, onEditWidget = { sheet = Sheet.Widget(it) }, active = pager.currentPage == 0 && !modalPresent && !launching,
                                onEditBuiltin = { pushPage(Sheet.BuiltinWidget(it)) })
                            homePages + 1 -> AppLibrary(ui.apps, apps, suggestions, { openSearch(alphabetical = true) }, ::launch,
                                ::actions, { title, records, bounds -> folderAnchor = origin(bounds); sheet = Sheet.Category(title, records) })
                            else -> {
                                val grid = homeGrid.getOrNull(page - 1) ?: HomeGridPage(emptyList(), emptyList(), false)
                                Box(Modifier.fillMaxSize().padding(bottom = footerHeight)) {
                                    HomeWorkspace(grid, geometry.rows, rowHeight, geometry.iconSize, appearance.showLabels,
                                    editing || drag != null, drag?.entry?.id ?: landing?.entry?.id, widgetDrag?.placement?.id, apps, widgets,
                                    ::openClockWidget, ::openCalendarWidget, openEntry,
                                    { entry, bounds -> actionTarget = AppActionTarget(entry, bounds) },
                                    { entry -> if (entry is HomeEntry.App) model.removeApp(entry.id) else model.dissolve(entry.id) },
                                    { sheet = Sheet.Widget(it) },
                                    { id, bounds -> recordBounds(id, bounds, page) },
                                    groupingHover = hovered, groupingTarget = folderTarget,
                                    onEditBuiltin = { pushPage(Sheet.BuiltinWidget(it)) }, onContentBounds = { homeContents[page] = it })
                                    DisposableEffect(page) { onDispose { homeContents.remove(page) } }
                                }
                            }
                        }
                        }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .semantics { this[DockVisibilityKey] = dockVisibility.value }
                    .then(if (dockHidden) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = dockVisibility.value
                        alpha = p * p * (3f - 2f * p)
                        translationY = (1f - p) * size.height
                    }) {
                    HomePageControl({ pager.currentPage + pager.currentPageOffsetFraction }, homePages,
                        editing || pager.isScrollInProgress, ::openSearch)
                    if (appearance.themePreset == 1 && dev.vitreo.launcher.core.CYBER_EFFECT_QUICKHACK_DOCK in appearance.cyberNightEffects) {
                        CyberQuickhackDock(
                            palette = palette,
                            dockBounds = dockBounds,
                            dockHeight = dockHeight,
                            ui = ui,
                            apps = apps,
                            iconSize = geometry.iconSize,
                            density = density,
                            editing = editing,
                            dragEntryId = drag?.entry?.id ?: landing?.entry?.id,
                            onCellBounds = { id, rect -> recordBounds(id, rect, 0) },
                            model = model,
                            onDockBounds = { dockBounds = it },
                            openSearch = ::openSearch,
                            openEntry = openEntry,
                            actions = ::actions
                        )
                    } else {
                        GlassPanel(Modifier.padding(horizontal = (if (appearance.themePreset == 1) 11f else IosDesign.DockInset).dp).fillMaxWidth().testTag("dock")
                            .onGloballyPositioned { dockBounds = it.boundsInRoot() },
                            radius = if (appearance.themePreset == 1) 35f else if (appearance.iosClassic) 32f else minOf(44f, dockHeight * .45f),
                            tint = if (appearance.iosClassic) .36f else .18f) {
                            CompositionLocalProvider(LocalInDock provides true) {
                                Row(Modifier.fillMaxWidth().height(dockHeight.dp).padding(horizontal = (if (appearance.themePreset == 1) 10f else IosDesign.DockInnerInset).dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    repeat(DOCK_SLOTS) { slot ->
                                        val id = ui.layout.dock.getOrNull(slot)
                                        if (id == null) Box(Modifier.weight(1f).fillMaxHeight().clickable { openSearch() }, contentAlignment = Alignment.Center) {
                                            if (editing) LauncherSymbol(Icons.Outlined.Add, "Add to Dock", tint = Color.White.copy(alpha = .6f))
                                        } else key(id) {
                                            LauncherTile(HomeEntry.App(id), apps, geometry.iconSize.dp, false,
                                                Modifier.weight(1f).fillMaxHeight().then(homeArrival(
                                                    Offset(dockBounds.left + dockBounds.width * (slot + .5f) / DOCK_SLOTS, dockBounds.center.y),
                                                    with(density) { geometry.iconSize.dp.toPx() }, id)), editing, (drag?.entry?.id ?: landing?.entry?.id) == id,
                                                onClick = { openEntry(HomeEntry.App(id), it) }, onActions = { actions(id, it) },
                                                onBounds = { recordBounds(id, it, 0) }, onRemove = { model.addHome(id) })
                                            DisposableEffect(id) { onDispose { recordBounds(id, null, 0) } }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(if (appearance.themePreset == 1) 5.dp else 8.dp))
                }
            }
            if (editing && !modalPresent) Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = if (integratedBar) customBarHeight else 0.dp).padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GlassPanel(radius = 20f) { Text("Add Widgets", color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.testTag("add_home_widgets").clickable { widgetGalleryHomePage = pager.currentPage - 1; sheet = Sheet.Widgets }.padding(horizontal = 14.dp, vertical = 10.dp)) }
                Row {
                    IconButton(onClick = { sheet = Sheet.NewFolder }, modifier = Modifier.testTag("create_home_folder")) {
                        LauncherSymbol(Icons.Outlined.CreateNewFolder, "Create Folder", tint = LocalGlassContentColor.current)
                    }
                    IconButton(onClick = { sheet = Sheet.Settings }, modifier = Modifier.testTag("settings_button")) { LauncherSymbol(Icons.Outlined.Settings, "Settings", tint = LocalGlassContentColor.current) }
                    GlassPanel(radius = 20f) { Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("edit_done").clickable { editing = false; landing = null; previewHome = null }.padding(horizontal = 17.dp, vertical = 10.dp)) }
                }
            }
            (drag?.entry ?: landing?.entry)?.let { entry -> key(entry.id) {
                FloatingHomeIcon(entry, apps, geometry.iconSize.dp, lifted = drag != null, center = {
                    (drag?.center ?: landing?.point?.value ?: Offset.Zero) - rootPosition
                })
            } }
            widgetDrag?.let { session ->
                val cardWidth = with(density) { (geometry.cells.cellWidth * session.placement.columns).dp }
                val cardHeight = with(density) { (rowHeight * session.placement.rows).dp }
                Box(Modifier.offset {
                    IntOffset((session.position.x - rootPosition.x - cardWidth.toPx() / 2f).roundToInt(),
                        (session.position.y - rootPosition.y - cardHeight.toPx() / 2f).roundToInt())
                }.size(cardWidth, cardHeight).graphicsLayer {
                    scaleX = 1.05f; scaleY = 1.05f
                    alpha = 0.92f
                    shadowElevation = 16f
                }) {
                    when (session.placement.id) {
                        ID_BUILTIN_CLOCK -> HomeTimeContent { ClockWidgetCard(it, Modifier.fillMaxSize(), onClick = {}) }
                        ID_BUILTIN_CALENDAR -> HomeTimeContent { CalendarWidgetCard(it, Modifier.fillMaxSize(), onClick = {}) }
                        else -> GlassPanel(Modifier.fillMaxSize(), radius = 24f) {
                            NativeWidgetContent(widgets, session.placement.id, Modifier.fillMaxSize(), fitToBounds = true)
                        }
                    }
                }
            }
            if (integratedBar && sheet != Sheet.Controls && sheet != Sheet.Notifications) {
                HomeTimeContent { tick -> HomeStatusBar(tick,
                Modifier.height(customBarHeight).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                onNotices = if (appearance.notificationCenter && !modalPresent) ({ sheet = Sheet.Notifications }) else null,
                onControls = if (appearance.controlCenter && !modalPresent) ({ sheet = Sheet.Controls }) else null) }
            }
            if (panelBackdrop && !opaqueScreen) {
                // Full-screen diffusion includes the wallpaper; panel lenses sample the same
                // cached frosted frame. No bitmap capture or per-frame blur allocation.
                if (appearance.opaquePanels) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = surfaceProgress.floatValue }.background(Color(0xff18202c)))
                } else {
                    frame?.let { wallpaper -> Image(wallpaper.frosted.asImageBitmap(), null,
                        Modifier.fillMaxSize().graphicsLayer { alpha = surfaceProgress.floatValue * .92f }
                            .drawWithContent {
                                drawContent()
                                drawRect(Color.Black.copy(alpha = appearance.wallpaperDim))
                            }, contentScale = ContentScale.Crop) }
                }
                Box(Modifier.fillMaxSize().drawBehind {
                    drawRect(Brush.verticalGradient(listOf(Color(0xff141a26).copy(alpha = .27f), Color(0xff0d1623).copy(alpha = .48f))), alpha = surfaceProgress.floatValue)
                })
            }
            // Scrim stays in screen space while the panel grows from its icon.
            Box(Modifier.fillMaxSize().then(if (sheet != null && !opaqueScreen) Modifier.pointerInput(sheet) {
                detectTapGestures(onTap = { closeSurface() })
            } else Modifier).drawBehind {
                if (!opaqueScreen) drawRect(Color.Black.copy(alpha = surfaceProgress.floatValue * if (lightWallpaper) .58f else .28f))
            })
            SurfaceHost(sheet, kind = {
                when (it) {
                    is Sheet.Folder -> SurfaceKind.Folder
                    is Sheet.Category -> SurfaceKind.Category
                    Sheet.Search, Sheet.LibrarySearch -> SurfaceKind.Search
                    Sheet.Controls -> SurfaceKind.Controls
                    Sheet.Notifications -> SurfaceKind.Notifications
                    else -> SurfaceKind.Page
                }
            }, origin = folderAnchor, onClose = ::closeSurface, progressChanged = { surfaceProgress.floatValue = it }, forward = navigatingForward, openingState = panelOpeningProgress) { current ->
                Box(Modifier.fillMaxSize().then(if (actionTarget != null || choiceSheet != null) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val b = if (appearance.reducedEffects) 0f else menuBlur.value
                        renderEffect = if (b <= .001f) null
                            else menuBlurEffects[((b * menuBlurEffects.size).roundToInt() - 1).coerceIn(0, menuBlurEffects.lastIndex)]
                    }) {
                    // Consume taps in modal gaps as well as on its controls.
                    // A transparent/blurred background must never launch an app.
                    Box(Modifier.fillMaxSize().pointerInput(current) { detectTapGestures(onTap = { closeSurface() }) })
                    when (current) {
                        Sheet.Search, Sheet.LibrarySearch -> Spotlight(ui.apps, apps, suggestions, searchQuery, { searchQuery = it },
                            { focusManager.clearFocus(); keyboard?.hide(); sheet = null }, ::launch, ::actions,
                            current == Sheet.LibrarySearch, active = sheet == current)
                        Sheet.Settings -> savedPages.SaveableStateProvider("settings") {
                            SettingsSheet(ui, defaultHome, ::closeSurface, model::appearance, onSetHome,
                            { photoPicker.launch(arrayOf("image/*")) }, { model.preparePhoto() }, photoBusy,
                            { backupExport.launch("axiomos-layout-${BuildConfig.VERSION_NAME}.json") },
                            { backupImport.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                            { reportExport.launch("axiomos-diagnostics-${BuildConfig.VERSION_NAME}.json") }, model::refresh, model::resetLayout,
                            { pushPage(Sheet.Licenses) }, { pushPage(Sheet.Widgets) },
                            { if (appearance.controlCenter) pushPage(Sheet.Controls) },
                            onPickAppForWidget = { pushPage(Sheet.AppPickerForWidget(it)) })
                        }
                        Sheet.Wallpaper -> {
                            var cachedDraft by remember { mutableStateOf(photoDraft) }
                            SideEffect { if (photoDraft != null) cachedDraft = photoDraft }
                            (photoDraft ?: cachedDraft)?.let { draft -> WallpaperEditor(draft, photoBusy,
                                { model.discardPhoto(); sheet = Sheet.Settings }, model::savePhoto) }
                        }
                        Sheet.Widgets -> WidgetGallery(widgets, appearance.showWidgets, { model.appearance(ui.layout.appearance.copy(showWidgets = it)) },
                            onConfigureWidget, ::closeSurface, model::message, widgetGalleryHomePage,
                            appearance = ui.layout.appearance, onAppearance = model::appearance,
                            onEditBuiltin = { pushPage(Sheet.BuiltinWidget(it)) })
                        is Sheet.Widget -> WidgetEditor(widgets, current.id,
                            homeGrid.flatMap { it.widgets }.firstOrNull { it.id == current.id }?.let { cell ->
                                val saved = widgets.homePlacements.first { it.id == current.id }
                                cell.copy(columns = saved.columns, rows = saved.rows)
                            }, homeGrid.size,
                            (pager.currentPage - 1).coerceIn(0, homeGrid.lastIndex),
                            onHome = { widgets.placeOnHome(it); closeSurface(); revealWidget = it.id },
                            onToday = { widgets.moveToToday(current.id); closeSurface(); revealWidget = current.id },
                            onRemove = { widgets.remove(current.id); closeSurface() },
                            onConfigure = { onConfigureWidget(widgets.host, current.id) {} }, onClose = ::closeSurface,
                            onMoveToday = { widgets.moveInToday(current.id, it); closeSurface() })
                        Sheet.Notifications -> CompositionLocalProvider(LocalGlass provides LocalGlass.current.copy(appearance = controlMaterial)) {
                            NotificationCenter(::closeSurface, {
                                runCatching { context.startActivity(SystemBridge.accessIntent(context)) }
                                    .onFailure { system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
                            }, model::message, showStatusBar = appearance.homeStatusBar, onCamera = { utility("camera") })
                        }
                        Sheet.Licenses -> LicensesSheet(::closeSurface)
                        is Sheet.IconPicker -> IconPickerSheet(model, ui, current.app, ::closeSurface)
                        Sheet.Controls -> CompositionLocalProvider(LocalGlass provides LocalGlass.current.copy(appearance = controlMaterial)) { ControlCenter(ui.layout.appearance, MaterialTheme.colorScheme.background.luminance() < .5f, model::appearance,
                            ::closeSurface, ::system, ::utility, { pushPage(Sheet.Settings) }, { pushPage(Sheet.Widgets) }, model::message) }
                        is Sheet.Folder -> {
                            val live = ui.layout.home.filterIsInstance<HomeEntry.Folder>().find { it.id == current.id }
                            var snapshot by remember(current.id) { mutableStateOf(live) }
                            SideEffect { if (live != null) snapshot = live }
                            LaunchedEffect(live) { if (live == null && sheet == current) sheet = null }
                            val folder = live ?: snapshot
                            if (folder != null) FolderSheet(folder, apps, { sheet = null }, ::launch, ::actions, { model.renameFolder(folder.id, it) }, iconSize = geometry.iconSize)
                        }
                        is Sheet.Category -> CategoryScreen(current.title, current.apps.mapNotNull { apps[it.id] }, apps, { sheet = null }, ::launch, ::actions)
                        Sheet.NewFolder -> NewFolderSheet(ui.apps, ::closeSurface) { ids, title ->
                            model.createFolder(ids, title); closeSurface()
                        }
                        is Sheet.BuiltinWidget -> BuiltinWidgetEditor(current.kind, ui.layout.appearance, apps,
                            model::appearance, { pushPage(Sheet.AppPickerForWidget(it)) }, ::closeSurface,
                            onResetPosition = { widgets.placeOnHome(it) })
                        is Sheet.AppPickerForWidget -> AppPickerForWidgetSheet(current.kind, ui.apps, apps,
                            if (current.kind == "clock") ui.layout.appearance.clockApp else ui.layout.appearance.calendarApp,
                            { chosen ->
                                if (current.kind == "clock") model.appearance(ui.layout.appearance.copy(clockApp = chosen))
                                else model.appearance(ui.layout.appearance.copy(calendarApp = chosen))
                            }, ::closeSurface)
                        is Sheet.PairWith, is Sheet.AddToFolder -> Unit
                    }
                }
            }
            AppContextMenu(actionTarget, ui.layout, apps, { actionTarget = null }, ::launch,
                { shortcut, bounds ->
                    if (!launching && onShortcut(shortcut, bounds)) {
                        launchOrigin = actionTarget?.entry?.id
                        launching = true; actionTarget = null
                        scope.launch {
                            if (onHomePage && sheet == null && !appearance.reducedEffects)
                                departure.animateTo(1f, tween(180, easing = LinearOutSlowInEasing))
                        }
                    }
                },
                { model.addHome(it); actionTarget = null }, { model.pinDock(it); actionTarget = null },
                { model.removeApp(it); actionTarget = null }, { actionTarget = null; onAppInfo(it) },
                { actionReturn = actionTarget; actionTarget = null; choiceSheet = Sheet.PairWith(it) },
                { actionReturn = actionTarget; actionTarget = null; choiceSheet = Sheet.AddToFolder(it) },
                { actionTarget = null; sheet = Sheet.Folder(it) }, { model.dissolve(it); actionTarget = null }, {
                    scope.launch { pager.scrollToPage(pager.currentPage.coerceIn(1, homePages)); editing = true; sheet = null; actionTarget = null }
                }, onIcon = { actionTarget = null; pushPage(Sheet.IconPicker(it)) })
            SurfaceHost(choiceSheet, { SurfaceKind.Page }, TransformOrigin.Center, ::closeSurface) { choice ->
                when (choice) {
                    is Sheet.PairWith -> ChoiceSheet("Create Folder", ui.layout.home.filterIsInstance<HomeEntry.App>().filter { it.id != choice.app }
                        .map { it.id to entryLabel(it, apps) }, ::closeSurface) { model.folder(choice.app, it); choiceSheet = null; actionReturn = null }
                    is Sheet.AddToFolder -> ChoiceSheet("Move to Folder", ui.layout.home.filterIsInstance<HomeEntry.Folder>().filter { choice.app !in it.apps && it.apps.size < MAX_FOLDER_APPS }
                        .map { it.id to it.title }, ::closeSurface) { model.addToFolder(choice.app, it); choiceSheet = null; actionReturn = null }
                    else -> Unit
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 110.dp))
        }
    }
}

@Composable
private fun CyberQuickhackDock(
    palette: CyberPalette,
    dockBounds: Rect,
    dockHeight: Float,
    ui: LauncherViewModel.UiState,
    apps: Map<String, AppRecord>,
    iconSize: Float,
    density: Density,
    editing: Boolean,
    dragEntryId: String?,
    onCellBounds: (String, Rect?) -> Unit,
    model: LauncherViewModel,
    onDockBounds: (Rect) -> Unit,
    openSearch: () -> Unit,
    openEntry: (HomeEntry, Rect?) -> Unit,
    actions: (String, Rect?) -> Unit
) {
    Column(
        Modifier
            .padding(horizontal = 11.dp)
            .fillMaxWidth()
            .testTag("dock")
            .onGloballyPositioned { onDockBounds(it.boundsInRoot()) }
            .clip(CyberShape)
            .background(palette.background.copy(alpha = .90f))
            .border(1.dp, palette.structural.copy(alpha = .65f), CyberShape)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("// QUICKHACK BUFFER", color = palette.info.copy(alpha = .8f), fontFamily = CyberFont, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text("[SLOTS 01-04 // 64-BIT]", color = palette.accent.copy(alpha = .85f), fontFamily = CyberFont, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
        }
        Canvas(Modifier.fillMaxWidth().height(1.dp)) {
            drawLine(palette.structural.copy(alpha = .45f), Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
        }
        CompositionLocalProvider(LocalInDock provides true) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(dockHeight.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(DOCK_SLOTS) { slot ->
                    val id = ui.layout.dock.getOrNull(slot)
                    val slotShape = CutCornerShape(topEnd = 8.dp, bottomStart = 8.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(slotShape)
                            .background(palette.panel)
                            .border(1.dp, if (id != null) palette.structural.copy(alpha = .8f) else palette.structural.copy(alpha = .25f), slotShape)
                    ) {
                        Text(
                            "0${slot + 1}",
                            color = if (id != null) palette.accent else palette.info.copy(alpha = .4f),
                            fontFamily = CyberFont,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 2.dp)
                        )
                        if (id == null) {
                            Box(
                                Modifier.fillMaxSize().clickable { openSearch() },
                                contentAlignment = Alignment.Center
                            ) {
                                if (editing) LauncherSymbol(Icons.Outlined.Add, "Add to Dock", tint = palette.info.copy(alpha = .6f))
                            }
                        } else {
                            key(id) {
                                LauncherTile(
                                    HomeEntry.App(id),
                                    apps,
                                    iconSize.dp,
                                    false,
                                    Modifier.fillMaxSize().then(homeArrival(
                                        Offset(dockBounds.left + dockBounds.width * (slot + .5f) / DOCK_SLOTS, dockBounds.center.y),
                                        with(density) { iconSize.dp.toPx() }, id
                                    )),
                                    editing,
                                    dragEntryId == id,
                                    onClick = { openEntry(HomeEntry.App(id), it) },
                                    onActions = { actions(id, it) },
                                    onBounds = { onCellBounds(id, it) },
                                    onRemove = { model.addHome(id) }
                                )
                                DisposableEffect(id) { onDispose { onCellBounds(id, null) } }
                            }
                        }
                    }
                }
            }
        }
    }
}
