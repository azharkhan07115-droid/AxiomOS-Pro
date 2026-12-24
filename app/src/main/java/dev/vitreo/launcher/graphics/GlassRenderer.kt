package dev.vitreo.launcher.graphics

import android.content.Context
import android.graphics.*
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.vitreo.launcher.core.Appearance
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
    private var sharp: BitmapShader? = null
    private var frosted: BitmapShader? = null
    private var fallback: BitmapShader? = null
    private var fallbackSharp: BitmapShader? = null
    private var runtime: Shader? = null
    private var shaderFailed = false
    private var shaderWidth = 0f
    private var shaderHeight = 0f
    private var inputChanged = true
    private val matrix = Matrix()
    private val bounds = RectF()
    private var borderWidth = 0
    private var borderHeight = 0
    private var borderDark = false

    fun configure(frame: WallpaperFrame?, viewport: Viewport, appearance: Appearance, radius: Float, tint: Float,
        regular: Boolean = false, touchX: Float = .5f, touchY: Float = .5f, pressed: Float = 0f, foregroundDark: Boolean = false) {
        if (this.frame !== frame) {
            this.frame = frame
            inputChanged = true
            sharp = frame?.let { texture(it.sharp) }
            frosted = frame?.let { texture(it.frosted) }
            fallbackSharp = frame?.let { BitmapShader(it.sharp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            fallback = frame?.let { BitmapShader(it.frosted, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        }
        this.viewport = viewport; this.appearance = appearance
        radiusDp = radius; panelTint = tint
        this.regular = regular; this.foregroundDark = foregroundDark; this.touchX = touchX; this.touchY = touchY; this.pressed = pressed
    }

    private fun texture(bitmap: Bitmap) = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        // Paint.FILTER_BITMAP_FLAG is ignored for inputs to a RuntimeShader.
        if (Build.VERSION.SDK_INT >= 33) filterMode = BitmapShader.FILTER_MODE_LINEAR
    }

    private fun align(shader: BitmapShader, bitmap: Bitmap, subtractX: Float = 0f, subtractY: Float = 0f) {
        val scale = max(viewport.width / bitmap.width, viewport.height / bitmap.height)
        val x = (viewport.width - bitmap.width * scale) * .5f - subtractX
        val y = (viewport.height - bitmap.height * scale) * .5f - subtractY
        matrix.reset(); matrix.setScale(scale, scale); matrix.postTranslate(x, y)
        shader.setLocalMatrix(matrix)
    }

    private var lastTouchX = -1f
    private var lastTouchY = -1f
    private var lastTouchAlpha = -1
    private var cachedTouchShader: RadialGradient? = null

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
        val x = screenX - viewport.screenX
        val y = screenY - viewport.screenY
        var usedAgsl = false
        if (Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated && !appearance.reducedEffects && !classic &&
            !DevicePerformanceTier.isLowRam && !shaderFailed && (runtime != null || allowNewShader)) {
            try {
                val shader = runtime ?: Agsl.create(context).also { runtime = it }
                if (inputChanged || viewport.width != shaderWidth || viewport.height != shaderHeight) {
                    align(sharp!!, f.sharp)
                    align(frosted!!, f.frosted)
                    Agsl.inputs(shader, sharp!!, frosted!!)
                    shaderWidth = viewport.width
                    shaderHeight = viewport.height
                    inputChanged = false
                }
                Agsl.configure(shader, width.toFloat(), height.toFloat(), x, y, radius,
                    appearance.refraction * if (regular) .85f else 1f,
                    if (regular) max(.72f, appearance.frost) else appearance.frost, opacity, materialDark,
                    touchX, touchY, pressed, density, appearance.wallpaperDim)
                paint.shader = runtime; paint.color = Color.WHITE
                canvas.drawRoundRect(bounds, radius, radius, paint)
                usedAgsl = true
                GlassDiagnostics.rendered()
            } catch (e: Exception) {
                // A driver/compiler failure must not make the home screen unusable.
                shaderFailed = true
                GlassDiagnostics.failed(e)
            }
        }
        if (!usedAgsl) {
            // Zero-lag C++20 pre-blurred texture blend (no live GPU dispersion pass on 4 GB RAM).
            if (!classic) {
                align(fallbackSharp!!, f.sharp, x, y)
                paint.shader = fallbackSharp; paint.color = Color.WHITE
                canvas.drawRoundRect(bounds, radius, radius, paint)
            }
            val frost = if (classic) 1f else if (regular) max(.78f, appearance.frost) else appearance.frost
            align(fallback!!, f.frosted, x, y)
            paint.shader = fallback; paint.alpha = if (classic) 255 else (frost * 255).toInt()
            canvas.drawRoundRect(bounds, radius, radius, paint)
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
}

@RequiresApi(33)
private object Agsl {
    private var source: String? = null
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
