package dev.vitreo.launcher

import android.app.Application
import java.io.File

class VitreoApplication : Application() {
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        dev.vitreo.launcher.graphics.WallpaperStore.trimMemory(level)
    }

    override fun onCreate() {
        super.onCreate()
        dev.vitreo.launcher.graphics.DevicePerformanceTier.init(this)
        dev.vitreo.launcher.island.NotificationIsland.initialize(this)
        dev.vitreo.launcher.update.AppUpdates.initialize(this)
        dev.vitreo.launcher.lock.LockScreenRuntime.initialize(this)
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
