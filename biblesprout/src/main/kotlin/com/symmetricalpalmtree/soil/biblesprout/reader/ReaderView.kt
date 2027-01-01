package com.symmetricalpalmtree.soil.biblesprout.reader

import com.symmetricalpalmtree.soil.bibleref.*

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.text.StaticLayout
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import kotlin.math.roundToInt

/**
 * One rendered reader page: body text plus, on a chapter's first page, its heading — and, since
 * an earlier arc, the [marks] a finger can land on, as char offsets into [body]'s text. A passage
 * page's are its verse numbers alone (it flows its verses without `\r` lines and callers).
 * [sources] says where the page's words stand in the source and [verses] where its verses stand
 * on the page, in the same offsets, and both views carry them.
 */
class ReaderPage(
    val body: StaticLayout,
    val title: StaticLayout? = null,
    val number: StaticLayout? = null,
    val marks: List<PageMark> = emptyList(),
    val sources: List<SourceSpan> = emptyList(),
    val verses: List<VerseSpan> = emptyList(),
)

/**
 * A printed word under a press: chars `[start, end)` of block [blockId]'s content, punctuation
 * and all, the one char pressed at [offset], and the [line] it is drawn on in the view's
 * coordinates, where a panel anchors.
 */
class WordSpot(val blockId: Int, val start: Int, val end: Int, val offset: Int, val line: Rect)

/**
 * Draws one [ReaderPage] on white, with the reader's padding. Drawing the same
 * [StaticLayout] the paginator measured guarantees the page fits exactly.
 * The screen reads [readingWidth]/[readingHeight] to paginate against.
 *
 * **It repaints only when the page actually changes** ([show] is the one door,
 * and an identical page is a no-op): a surface that invalidates itself on e-ink
 * ghosts, and every needless frame is a visible flash. The one other thing it draws is a line
 * under the picked verses ([mark]), over the page as it was laid out.
 *
 * Ported from Biblesprout (`reader/ReaderView.kt`), minus the stored highlights. Added the hit test
 * ([markAt]): the offset under a finger is asked of the very layout that was
 * drawn, so what looks tappable is tappable.
 */
