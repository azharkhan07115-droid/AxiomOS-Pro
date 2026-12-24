package dev.vitreo.launcher

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.Stage
import dev.vitreo.launcher.core.Appearance
import dev.vitreo.launcher.lock.LockScreenActivity
import dev.vitreo.launcher.lock.LockScreenRuntime
import dev.vitreo.launcher.ui.HomeRevealSerialKey
import dev.vitreo.launcher.ui.LauncherReadyKey
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicBoolean

/** Last, isolated phase only: changes emulator-wide HOME and secure credentials, restores both. */
@RunWith(AndroidJUnit4::class)
class LockScreenDeviceTest {
    companion object {
        private const val PIN = "24681357" // Disposable emulator fixture, never a real user's credential.
        private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
        private val context get() = ApplicationProvider.getApplicationContext<Context>()
        private fun shell(command: String): String = instrumentation.uiAutomation.executeShellCommand(command).use { fd ->
            java.io.FileInputStream(fd.fileDescriptor).bufferedReader().use { it.readText() }
        }
        private fun await(label: String, predicate: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + 15_000
            while (!predicate()) {
                check(SystemClock.uptimeMillis() < deadline) { "Timed out: $label" }
                SystemClock.sleep(100)
            }
        }
        private fun systemNode(id: String): android.view.accessibility.AccessibilityNodeInfo? =
            instrumentation.uiAutomation.windows.asSequence().mapNotNull { it.root }
                .filter { it.packageName?.toString() == "com.android.systemui" }
                .flatMap { it.findAccessibilityNodeInfosByViewId("com.android.systemui:id/$id").asSequence() }
                .firstOrNull { it.isVisibleToUser }
        private fun enterPin(pin: String = PIN) {
            await("native PIN entry is ready") { systemNode("pinEntry")?.isFocused == true }
            // On API 31 the entry can receive focus before SystemUI exposes its keypad.
            fun tapKey(id: String) {
                await("native PIN key ready") {
                    val key = systemNode(id) ?: return@await false
                    key.isEnabled && key.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                }
            }
            pin.forEach { tapKey("key$it") }
            tapKey("key_enter")
        }
        @JvmField @ClassRule val device = object : ExternalResource() {
            private var home: String? = null
            private var timeout: String? = null
            private var instant: String? = null
            private var immersiveConfirmation: String? = null
            private var pinInstalled = false
            override fun before() {
                check(shell("getprop ro.kernel.qemu").trim() == "1") { "Refusing credential changes on a physical device." }
                check(!context.getSystemService(KeyguardManager::class.java).isDeviceSecure) { "Emulator must not have a pre-existing credential." }
                val automation = instrumentation.uiAutomation
                val service = checkNotNull(automation.serviceInfo)
                service.flags = service.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                automation.serviceInfo = service
                shell("input keyevent KEYCODE_WAKEUP"); shell("wm dismiss-keyguard")
                await("unsecured emulator keyguard dismissed before setting the fixture PIN") {
                    val keyguard = context.getSystemService(KeyguardManager::class.java)
                    !keyguard.isDeviceLocked && !keyguard.isKeyguardLocked &&
                        context.getSystemService(android.os.PowerManager::class.java).isInteractive
                }
                home = checkNotNull(shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
                    .lineSequence().lastOrNull { it.matches(Regex("[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+")) })
                timeout = shell("settings get secure lock_screen_lock_after_timeout").trim()
                instant = shell("settings get secure lockscreen.power_button_instantly_locks").trim()
                immersiveConfirmation = shell("settings get secure immersive_mode_confirmations").trim()
                // As in Android CTS, acknowledge the one-time fullscreen tutorial in the fixture.
                // Its delayed system window otherwise steals focus during the first drag.
                shell("settings put secure immersive_mode_confirmations confirmed")
                check(shell("locksettings set-pin $PIN").startsWith("Pin set to "))
                pinInstalled = true
                shell("settings put secure lock_screen_lock_after_timeout 0")
                shell("settings put secure lockscreen.power_button_instantly_locks 1")
                shell("cmd package set-home-activity ${context.packageName}/dev.vitreo.launcher.MainActivity")
                check(shell("pm install -r -t /data/local/tmp/vitreo-uninstall-fixture.apk").contains("Success"))
                shell("cmd notification allow_listener ${context.packageName}/dev.vitreo.launcher.data.VitreoNotificationListener")
                shell("pm grant dev.vitreo.fixture.uninstall android.permission.POST_NOTIFICATIONS")
                shell("am start -W -n dev.vitreo.fixture.uninstall/.MainActivity --ez postNotifications true")
                shell("am start -W -a android.intent.action.MAIN -c android.intent.category.HOME")
            }
            override fun after() {
                instrumentation.runOnMainSync { LockScreenRuntime.setEnabled(context, false) }
                try {
                    // Teardown must restore our fixture even when a body failed while still locked.
                    // Authentication assertions above never use privileged clearing as an unlock path.
                    if (pinInstalled) {
                        check(shell("locksettings clear --old $PIN").contains("Lock credential cleared"))
                        await("fixture credential removed") { !context.getSystemService(KeyguardManager::class.java).isDeviceSecure }
                    }
                    shell("input keyevent KEYCODE_WAKEUP"); shell("wm dismiss-keyguard")
                } finally {
                    listOf("lock_screen_lock_after_timeout" to timeout, "lockscreen.power_button_instantly_locks" to instant).forEach { (key, value) ->
                        if (value == "null" || value == null) shell("settings delete secure $key")
                        else { check(value.matches(Regex("[0-9]+"))); shell("settings put secure $key $value") }
                    }
                    when (immersiveConfirmation) {
                        "confirmed" -> shell("settings put secure immersive_mode_confirmations confirmed")
                        "" -> shell("settings put secure immersive_mode_confirmations ''")
                        "null", null -> shell("settings delete secure immersive_mode_confirmations")
                        else -> error("Unexpected immersive tutorial fixture state")
                    }
                    home?.let { shell("cmd package set-home-activity $it") }
                    shell("cmd notification disallow_listener ${context.packageName}/dev.vitreo.launcher.data.VitreoNotificationListener")
                    shell("pm uninstall dev.vitreo.fixture.uninstall")
                    instrumentation.runOnMainSync {
                        Stage.values().flatMap { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it) }
                            .filter { it is MainActivity || it is LockScreenActivity }.distinct().forEach { it.finishAndRemoveTask() }
                    }
                }
            }
        }
    }
    @get:Rule val compose = createEmptyComposeRule()
    private val keyguard get() = context.getSystemService(KeyguardManager::class.java)
    private fun lockActivity(): LockScreenActivity? {
        var result: LockScreenActivity? = null
        instrumentation.runOnMainSync {
            result = listOf(Stage.RESUMED, Stage.PAUSED, Stage.STARTED, Stage.STOPPED).flatMap {
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it)
            }.filterIsInstance<LockScreenActivity>().firstOrNull { !it.isFinishing }
        }
        return result
    }
    private fun prepareAndWake(fromPreview: Boolean = false, quick: Boolean = false, systemUnlock: Boolean = false) {
        instrumentation.runOnMainSync {
            LockScreenRuntime.configure(Appearance(reducedEffects = true, lockScreen =
                dev.vitreo.launcher.core.LockScreenSettings(showSystemUnlock = systemUnlock, idleTimeoutSeconds = 30)))
            assertNull(LockScreenRuntime.setEnabled(context, true))
        }
        shell("am start -W -n dev.vitreo.fixture.uninstall/.MainActivity")
        if (fromPreview) {
            instrumentation.runOnMainSync { LockScreenActivity.preview(context, Appearance(reducedEffects = true)) }
            await("preview focused") { lockActivity()?.let { it.preview && it.hasWindowFocus() } == true }
        }
        shell("input keyevent KEYCODE_SLEEP")
        if (quick) await("Android has secured the quick power cycle") { keyguard.isDeviceLocked }
        else await("real keyguard locked with custom activity prepared while asleep") { keyguard.isDeviceLocked && lockActivity()?.preview == false }
        shell("input keyevent KEYCODE_WAKEUP")
        await("custom lock has input focus") { lockActivity()?.let { !it.preview && it.hasWindowFocus() } == true }
        compose.onNodeWithTag("lock_screen").assertIsDisplayed()
        compose.onNodeWithTag("lock_close").assertContentDescriptionEquals("Use system lock screen")
        assertTrue(keyguard.isKeyguardLocked)
        assertTrue(keyguard.isDeviceLocked)
    }
    private fun awaitSystemAuth() {
        await("Android authentication owns focus") {
            keyguard.isDeviceLocked && lockActivity()?.hasWindowFocus() == false && systemNode("pinEntry")?.isFocused == true
        }
    }
    @Test fun upwardGestureRequiresRealAndroidPinAndReturnsToPreviousApp() {
        prepareAndWake(quick = true)
        compose.onNodeWithTag("lock_system_unlock").assertDoesNotExist()
        val gesture = compose.onNodeWithTag("lock_swipe").fetchSemanticsNode().boundsInRoot
        val header = compose.onNodeWithTag("lock_header").fetchSemanticsNode().boundsInRoot
        val shortcuts = compose.onNodeWithTag("lock_shortcuts").fetchSemanticsNode().boundsInRoot
        assertTrue("Gesture starts below system status / camera band", gesture.top >= header.bottom)
        assertTrue("Gesture ends above bottom controls and Android navigation", gesture.bottom < shortcuts.top)
        val density = context.resources.displayMetrics.density
        val clock = compose.onNodeWithTag("lock_clock").fetchSemanticsNode().boundsInRoot
        // The notification stack scrolls independently. Exercise the documented clock-area
        // unlock gesture, keeping its entire path away from Android's navigation edges.
        val startY = (clock.bottom - gesture.top - 4f * density).coerceAtLeast(161f * density)
        compose.onNodeWithTag("lock_swipe").performTouchInput {
            val start = Offset(center.x * .5f, startY)
            swipe(start, start - Offset(0f, 30f * density), 350)
        }
        assertTrue(lockActivity()?.hasWindowFocus() == true)
        assertTrue(keyguard.isDeviceLocked)
        compose.onNodeWithTag("lock_swipe").performTouchInput {
            val start = Offset(center.x * .5f, startY)
            swipe(start, start - Offset(0f, 160f * density), 500)
        }
        awaitSystemAuth()
        enterPin("11111111")
        await("Android rejects incorrect PIN") {
            instrumentation.uiAutomation.windows.any { it.root?.findAccessibilityNodeInfosByText("Wrong PIN")?.isNotEmpty() == true }
        }
        assertTrue("An incorrect PIN must never unlock", keyguard.isDeviceLocked)
        enterPin()
        await("real authenticated unlock") { !keyguard.isDeviceLocked && lockActivity() == null }
        await("return to previous app") {
            instrumentation.uiAutomation.windows.any { it.isFocused && it.root?.packageName?.toString() == "dev.vitreo.fixture.uninstall" }
        }
        prepareAndWake(quick = true)
        await("lock notification available independently of Home Notification Center") {
            dev.vitreo.launcher.data.lockNotices(dev.vitreo.launcher.data.SystemBridge.state.value.notices).isNotEmpty()
        }
        compose.onNodeWithText("A real Android notification displayed by Vitreo.").assertDoesNotExist()
        compose.onNodeWithTag("lock_notifications").onChildren().onFirst().performClick()
        awaitSystemAuth()
        android.os.SystemClock.sleep(10_500)
        assertTrue("Waiting at the native PIN screen must not authenticate", keyguard.isDeviceLocked)
        enterPin()
        await("authenticated notification destination survives private lock task removal") {
            !keyguard.isDeviceLocked && lockActivity() == null &&
                instrumentation.uiAutomation.windows.any { it.isFocused && it.root?.findAccessibilityNodeInfosByText("Opened from notification")?.isNotEmpty() == true }
        }

    }
    @Test fun cancellingAuthenticationAndDisablingPreserveNativeKeyguard() {
        prepareAndWake(fromPreview = true, quick = true, systemUnlock = true)
        compose.onNodeWithTag("lock_system_unlock").assertIsDisplayed()
        instrumentation.runOnMainSync { LockScreenRuntime.configure(Appearance(reducedEffects = true)) }
        compose.onNodeWithTag("lock_system_unlock").assertDoesNotExist()
        instrumentation.runOnMainSync { LockScreenRuntime.configure(Appearance(reducedEffects = true, lockScreen =
            dev.vitreo.launcher.core.LockScreenSettings(showSystemUnlock = true))) }
        compose.onNodeWithTag("lock_system_unlock").performClick()
        await("shortcut reveals native keyguard without authentication") {
            lockActivity() == null && keyguard.isDeviceLocked && keyguard.isKeyguardLocked &&
                instrumentation.uiAutomation.windows.any { it.isFocused && it.root?.packageName?.toString() == "com.android.systemui" }
        }
        prepareAndWake(quick = true, systemUnlock = true)
        val density = context.resources.displayMetrics.density
        val gesture = compose.onNodeWithTag("lock_swipe").fetchSemanticsNode().boundsInRoot
        val clock = compose.onNodeWithTag("lock_clock").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("lock_swipe").performTouchInput {
            val start = Offset(center.x * .5f, (clock.bottom - gesture.top - 4f * density).coerceAtLeast(161f * density))
            swipe(start, start - Offset(0f, 160f * density), 500)
        }
        await("fingerprint swipe hands control to the still-locked native keyguard") {
            lockActivity() == null && keyguard.isDeviceLocked && keyguard.isKeyguardLocked &&
                instrumentation.uiAutomation.windows.any { it.isFocused && it.root?.packageName?.toString() == "com.android.systemui" }
        }
        prepareAndWake(quick = true, systemUnlock = true)
        compose.onNodeWithTag("lock_unlock").performClick()
        awaitSystemAuth()
        shell("input keyevent KEYCODE_SLEEP")
        await("display off during native authentication") { !context.getSystemService(android.os.PowerManager::class.java).isInteractive }
        shell("input keyevent KEYCODE_WAKEUP")
        await("quick wake recovers the custom lock input") { lockActivity()?.hasWindowFocus() == true }
        assertTrue(keyguard.isDeviceLocked)
        compose.onNodeWithTag("lock_unlock").assertIsEnabled().performClick()
        awaitSystemAuth()
        shell("input keyevent KEYCODE_BACK")
        await("cancel returns to custom screen") { lockActivity()?.hasWindowFocus() == true }
        assertTrue(keyguard.isDeviceLocked)
        compose.onNodeWithTag("lock_unlock").assertIsEnabled()
        instrumentation.runOnMainSync { LockScreenRuntime.configure(Appearance(reducedEffects = true,
            lockScreen = dev.vitreo.launcher.core.LockScreenSettings(idleTimeoutSeconds = 5))) }
        // Changing the timeout must rearm the deadline without an injected coordinate tap.
        await("idle surface returns to native keyguard") { lockActivity() == null }
        assertTrue("Idle handoff must not unlock Android", keyguard.isDeviceLocked)
        instrumentation.runOnMainSync { assertNull(LockScreenRuntime.setEnabled(context, false)) }
        await("disabled custom screen removed") { lockActivity() == null }
        assertTrue("Turning appearance off must never dismiss keyguard", keyguard.isDeviceLocked)
        shell("wm dismiss-keyguard")
        enterPin()
        await("native unlock still works") { !keyguard.isDeviceLocked }
        shell("input keyevent KEYCODE_HOME")
        val home = compose.onNodeWithTag("launcher_root")
        home.assertIsDisplayed()
        compose.waitUntil(15_000) { home.fetchSemanticsNode().config[LauncherReadyKey] }
        val before = home.fetchSemanticsNode().config[HomeRevealSerialKey]
        lateinit var main: MainActivity
        instrumentation.runOnMainSync {
            main = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>().single()
        }
        val motion = ViewModelProvider(main)[LauncherViewModel::class.java].homeUnlock
        val frameSeen = AtomicBoolean(false)
        val listeners = mutableMapOf<MainActivity, ViewTreeObserver.OnPreDrawListener>()
        val lifecycleMonitor = ActivityLifecycleMonitorRegistry.getInstance()
        val observeHome = ActivityLifecycleCallback { activity, stage ->
            if (activity is MainActivity && stage == Stage.RESUMED && activity !in listeners) {
                val listener = ViewTreeObserver.OnPreDrawListener {
                    if (!frameSeen.get() && motion.serial == before + 1 &&
                        motion.progress.value in 0.01f..0.95f &&
                        activity.window.decorView.windowVisibility == View.VISIBLE &&
                        !keyguard.isKeyguardLocked) frameSeen.set(true)
                    true
                }
                activity.window.decorView.viewTreeObserver.addOnPreDrawListener(listener)
                listeners[activity] = listener
            }
        }
        val originalScales = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
            .associateWith { shell("settings get global $it").trim() }
        originalScales.keys.forEach { shell("settings put global $it 1") }
        instrumentation.runOnMainSync {
            lifecycleMonitor.addLifecycleCallback(observeHome)
            observeHome.onActivityLifecycleChanged(main, Stage.RESUMED)
        }
        try {
            await("system animator enabled") { android.animation.ValueAnimator.areAnimatorsEnabled() }
            shell("input keyevent KEYCODE_SLEEP")
            await("native keyguard locks over Home") { keyguard.isDeviceLocked }
            await("the incoming workspace is prepared while the display is off") { motion.progress.value == 0f }
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
            enterPin()
            await("an intermediate radial frame draws in uncovered Home after Android unlocks") { frameSeen.get() }
            await("radial reveal settles on Home") { motion.progress.value == 1f }
        } finally {
            instrumentation.runOnMainSync {
                lifecycleMonitor.removeLifecycleCallback(observeHome)
                listeners.forEach { (activity, listener) ->
                    activity.window.decorView.viewTreeObserver.removeOnPreDrawListener(listener)
                }
            }
            originalScales.forEach { (setting, scale) ->
                if (scale == "null") shell("settings delete global $setting")
                else {
                    check(scale.matches(Regex("[0-9.]+")))
                    shell("settings put global $setting $scale")
                }
            }
        }
        shell("input keyevent KEYCODE_HOME")
        compose.waitForIdle()
        assertEquals("HOME after an unlock must not replay the entrance", before + 1,
            home.fetchSemanticsNode().config[HomeRevealSerialKey])

        instrumentation.runOnMainSync {
            val resumed = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>().single()
            assertSame(motion, ViewModelProvider(resumed)[LauncherViewModel::class.java].homeUnlock)
            // Reproduce a reveal whose animation stopped before supplying a frame.
            motion.sleep(keyguardLocked = true)
            assertEquals(before + 2, motion.beginReveal(SystemClock.uptimeMillis()))
            resumed.window.decorView.invalidate()
        }
        await("visible Home restores the icons even when no animation frames arrive") {
            var settled = false
            instrumentation.runOnMainSync { settled = motion.progress.value == 1f }
            settled
        }
        home.assertIsDisplayed()
    }
}
