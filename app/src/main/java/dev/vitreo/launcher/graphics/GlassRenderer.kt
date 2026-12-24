package dev.vitreo.launcher.graphics

import android.content.Context
import android.graphics.*
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.vitreo.launcher.core.Appearance
import java.util.WeakHashMap
import kotlin.math.max
import kotlin.math.min

object GlassDiagnostics {
    var lastFailure: String by mutableStateOf("none")
        private set
    @Volatile var hardwareRefractionDrawn: Boolean = false
        private set
    fun rendered() { hardwareRefractionDrawn = true }
    fun failed(error: Exception) { lastFailure = "${error.javaClass.simpleName}: ${error.message?.take(600)}" }
}

data class Viewport(val width: Float = 1f, val height: Float = 1f, val screenX: Float = 0f, val screenY: Float = 0f)

/**
 * Immutable GPU BitmapShader bundle shared by ALL GlassPanels displaying the same
 * WallpaperFrame + viewport size. Eliminates 40–80 duplicate native BitmapShaders
 * while remaining thread- and HWUI DisplayList-safe (never mutated after creation).
 */
internal class WallpaperShaderSet(
    val viewportWidth: Float,
    val viewportHeight: Float,
    val sharp: BitmapShader,
    val frosted: BitmapShader,
    val fallbackSharp: BitmapShader,
    val fallbackFrosted: BitmapShader,
)

internal object SharedWallpaperShaderPool {
    private val cache = WeakHashMap<WallpaperFrame, ArrayList<WallpaperShaderSet>>()

    private fun aligned(bitmap: Bitmap, width: Float, height: Float, linear: Boolean): BitmapShader {
        val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        if (linear && Build.VERSION.SDK_INT >= 33) shader.filterMode = BitmapShader.FILTER_MODE_LINEAR
        val scale = max(width / bitmap.width, height / bitmap.height)
        val x = (width - bitmap.width * scale) * .5f
        val y = (height - bitmap.height * scale) * .5f
        shader.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(x, y)
        })
        return shader
    }

    @Synchronized
    fun get(frame: WallpaperFrame, width: Float, height: Float): WallpaperShaderSet {
        val list = cache.getOrPut(frame) { ArrayList(2) }
        for (i in 0 until list.size) {
            val item = list[i]
            if (item.viewportWidth == width && item.viewportHeight == height) return item
        }
        val created = WallpaperShaderSet(
            width,
            height,
            sharp = aligned(frame.sharp, width, height, linear = true),
            frosted = aligned(frame.frosted, width, height, linear = true),
            fallbackSharp = aligned(frame.sharp, width, height, linear = false),
            fallbackFrosted = aligned(frame.frosted, width, height, linear = false),
        )
        // Bound per-frame viewport variants (typically Home + Settings preview).
        if (list.size >= 4) list.removeAt(0)
        list.add(created)
        return created
    }

    @Synchronized
    fun trim() {
        cache.clear()
    }
}

