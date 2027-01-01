package com.symmetricalpalmtree.soil.biblesprout

import android.app.Activity
import android.app.Dialog
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.TooltipCompat
import com.symmetricalpalmtree.soil.paper.core.DeviceButtons
import com.symmetricalpalmtree.soil.paper.core.Slog

/**
 * A list of verses inside a panel, a page at a time: the rows of the Search panel and of the
 * word uses panel, and the pager under them (`view_hit_pager.xml`). It **paginates, it never
 * scrolls**: rows per page from a measured row and the real body, measured again whenever the
 * body's height changes (the keyboard coming and going). Every row is one height: the verse's
 * address in bold and two lines of its text, the found words bold.
 */
class HitPager(
    private val activity: Activity,
    dialog: Dialog,
    /** Where the rows go; it fills the panel's body. */
    private val list: LinearLayout,
    /** A verse's two lines, and what in them is bold. */
    private val snippet: (SearchHit) -> SearchSnippet.Rendered,
    private val onPicked: (SearchHit) -> Unit,
) {
    private var hits: List<SearchHit> = emptyList()
    private var page = 0

    /** Nothing is drawn until the body has been measured: one row, then a page of them, is a
     *  second refresh on e-ink. */
    private var itemsPerPage = 0
    private var rowHeightPx = 0

    private val bar: View = dialog.findViewById(R.id.hitPager)
    private val label: TextView = dialog.findViewById(R.id.hitPageLabel)
    private val btnPrev: AppCompatImageButton = dialog.findViewById(R.id.btnHitsPrev)
    private val btnNext: AppCompatImageButton = dialog.findViewById(R.id.btnHitsNext)

    init {
        val btnFirst = dialog.findViewById<AppCompatImageButton>(R.id.btnHitsFirst)
        val btnLast = dialog.findViewById<AppCompatImageButton>(R.id.btnHitsLast)
        listOf(btnFirst, btnPrev, btnNext, btnLast).forEach {
            TooltipCompat.setTooltipText(it, it.contentDescription)   // every icon button names itself
        }
        btnFirst.setOnClickListener { goTo(0) }
        btnPrev.setOnClickListener { previous() }
        btnNext.setOnClickListener { next() }
        btnLast.setOnClickListener { goTo(Int.MAX_VALUE) }
        list.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top == oldBottom - oldTop) return@addOnLayoutChangeListener
            list.post { remeasure() }
        }
    }

    fun next() = goTo(page + 1)

    fun previous() = goTo(page - 1)

    /** The page buttons of a device that has them. */
    fun onKey(event: KeyEvent): Boolean = DeviceButtons.pager(event, btnPrev, btnNext)

    /** Shows [found] from its first page; none is an empty body and no pager. */
    fun show(found: List<SearchHit>) {
        hits = found
        page = 0
        render()
    }

    /** Inflate one row, measure it at the list's real width, and return its full height in px. */
    private fun measureRowHeightPx(): Int {
        val sample = LayoutInflater.from(activity).inflate(R.layout.item_search_hit, list, false)
        sample.findViewById<TextView>(R.id.searchHitRef).text = "X"
        sample.findViewById<TextView>(R.id.searchHitText).text = "X"
        sample.measure(
            View.MeasureSpec.makeMeasureSpec(list.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        return sample.measuredHeight
    }

    private fun remeasure() {
        if (list.width <= 0 || list.height <= 0) return
        if (rowHeightPx <= 0) rowHeightPx = measureRowHeightPx()
        val bodyPx = list.height - list.paddingTop - list.paddingBottom
        val perPage = RecentChapters.itemsPerPage(bodyPx, rowHeightPx)
        if (perPage == itemsPerPage && list.childCount > 0) return
        itemsPerPage = perPage
        Slog.d(TAG) { "measured: rows/page=$itemsPerPage body=${bodyPx}px" }
        render()
    }

    private fun goTo(wanted: Int) {
        if (itemsPerPage == 0) return
        val clamped = ContentsModel.clampPage(wanted, ContentsModel.pageCount(hits.size, itemsPerPage))
        if (clamped == page) return   // a tap at a bound is a no-op (never a disabled look on e-ink)
        page = clamped
        render()
    }

    private fun render() {
        list.removeAllViews()
        if (hits.isEmpty() || itemsPerPage == 0) {
            bar.visibility = View.INVISIBLE
            label.text = ""
            return
        }
        val pageCount = ContentsModel.pageCount(hits.size, itemsPerPage)
        page = ContentsModel.clampPage(page, pageCount)
        val start = page * itemsPerPage
        val inflater = LayoutInflater.from(activity)
        for (hit in hits.subList(start, minOf(start + itemsPerPage, hits.size))) {
            val row = inflater.inflate(R.layout.item_search_hit, list, false)
            row.findViewById<TextView>(R.id.searchHitRef).text = hit.label
            row.findViewById<TextView>(R.id.searchHitText).text = emphasised(snippet(hit))
            row.setOnClickListener { onPicked(hit) }
            list.addView(row)
        }
        label.text = activity.getString(R.string.bible_page_indicator, page + 1, pageCount)
        bar.visibility = if (pageCount > 1) View.VISIBLE else View.INVISIBLE
    }

    /** The snippet with its matches in bold. */
    private fun emphasised(rendered: SearchSnippet.Rendered): CharSequence {
        if (rendered.bold.isEmpty()) return rendered.text
        val span = SpannableString(rendered.text)
        for (range in rendered.bold) {
            span.setSpan(StyleSpan(Typeface.BOLD), range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return span
    }

    private companion object {
        const val TAG = "HitPager"
    }
}
