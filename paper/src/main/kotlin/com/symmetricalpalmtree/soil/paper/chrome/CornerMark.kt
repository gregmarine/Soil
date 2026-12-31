package com.symmetricalpalmtree.soil.paper.chrome

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/**
 * The corner button of a hidden toolbar on a device that is not a Supernote (Greg, 2026-12-31): a
 * quarter circle tucked into the top right corner with a small corner mark in it, as MINI's own
 * apps leave theirs. It says a toolbar is there, not which tool is armed. White inside, so ink
 * under it does not run through the mark. Fills its view.
 */
class CornerMark(private val density: Float) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val right = bounds.right.toFloat()
        val top = bounds.top.toFloat()
        val line = LINE_DP * density
        val radius = minOf(bounds.width(), bounds.height()) - line
        canvas.save()
        canvas.clipRect(bounds)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawCircle(right, top, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.BLACK
        paint.strokeWidth = line
        canvas.drawCircle(right, top, radius, paint)
        // The mark: a corner pointing into the page, in the middle of the quarter.
        paint.strokeWidth = MARK_LINE_DP * density
        val x = right - radius * 0.52f
        val y = top + radius * 0.52f
        val arm = radius * 0.26f
        canvas.drawLine(x, y - arm, x, y, paint)
        canvas.drawLine(x - paint.strokeWidth / 2, y, x + arm, y, paint)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(filter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        /** About 4.5 mm: MINI's own is 4, and this one opens with a pen that may land beside it. */
        const val SIZE_DP = 24f
        private const val LINE_DP = 1f
        private const val MARK_LINE_DP = 1.5f
    }
}