/** Draws inside the Compose display list: no AndroidView, pre-draw listener or idle render loop. */
class GlassRenderer(private val context: Context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var frame: WallpaperFrame? = null
    private var viewport = Viewport()
    private var appearance = Appearance()
    private var radiusDp = 28f
    private var panelTint = .18f
    private var regular = false
    private var foregroundDark = false
    private var touchX = .5f
    private var touchY = .5f
    private var pressed = 0f
    private var boundShaders: WallpaperShaderSet? = null
    private var runtime: Shader? = null
    private var shaderFailed = false
    private val bounds = RectF()
    private val translatedBounds = RectF()
    private var borderWidth = 0
    private var borderHeight = 0
    private var borderDark = false

    private var lastTouchX = -1f
    private var lastTouchY = -1f
    private var lastTouchAlpha = -1
    private var cachedTouchShader: RadialGradient? = null

    fun configure(frame: WallpaperFrame?, viewport: Viewport, appearance: Appearance, radius: Float, tint: Float,
        regular: Boolean = false, touchX: Float = .5f, touchY: Float = .5f, pressed: Float = 0f, foregroundDark: Boolean = false) {
        this.frame = frame; this.viewport = viewport; this.appearance = appearance
        radiusDp = radius; panelTint = tint
        this.regular = regular; this.foregroundDark = foregroundDark; this.touchX = touchX; this.touchY = touchY; this.pressed = pressed
    }

    fun draw(canvas: Canvas, width: Int, height: Int, screenX: Float, screenY: Float, allowNewShader: Boolean = true) {
        if (width <= 0 || height <= 0) return
        val density = context.resources.displayMetrics.density
        val radius = min(radiusDp * density, min(width, height) * .5f)
        bounds.set(0f, 0f, width.toFloat(), height.toFloat())
        val f = frame
        val classic = appearance.iosClassic && appearance.themePreset != 1
        // The text's actual composition can override the system theme (Lock Screen,
        // previews, Control Center). The sampled material must follow that same ink.
        val materialDark = !foregroundDark
        val backdropBrightness = (f?.brightness ?: 0f) * (1f - appearance.wallpaperDim)
        val opacity = if (regular) max(panelTint, if (materialDark) { if (classic) .68f else .62f } else .66f)
            else max(panelTint, if (classic) (if (materialDark) .40f else .36f)
                else if (foregroundDark) .22f
                else if (backdropBrightness > .65f) .36f
                else .18f)
        val materialColor = if (classic) {
            if (materialDark) Color.rgb(28, 28, 30) else Color.rgb(246, 246, 248)
        } else if (materialDark) Color.rgb(20, 22, 28) else Color.rgb(248, 250, 254)
        if (appearance.opaquePanels || f == null || viewport.width <= 1f) {
            paint.shader = null; paint.color = materialColor
            canvas.drawRoundRect(bounds, radius, radius, paint)
            return
        }
        val shaders = SharedWallpaperShaderPool.get(f, viewport.width, viewport.height)
        val x = screenX - viewport.screenX
        val y = screenY - viewport.screenY
        var usedAgsl = false
        // ZERO COMPRESSION: Full AGSL Liquid Glass refraction & dispersion runs on EVERY API 33+ device (2–16 GB RAM).
        if (Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated && !appearance.reducedEffects && !classic &&
            !shaderFailed && (runtime != null || allowNewShader)) {
            try {
                val shader = runtime ?: Agsl.create(context).also { runtime = it }
                if (boundShaders !== shaders) {
                    Agsl.inputs(shader, shaders.sharp, shaders.frosted)
                    boundShaders = shaders
                }
                Agsl.configure(shader, width.toFloat(), height.toFloat(), x, y, radius,
                    appearance.refraction * if (regular) .85f else 1f,
                    if (regular) max(.72f, appearance.frost) else appearance.frost, opacity, materialDark,
                    touchX, touchY, pressed, density, appearance.wallpaperDim)
                paint.shader = shader; paint.color = Color.WHITE
                canvas.drawRoundRect(bounds, radius, radius, paint)
                usedAgsl = true
                GlassDiagnostics.rendered()
            } catch (e: Exception) {
                shaderFailed = true
                GlassDiagnostics.failed(e)
            }
        }
        if (!usedAgsl) {
            // Translate canvas to wallpaper viewport space so shared immutable BitmapShaders never mutate.
            translatedBounds.set(x, y, x + width, y + height)
            canvas.save()
            canvas.translate(-x, -y)
            if (!classic) {
                paint.shader = shaders.fallbackSharp; paint.color = Color.WHITE
                canvas.drawRoundRect(translatedBounds, radius, radius, paint)
            }
            val frost = if (classic) 1f else if (regular) max(.78f, appearance.frost) else appearance.frost
            paint.shader = shaders.fallbackFrosted; paint.alpha = if (classic) 255 else (frost * 255).toInt()
            canvas.drawRoundRect(translatedBounds, radius, radius, paint)
            canvas.restore()

            paint.shader = null; paint.color = Color.argb((appearance.wallpaperDim * 255).toInt(), 0, 0, 0)
            canvas.drawRoundRect(bounds, radius, radius, paint)
            paint.color = Color.argb((opacity * 255).toInt(), Color.red(materialColor), Color.green(materialColor), Color.blue(materialColor))
            canvas.drawRoundRect(bounds, radius, radius, paint)
            if (pressed > .001f) {
                val tx = width * touchX; val ty = height * touchY; val ta = (pressed * 35).toInt()
                val grad = if (cachedTouchShader != null && tx == lastTouchX && ty == lastTouchY && ta == lastTouchAlpha) {
                    cachedTouchShader!!
                } else {
                    RadialGradient(tx, ty, max(width, height).toFloat(),
                        intArrayOf(Color.argb(ta, 255, 255, 255), Color.TRANSPARENT), null, Shader.TileMode.CLAMP).also {
                        cachedTouchShader = it; lastTouchX = tx; lastTouchY = ty; lastTouchAlpha = ta
                    }
                }
                paint.shader = grad
                canvas.drawRoundRect(bounds, radius, radius, paint)
                paint.shader = null
            }
        }
        if (classic) {
            border.shader = null
            border.color = if (materialDark) Color.argb(28, 255, 255, 255) else Color.argb(16, 0, 0, 0)
            border.strokeWidth = density * .5f
            bounds.inset(border.strokeWidth * .5f, border.strokeWidth * .5f)
            canvas.drawRoundRect(bounds, max(0f, radius - .3f * density), max(0f, radius - .3f * density), border)
            return
        }
        if (width != borderWidth || height != borderHeight || materialDark != borderDark) {
            borderWidth = width; borderHeight = height; borderDark = materialDark
            border.shader = if (materialDark) {
                LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(0x78ffffff, 0x18ffffff, 0x08ffffff, 0x4cffffff), null, Shader.TileMode.CLAMP)
            } else {
                LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(0x90ffffff.toInt(), 0x25ffffff, 0x10000000, 0x22000000), null, Shader.TileMode.CLAMP)
            }
        }
        border.strokeWidth = density * .65f
        bounds.inset(border.strokeWidth * .5f, border.strokeWidth * .5f)
        canvas.drawRoundRect(bounds, max(0f, radius - .4f * density), max(0f, radius - .4f * density), border)
    }

    companion object {
        /** Pre-reads glass.agsl off the main thread during Application startup. */
        fun prewarm(context: Context) {
            if (Build.VERSION.SDK_INT >= 33) {
                runCatching { Agsl.prewarm(context.applicationContext) }
            }
        }
    }
}