class ReaderView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    /** The page on the glass. */
    var page: ReaderPage? = null
        private set

    /** Padding around the text block; the gaps match [ReaderTypography.headingHeight]. */
    val horizontalPad = dp(44f)
    val verticalPad = dp(10f)
    private val gap1 = dp(ReaderTypography.GAP1_DP)
    private val gap2 = dp(ReaderTypography.GAP2_DP)

    /** Shows [page], repainting only if it is not the one already drawn. */
    fun show(page: ReaderPage?) {
        if (this.page === page) return
        this.page = page
        invalidate()
    }

    /** The picked verses, by key. */
    private var picked: Set<Int> = emptySet()
    private val pickLine = Paint().apply { color = ReaderTypography.BLACK }
    private val pickDrop = dp(6f)
    private val pickThickness = dp(2f)

    /** Underlines [picked], repainting only if what is on this page changes by it. */
    fun mark(picked: Set<Int>) {
        if (this.picked == picked) return
        val changed = page?.verses.orEmpty().any { (it.verseKey in picked) != (it.verseKey in this.picked) }
        this.picked = picked
        if (changed) invalidate()
    }

    fun readingWidth(): Int = width - horizontalPad * 2
    fun readingHeight(): Int = height - verticalPad * 2

    /** Where the body starts below the top pad: under the heading stack on a first page. */
    private fun bodyTop(p: ReaderPage): Int =
        if (p.title != null && p.number != null) p.title.height + gap1 + p.number.height + gap2 else 0

    /**
     * The verse whose number was tapped at ([x], [y]) in this view's coordinates, or null. A
     * number is smaller than a fingertip, so a tap near one is a tap on it; [markAt] goes first.
     */
    fun verseNumberAt(x: Float, y: Float): Int? {
        val p = page ?: return null
        val top = verticalPad + bodyTop(p)
        val boxes = p.marks.filterIsInstance<PageMark.Number>().map { mark ->
            val line = p.body.getLineForOffset(mark.start)
            NumberBox(
                mark.verseKey,
                left = horizontalPad + p.body.getPrimaryHorizontal(mark.start),
                top = (top + p.body.getLineTop(line)).toFloat(),
                right = horizontalPad + endOf(p.body, line, mark.end),
                bottom = (top + p.body.getLineBottom(line)).toFloat(),
            )
        }
        return PageMarks.numberAt(boxes, x, y, dp(NUMBER_ROOM_X_DP).toFloat(), dp(NUMBER_ROOM_Y_DP).toFloat())
    }

    /** Where char [end] begins on [line], or the line's own end when it is on the next. */
    private fun endOf(body: StaticLayout, line: Int, end: Int): Float =
        if (body.getLineForOffset(end) == line) body.getPrimaryHorizontal(end) else body.getLineRight(line)

    /**
     * The tappable mark under ([x], [y]) in this view's coordinates, or null — a cross-reference
     * in a parallel-passage line, or a footnote caller ([PageMarks.at]'s rules). The offset comes
     * from the drawn body layout: its line under the finger, then the char nearest the finger's
     * x on that line.
     */
    fun markAt(x: Float, y: Float): PageMark? {
        val p = page ?: return null
        if (p.marks.isEmpty()) return null
        val localX = x - horizontalPad
        val localY = (y - verticalPad - bodyTop(p)).toInt()
        if (localY < 0 || localY > p.body.height) return null
        val line = p.body.getLineForVertical(localY)
        // Past the line's drawn end there is no glyph to have been tapped.
        if (localX < p.body.getLineLeft(line) - SLOP_PX || localX > p.body.getLineRight(line) + SLOP_PX) return null
        val offset = p.body.getOffsetForHorizontal(line, localX)
        return PageMarks.at(p.marks, offset)
    }

    /**
     * The drawn line holding [mark]'s first char, as a rect in this view's coordinates — where a
     * popup anchors to sit just under (or over) what was tapped.
     */
    fun lineBounds(mark: PageMark): Rect? {
        val p = page ?: return null
        return lineRect(p, p.body.getLineForOffset(mark.start))
    }

    /**
     * The printed word under ([x], [y]) in this view's coordinates, or null. An exact hit, with no
     * nearest word: a press on white paper, on a space, on a verse number or on a heading that is
     * not scripture finds nothing.
     */
    fun wordAt(x: Float, y: Float): WordSpot? {
        val p = page ?: return null
        val body = p.body
        val localX = x - horizontalPad
        val localY = (y - verticalPad - bodyTop(p)).toInt()
        if (localY < 0 || localY >= body.height) return null
        val line = body.getLineForVertical(localY)
        // The layout answers the boundary nearest the finger; the char pressed is the one before
        // it when the finger is on that char's right half.
        val boundary = body.getOffsetForHorizontal(line, localX)
        val at = if (localX < body.getPrimaryHorizontal(boundary)) boundary - 1 else boundary
        val end = body.getLineVisibleEnd(line)
        if (at < body.getLineStart(line) || at >= end) return null
        if (localX > endOf(body, line, end)) return null
        return PageWords.at(p.sources, body.text, at) { lineRect(p, line) }
    }

    private fun lineRect(p: ReaderPage, line: Int): Rect {
        val top = verticalPad + bodyTop(p)
        return Rect(
            horizontalPad + p.body.getLineLeft(line).toInt(),
            top + p.body.getLineTop(line),
            horizontalPad + p.body.getLineRight(line).toInt(),
            top + p.body.getLineBottom(line),
        )
    }

    override fun onDraw(canvas: Canvas) {
        val p = page ?: return
        canvas.save()
        canvas.translate(horizontalPad.toFloat(), verticalPad.toFloat())
        var y = 0
        if (p.title != null && p.number != null) {
            drawAt(canvas, p.title, y)
            y += p.title.height + gap1
            drawAt(canvas, p.number, y)
            y += p.number.height + gap2
        }
        drawAt(canvas, p.body, y)
        for (span in p.verses) if (span.verseKey in picked) underline(canvas, p.body, span, y)
        canvas.restore()
    }

    /** One line under each printed line of [span], from its first letter to its last. */
    private fun underline(canvas: Canvas, body: StaticLayout, span: VerseSpan, y: Int) {
        for (line in body.getLineForOffset(span.start)..body.getLineForOffset(span.end - 1)) {
            val start = maxOf(span.start, body.getLineStart(line))
            val end = minOf(span.end, body.getLineVisibleEnd(line))
            if (end <= start) continue // a stanza's blank line
            val top = (y + body.getLineBaseline(line) + pickDrop).toFloat()
            canvas.drawRect(body.getPrimaryHorizontal(start), top, endOf(body, line, end), top + pickThickness, pickLine)
        }
    }

    private fun drawAt(canvas: Canvas, layout: StaticLayout, y: Int) {
        canvas.save()
        canvas.translate(0f, y.toFloat())
        layout.draw(canvas)
        canvas.restore()
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
            .roundToInt()

    /** A finger is wider than a glyph: a tap a little past a line's edge still counts. */
    private val SLOP_PX get() = dp(8f).toFloat()

    private companion object {
        /** The room round a verse's number that is still the number. */
        const val NUMBER_ROOM_X_DP = 16f
        const val NUMBER_ROOM_Y_DP = 8f
    }
}
