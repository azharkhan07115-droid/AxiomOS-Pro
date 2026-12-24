package dev.vitreo.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Process
import android.os.Build
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

data class AppRecord(val id: String, val label: String, val packageName: String, val icon: Bitmap?,
    val category: Int = -1, val monochromeIcon: Bitmap? = null, val iconRevision: Long = 0)

/** The adaptive foreground may be an opaque color plate. Only use the optional
 * Android monochrome layer for effects that tint the entire alpha mask. */
internal fun rasterizeAppIcon(drawable: Drawable): Pair<Bitmap, Bitmap?> {
    val size = 128
    if (drawable !is AdaptiveIconDrawable) return drawable.toBitmap(size, size, Bitmap.Config.ARGB_8888) to null
    val icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(icon)
    drawable.background?.apply { setBounds(0, 0, size, size); draw(canvas) }
    drawable.foreground?.apply { setBounds(-32, -32, 160, 160); draw(canvas) }
    val monochrome = if (Build.VERSION.SDK_INT >= 33) runCatching {
        drawable.monochrome?.let { layer ->
            val glyph = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            layer.setBounds(-32, -32, 160, 160)
            layer.draw(Canvas(glyph))
            glyph.takeIf(::hasIconSilhouette)
        }
    }.getOrNull() else null
    return icon to monochrome
}

private fun hasIconSilhouette(bitmap: Bitmap): Boolean {
    val row = IntArray(bitmap.width)
    var ink = 0
    for (y in 4 until bitmap.height step 8) {
        bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
        for (x in 4 until row.size step 8) if (row[x].ushr(24) >= 32) ink++
    }
    // Reject empty and nearly full-bleed masks, which produce a blank square.
    return ink in 3..240
}

/** Launchable activities in this Android user. Adaptive artwork is rendered before applying our mask. */
class AppCatalog(private val context: Context) {
    private data class Launchable(val component: ComponentName, val activity: ActivityInfo,
        val label: () -> CharSequence, val icon: () -> Drawable)
    data class QueryStats(val launcherActivities: Int = 0, val intentActivities: Int = 0, val queryFailure: String = "none")
    @Volatile var queryStats = QueryStats()
        private set
    private class Artwork(val updated: Long, val iconResource: Int, val labelResource: Int,
        val record: AppRecord, val load: () -> Drawable)

    @Volatile private var artwork = emptyMap<String, Artwork>()
    private var nextRevision = 0L
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val iconDispatcher = Dispatchers.IO.limitedParallelism(2)
    private val icons = object : LruCache<Long, Pair<Bitmap, Bitmap?>>(6 * 1024 * 1024) {
        override fun sizeOf(key: Long, value: Pair<Bitmap, Bitmap?>): Int =
            value.first.allocationByteCount + (value.second?.allocationByteCount ?: 0)
    }
    private val dirtyPackages = ConcurrentLinkedQueue<String>()
    private val clearArtwork = AtomicBoolean(false)
    private var configuration: Configuration? = null

    fun invalidate(packageName: String? = null) {
        // Package callbacks run on Main. Never wait there for the IO query's
        // bitmap/rendering lock: boot-time package changes can otherwise stall frames.
        if (packageName == null) clearArtwork.set(true) else dirtyPackages.add(packageName)
    }