@RequiresApi(33)
private object Agsl {
    @Volatile private var source: String? = null
    fun prewarm(context: Context) {
        if (source == null) {
            source = context.assets.open("glass.agsl").bufferedReader().use { it.readText() }
        }
    }
    fun create(context: Context): RuntimeShader {
        val code = source ?: context.assets.open("glass.agsl").bufferedReader().use { it.readText() }.also { source = it }
        return RuntimeShader(code)
    }
    fun inputs(shader: Shader, sharp: Shader, frosted: Shader) {
        val runtime = shader as RuntimeShader
        runtime.setInputShader("wallpaper", sharp)
        runtime.setInputShader("frosted", frosted)
    }

    fun configure(shader: Shader, width: Float, height: Float,
                  x: Float, y: Float, radius: Float, strength: Float, frost: Float, tint: Float, dark: Boolean,
                  touchX: Float, touchY: Float, pressed: Float, density: Float, dim: Float) {
        val s = shader as RuntimeShader
        s.setFloatUniform("resolution", width, height); s.setFloatUniform("origin", x, y)
        s.setFloatUniform("radius", radius); s.setFloatUniform("strength", strength)
        s.setFloatUniform("frostAmount", frost); s.setFloatUniform("tint", tint)
        s.setFloatUniform("touchPoint", touchX * width, touchY * height); s.setFloatUniform("pressed", pressed)
        s.setFloatUniform("pixelDensity", density)
        s.setFloatUniform("wallpaperDim", dim)
        val color = if (dark) .065f else .96f
        s.setFloatUniform("tintColor", color, color, if (dark) .09f else .99f)
    }
}
