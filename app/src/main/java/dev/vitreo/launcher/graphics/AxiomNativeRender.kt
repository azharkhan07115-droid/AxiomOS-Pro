package dev.vitreo.launcher.graphics

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

/**
 * Hardware performance tier detector (auto-enables 0-lag budgets on <= 4.5 GB RAM devices).
 */
object DevicePerformanceTier {
    @Volatile var isLowRam: Boolean = false
        private set
    @Volatile var totalRamGb: Float = 0f
        private set

    fun init(context: Context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        totalRamGb = mi.totalMem / 1_073_741_824f
        isLowRam = am?.isLowRamDevice == true || (mi.totalMem in 1L..4_831_838_208L)
    }
}

/**
 * Kotlin JNI bridge to `libaxiom_render.so` (16 KB aligned C++20 native rendering engine).
 * Falls back cleanly to pure Kotlin inside host JVM unit tests when native `.so` is absent.
 */
object AxiomNativeRender {
    private val loaded: Boolean = runCatching {
        System.loadLibrary("axiom_render")
        true
    }.getOrDefault(false)

    val isNativeLoaded: Boolean get() = loaded

    fun engineInfo(): String = if (loaded) {
        runCatching { nativeEngineInfo() }.getOrDefault("AxiomOS C++20 RenderCore")
    } else {
        "AxiomOS Fallback Engine (JVM)"
    }

    /**
     * Zero-JVM-allocation Gaussian-approximated blur + anti-banding micro-dither + Rec.709 luminance.
     * Mutates `dst` directly via `AndroidBitmap_lockPixels`.
     */
    fun blurAndLuminance(src: Bitmap, dst: Bitmap, radius: Int = 4, passes: Int = 3): Float {
        if (loaded && src.config == Bitmap.Config.ARGB_8888 && dst.config == Bitmap.Config.ARGB_8888) {
            return runCatching { nativeBlurAndLuminance(src, dst, radius, passes) }
                .getOrElse { fallbackBlurAndLuminance(src, dst, radius, passes) }
        }
        return fallbackBlurAndLuminance(src, dst, radius, passes)
    }

    /**
     * Zero-allocation 64-bit FNV-1a + Murmur3 pixel digest for wallpapers & depth cache keys.
     */
    fun fastBitmapHash(bitmap: Bitmap): String {
        val rawHash = if (loaded) {
            runCatching { nativeFastBitmapHash(bitmap) }.getOrNull()
        } else null
        return if (rawHash != null && rawHash != 0L) {
            java.lang.Long.toUnsignedString(rawHash, 16) + ":${bitmap.width}:${bitmap.height}"
        } else {
            // Ultra-light fallback sampling corners & center (zero full ByteBuffer copy!)
            var h = 1125899906842597L
            val stepX = max(1, bitmap.width / 16)
            val stepY = max(1, bitmap.height / 16)
            var y = 0
            while (y < bitmap.height) {
                var x = 0
                while (x < bitmap.width) {
                    h = 31L * h + bitmap.getPixel(x, y).toLong()
                    x += stepX
                }
                y += stepY
            }
            java.lang.Long.toUnsignedString(h, 16) + ":${bitmap.width}:${bitmap.height}"
        }
    }

    fun generateGrainBitmap(size: Int = 64, alphaMax: Int = 12): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        if (loaded) runCatching { nativeGenerateGrain(bmp, alphaMax) }
        return bmp
    }

    private fun fallbackBlurAndLuminance(src: Bitmap, dst: Bitmap, radius: Int, passes: Int): Float {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var lum = 0f
        repeat(8) { r ->
            val sy = min(h - 1, ((r + 0.5f) * h / 8f).toInt())
            repeat(6) { c ->
                val sx = min(w - 1, ((c + 0.5f) * w / 6f).toInt())
                val px = pixels[sy * w + sx]
                lum += (0.2126f * Color.red(px) + 0.7152f * Color.green(px) + 0.0722f * Color.blue(px)) / 255f
            }
        }
        val tmp = IntArray(pixels.size)
        val n = radius * 2 + 1
        repeat(passes.coerceIn(1, 4)) {
            for (y in 0 until h) {
                val off = y * w
                for (x in 0 until w) {
                    var sr = 0; var sg = 0; var sb = 0
                    for (k in -radius..radius) {
                        val px = pixels[off + (x + k).coerceIn(0, w - 1)]
                        sr += (px ushr 16) and 255; sg += (px ushr 8) and 255; sb += px and 255
                    }
                    tmp[off + x] = (0xFF shl 24) or ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
                }
            }
            for (x in 0 until w) {
                for (y in 0 until h) {
                    var sr = 0; var sg = 0; var sb = 0
                    for (k in -radius..radius) {
                        val px = tmp[(y + k).coerceIn(0, h - 1) * w + x]
                        sr += (px ushr 16) and 255; sg += (px ushr 8) and 255; sb += px and 255
                    }
                    pixels[y * w + x] = (0xFF shl 24) or ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
                }
            }
        }
        dst.setPixels(pixels, 0, w, 0, 0, w, h)
        return lum / 48f
    }

    @JvmStatic private external fun nativeEngineInfo(): String
    @JvmStatic private external fun nativeBlurAndLuminance(src: Bitmap, dst: Bitmap, radius: Int, passes: Int): Float
    @JvmStatic private external fun nativeFastBitmapHash(bitmap: Bitmap): Long
    @JvmStatic private external fun nativeGenerateGrain(dst: Bitmap, alphaMax: Int)
}