    @Synchronized
    @Suppress("DEPRECATION")
    fun load(checkActive: () -> Unit = {}): List<AppRecord> {
        val invalidated = mutableSetOf<String>()
        while (true) invalidated.add(dirtyPackages.poll() ?: break)
        val pm = context.packageManager
        val currentConfiguration = context.resources.configuration
        val reset = clearArtwork.getAndSet(false) || configuration != currentConfiguration
        val previous = if (reset) emptyMap() else artwork
        val collator = Collator.getInstance(Locale.ENGLISH)
        val packageUpdates = mutableMapOf<String, Long>()
        // LauncherApps supplies Android's effective component state, including icon aliases
        // enabled at runtime (Telegram, for example). ActivityInfo.enabled only describes
        // the manifest default: filtering it a second time hides those enabled aliases.
        val launcher = context.getSystemService(LauncherApps::class.java)
        val native = runCatching { launcher.getActivityList(null, Process.myUserHandle()).map { info ->
            Launchable(info.componentName, info.activityInfo, { info.label }, { info.getIcon(0) })
        } }
        val intents = runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { info ->
            Launchable(ComponentName(info.activityInfo.packageName, info.activityInfo.name), info.activityInfo,
                { info.loadLabel(pm) }, { info.loadIcon(pm) })
        } }
        if (native.isFailure && intents.isFailure) {
            dirtyPackages.addAll(invalidated)
            if (reset) clearArtwork.set(true)
            throw checkNotNull(native.exceptionOrNull())
        }
        queryStats = QueryStats(native.getOrNull()?.size ?: 0, intents.getOrNull()?.size ?: 0,
            listOfNotNull(native.exceptionOrNull(), intents.exceptionOrNull()).joinToString { it.javaClass.simpleName }.ifEmpty { "none" })
        // Union the two public launcher queries. A vendor-specific omission or one
        // failed service must not silently discard otherwise launchable activities.
        val next = mutableMapOf<String, Artwork>()
        val records = (native.getOrDefault(emptyList()) + intents.getOrDefault(emptyList())).asSequence()
            .distinctBy { it.component }
            .filter { it.activity.exported && it.component.packageName != context.packageName }
            .map { info ->
                checkActive()
                val component = info.component
                val id = component.flattenToString()
                val updated = packageUpdates.getOrPut(component.packageName) {
                    runCatching { pm.getPackageInfo(component.packageName, 0).lastUpdateTime }.getOrDefault(-1L)
                }
                val label = runCatching { info.label().toString().trim() }.getOrDefault("")
                    .ifBlank { component.packageName }
                val activity = info.activity
                val source = previous[id]?.takeIf {
                    component.packageName !in invalidated && it.updated == updated &&
                        it.iconResource == activity.iconResource && it.labelResource == activity.labelRes &&
                        it.record.label == label && it.record.category == activity.applicationInfo.category
                } ?: Artwork(updated, activity.iconResource, activity.labelRes,
                    AppRecord(id, label, component.packageName, null, activity.applicationInfo.category,
                        iconRevision = ++nextRevision), info.icon)
                next[id] = source
                source.record
            }.toList().sortedWith { a, b ->
                collator.compare(a.label, b.label).takeIf { it != 0 } ?: a.id.compareTo(b.id)
            }
        checkActive()
        artwork = next
        configuration = Configuration(currentConfiguration)
        return records
    }

    internal fun cachedArtwork(record: AppRecord): Pair<Bitmap, Bitmap?>? = icons.get(record.iconRevision)

    internal suspend fun loadArtwork(record: AppRecord): Pair<Bitmap, Bitmap?>? {
        val source = artwork[record.id]?.takeIf { it.record === record } ?: return null
        return withContext(iconDispatcher) {
            synchronized(source) {
                cachedArtwork(record) ?: runCatching { rasterizeAppIcon(source.load()) }.getOrNull()?.also {
                    // An updated package has its own cache key. Keep live Compose bitmaps valid.
                    icons.put(record.iconRevision, it)
                }
            }
        }
    }

    /** Confirm removal separately from a missing launcher activity. */
    @Suppress("DEPRECATION")
    fun confirmedRemovedPackages(known: Set<String>, apps: List<AppRecord>, unavailable: Set<String> = emptySet()): Set<String> {
        // Also clean old ghosts after the launcher was stopped during uninstall.
        // Both package APIs must confirm absence; disabled apps, alias changes,
        // update/storage transitions and query errors keep their placements.
        if (queryStats.queryFailure != "none") return emptySet()
        val live = apps.mapTo(mutableSetOf()) { it.packageName }
        val launcher = context.getSystemService(LauncherApps::class.java)
        fun absent(query: () -> Any?): Boolean = try { query() == null }
            catch (_: PackageManager.NameNotFoundException) { true }
            catch (_: Exception) { false }
        return known.map { it.substringBefore('/') }.distinct().filterTo(mutableSetOf()) { name ->
            name !in live && name !in unavailable && absent {
                launcher.getApplicationInfo(name, PackageManager.MATCH_DISABLED_COMPONENTS, Process.myUserHandle())
            } && absent {
                try {
                    if (Build.VERSION.SDK_INT >= 35) context.packageManager.getApplicationInfo(name,
                        PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_DISABLED_COMPONENTS.toLong() or PackageManager.MATCH_ARCHIVED_PACKAGES))
                    else context.packageManager.getApplicationInfo(name, PackageManager.MATCH_DISABLED_COMPONENTS)
                } catch (_: PackageManager.NameNotFoundException) {
                    // An unmounted APK can leave an installed package setting.
                    // A deleted package retaining data has FLAG_INSTALLED clear.
                    context.packageManager.getApplicationInfo(name,
                        PackageManager.MATCH_UNINSTALLED_PACKAGES or PackageManager.MATCH_DISABLED_COMPONENTS)
                        .takeIf { it.flags and android.content.pm.ApplicationInfo.FLAG_INSTALLED != 0 }
                }
            }
        }
    }

    /** Preserve placement when an app swaps its launcher alias to change its icon. */
    @Suppress("DEPRECATION")
    fun aliasReplacements(known: Set<String>, apps: List<AppRecord>): Map<String, String> {
        val live = apps.mapTo(mutableSetOf()) { it.id }
        val byPackage = apps.groupBy { it.packageName }
        val pm = context.packageManager
        fun target(id: String): String? = runCatching {
            val component = checkNotNull(ComponentName.unflattenFromString(id))
            val info = pm.getActivityInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS)
            info.targetActivity ?: info.name
        }.getOrNull()
        return known.asSequence().filter { it !in live }.mapNotNull { old ->
            val component = ComponentName.unflattenFromString(old) ?: return@mapNotNull null
            val candidates = byPackage[component.packageName] ?: return@mapNotNull null
            val oldTarget = target(old) ?: return@mapNotNull null
            val matches = candidates.filter { target(it.id) == oldTarget }
            matches.singleOrNull()?.let { old to it.id }
        }.toMap()
    }

    @Suppress("DEPRECATION")
    fun preferredDock(apps: List<AppRecord>): List<String> {
        val intents = listOf(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org")).addCategory(Intent.CATEGORY_BROWSABLE),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC))
        val hints = listOf(listOf("dialer", "phone"), listOf("browser", "chrome", "firefox"),
            listOf("messaging", "messages", "mms"), listOf("music", "audio", "spotify"))
        val result = mutableListOf<String>()
        intents.forEachIndexed { index, intent ->
            val preferred = context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
            val app = apps.firstOrNull { it.packageName == preferred && it.id !in result }
                ?: apps.firstOrNull { it.id !in result && hints[index].any(it.packageName::contains) }
            app?.let { result.add(it.id) }
        }
        return (result + apps.map { it.id }).distinct().take(4)
    }
}
