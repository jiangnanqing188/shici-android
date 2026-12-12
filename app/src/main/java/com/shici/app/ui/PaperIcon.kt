package com.shici.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

internal fun Context.paperIcon(id: String, size: Int = 20, color: Int = Paper.secondary): Drawable =
    PaperIcon(id).apply {
        setBounds(0, 0, dp(size), dp(size))
        setTint(color)
    }

/** Small native line icons; no font glyph dependency, asset download or new UI framework. */
private class PaperIcon(private val id: String) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Paper.secondary; style = Paint.Style.STROKE; strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    override fun draw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
        when (id) {
            "LOOKUP" -> { canvas.drawCircle(10f, 10f, 6.5f, paint); canvas.drawLine(15f, 15f, 21f, 21f, paint) }
            "VOCABULARY" -> {
                val path = Path().apply {
                    moveTo(12f, 5f); cubicTo(8f, 2f, 4f, 3f, 2f, 4f); lineTo(2f, 20f)
                    cubicTo(6f, 18f, 9f, 19f, 12f, 21f); cubicTo(15f, 19f, 18f, 18f, 22f, 20f)
                    lineTo(22f, 4f); cubicTo(18f, 2f, 15f, 3f, 12f, 5f); lineTo(12f, 21f)
                }
                canvas.drawPath(path, paint)
            }
            "STUDY" -> {
                canvas.drawRoundRect(3f, 4f, 21f, 22f, 2f, 2f, paint)
                canvas.drawLine(7f, 2f, 7f, 7f, paint); canvas.drawLine(17f, 2f, 17f, 7f, paint)
                val path = Path().apply { moveTo(7f, 14f); lineTo(11f, 18f); lineTo(17f, 11f) }
                canvas.drawPath(path, paint)
            }
            "SETTINGS" -> { canvas.drawCircle(12f, 12f, 7f, paint); canvas.drawCircle(12f, 12f, 2.5f, paint)
                for (i in 0..7) { canvas.save(); canvas.rotate(i * 45f, 12f, 12f); canvas.drawLine(12f, 2f, 12f, 5f, paint); canvas.restore() } }
            "GUIDE" -> { canvas.drawCircle(12f, 12f, 9f, paint); canvas.drawLine(12f, 11f, 12f, 17f, paint); canvas.drawPoint(12f, 7f, paint) }
            "TRANSLATION" -> { canvas.drawRoundRect(2f, 2f, 16f, 16f, 2f, 2f, paint); canvas.drawRoundRect(9f, 9f, 22f, 22f, 2f, 2f, paint) }
            "STATISTICS" -> {
                canvas.drawLine(5f, 20f, 5f, 12f, paint); canvas.drawLine(12f, 20f, 12f, 4f, paint)
                canvas.drawLine(19f, 20f, 19f, 8f, paint)
            }
            "PERSONAL_ENTRY" -> {
                canvas.drawRoundRect(3f, 3f, 21f, 21f, 5f, 5f, paint)
                canvas.drawLine(7f, 12f, 17f, 12f, paint); canvas.drawLine(12f, 7f, 12f, 17f, paint)
            }
            "MORE", "navigation_more" -> for (x in 5..19 step 7) canvas.drawCircle(x.toFloat(), 12f, 1f, paint)
            "ACTIONS" -> for (y in 5..19 step 7) canvas.drawCircle(12f, y.toFloat(), 1f, paint)
            "DOWN", "UP", "NEXT" -> {
                canvas.rotate(when (id) { "UP" -> 180f; "NEXT" -> -90f; else -> 0f }, 12f, 12f)
                canvas.drawLine(6f, 9f, 12f, 15f, paint); canvas.drawLine(12f, 15f, 18f, 9f, paint)
            }
            else -> for (x in listOf(3f, 14f)) for (y in listOf(3f, 14f)) canvas.drawRoundRect(x, y, x + 7f, y + 7f, 1f, 1f, paint)
        }
        canvas.restoreToCount(saved)
    }
    override fun setTint(tintColor: Int) { paint.color = tintColor; invalidateSelf() }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    @Suppress("OVERRIDE_DEPRECATION") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** A compound drawable keeps the whole option a single, wrapping native button. */
internal class OptionLetter(private val letter: Char, textSizePx: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = textSizePx * 0.8f
        isFakeBoldText = true
    }

    init {
        val side = (textSizePx * 1.65f).toInt()
        setBounds(0, 0, side, side)
    }

    override fun draw(canvas: Canvas) {
        val radius = bounds.width() / 4f
        val opacity = paint.alpha
        paint.color = Paper.lightGreen
        paint.alpha = opacity
        canvas.drawRoundRect(bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(),
            bounds.bottom.toFloat(), radius, radius, paint)
        paint.color = Paper.green
        paint.alpha = opacity
        val baseline = bounds.exactCenterY() - (paint.ascent() + paint.descent()) / 2f
        canvas.drawText(letter.toString(), bounds.exactCenterX(), baseline, paint)
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    @Suppress("OVERRIDE_DEPRECATION") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
