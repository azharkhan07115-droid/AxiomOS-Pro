package dev.vitreo.launcher

import android.app.Application
import android.os.Process
import dev.vitreo.launcher.graphics.DevicePerformanceTier
import dev.vitreo.launcher.graphics.GlassRenderer
import dev.vitreo.launcher.graphics.WallpaperStore
import dev.vitreo.launcher.island.NotificationIsland
import dev.vitreo.launcher.lock.LockScreenRuntime
import java.io.File

class VitreoApplication : Application() {
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        WallpaperStore.trimMemory(level)
    }

    override fun onCreate() {
        super.onCreate()
        DevicePerformanceTier.init(this)
        // Pre-read glass.agsl off the main thread so first Home frame avoids asset IO stall.
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            GlassRenderer.prewarm(this)
        }, "axiom-shader-prewarm").apply { isDaemon = true }.start()
        NotificationIsland.initialize(this)
        LockScreenRuntime.initialize(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            // Local only. Export is a separate, explicit user action.
            runCatching {
                File(filesDir, "last-crash.txt").writeText(
                    "AxiomOS ${BuildConfig.VERSION_NAME}\n${throwable.stackTraceToString().take(32768)}")
            }
            if (previous != null) previous.uncaughtException(thread, throwable)
            else { android.os.Process.killProcess(android.os.Process.myPid()); kotlin.system.exitProcess(1) }
        }
    }
}
