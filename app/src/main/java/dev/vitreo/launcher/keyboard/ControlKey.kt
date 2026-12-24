package dev.vitreo.launcher.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.widget.TextView
import kotlin.math.min

/** Monochrome controls independent of the installed font and emoji set. */
@android.annotation.SuppressLint("AppCompatCustomView")
internal class ControlKey(context: Context, private val key: String) : TextView(context) {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.65f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val arrow = Path().apply {
        moveTo(12f, 2f)
        lineTo(23f, 13f)
        lineTo(17f, 13f)
        lineTo(17f, 21f)
        lineTo(7f, 21f)
        lineTo(7f, 13f)
        lineTo(1f, 13f)
        close()
    }
    private val erase = Path().apply {
        moveTo(1f, 12f)
        lineTo(7f, 4f)
        lineTo(21f, 4f)
        quadTo(23f, 4f, 23f, 6f)
        lineTo(23f, 18f)
        quadTo(23f, 20f, 21f, 20f)
        lineTo(7f, 20f)
        close()
    }

    override fun onDraw(canvas: Canvas) {
        stroke.color = currentTextColor
        stroke.style = Paint.Style.STROKE
        val scale = min(resources.displayMetrics.density, min(width, height) / 32f)
        canvas.save()
        canvas.translate(scrollX + width / 2f - 12 * scale, scrollY + height / 2f - 12 * scale)
        canvas.scale(scale, scale)
        when (key) {
            SHIFT -> {
                if (isActivated) stroke.style = Paint.Style.FILL
                canvas.drawPath(arrow, stroke)
                if (text.toString() == "⇪") canvas.drawLine(7f, 23f, 17f, 23f, stroke)
            }
            DELETE -> {
                canvas.drawPath(erase, stroke)
                canvas.drawLine(11f, 9f, 17f, 15f, stroke)
                canvas.drawLine(11f, 15f, 17f, 9f, stroke)
            }
            PICKER -> {
                canvas.drawCircle(12f, 12f, 10f, stroke)
                canvas.drawOval(7.5f, 2f, 16.5f, 22f, stroke)
                canvas.drawLine(3f, 9f, 21f, 9f, stroke)
                canvas.drawLine(3f, 15f, 21f, 15f, stroke)
            }
            EMOJI -> {
                canvas.drawCircle(12f, 12f, 10f, stroke)
                canvas.drawArc(6.5f, 6.5f, 17.5f, 17.5f, 27f, 126f, false, stroke)
                stroke.style = Paint.Style.FILL
                canvas.drawCircle(8.5f, 9f, 1.25f, stroke)
                canvas.drawCircle(15.5f, 9f, 1.25f, stroke)
            }
        }
        canvas.restore()
    }
}

@android.annotation.SuppressLint("AppCompatCustomView")
internal class HintKey(context: Context, private val hint: String) : TextView(context) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        ink.textSize = min(10 * density, height * .21f)
        ink.color = currentTextColor
        ink.alpha = 165
        val bounds = (background as android.graphics.drawable.InsetDrawable).drawable?.bounds ?: return
        canvas.drawText(hint, bounds.right - 3 * density, bounds.top + ink.textSize + density, ink)
    }
}
