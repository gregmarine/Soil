package com.symmetricalpalmtree.soil.biblesprout

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.BidiFormatter
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import com.symmetricalpalmtree.soil.paper.core.Immersive
import com.symmetricalpalmtree.soil.paper.core.ListSwipe

/**
 * Every verse that uses one original word, behind the Strong's number on the word panel: the
 * [SearchPanel]'s shape and its rows ([HitPager]), titled with the root word and its number. The
 * list is at most [WordUses.MAX] verses and the line under the title says so when there are more.
 *
 * **It stays up when a verse is picked**: the verse opens in a reader over this one, so Back comes
 * back to the list, on the page it was left on, for the next verse.
 */
class WordUsesPanel(
    private val activity: Activity,
    private val uses: WordUses,
    /** The root word, when the dictionary has one. */
    private val lemma: String?,
    private val onDismissed: () -> Unit,
    private val onPicked: (SearchHit) -> Unit,
) {
    private var body: View? = null
    private lateinit var hits: HitPager

    private val listSwipe = ListSwipe(
        region = { body },
        onFlipNext = { hits.next() },
        onFlipPrevious = { hits.previous() },
    )

    private val dialog = object : Dialog(activity, R.style.Theme_Soil) {
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            listSwipe.onTouchEvent(ev)
            return super.dispatchTouchEvent(ev)
        }
    }

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) { onDismissed(); return }
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_word_uses)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnDismissListener { onDismissed() }
        dialog.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setElevation(0f)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }

        val root = dialog.findViewById<FrameLayout>(R.id.usesRoot)
        val panel = dialog.findViewById<LinearLayout>(R.id.usesPanel)
        val btnBack = dialog.findViewById<AppCompatImageButton>(R.id.btnUsesBack)
        TooltipCompat.setTooltipText(btnBack, btnBack.contentDescription)
        if (ContentsLayout.fullScreen(activity.resources.configuration.screenWidthDp)) {
            val paper = ContextCompat.getColor(activity, R.color.paperWhite)
            root.setBackgroundColor(paper)
            panel.setBackgroundColor(paper)
            panel.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
            )
            btnBack.setOnClickListener { dialog.dismiss() }
        } else {
            panel.layoutParams = FrameLayout.LayoutParams(
                ContentsLayout.sidebarWidthPx(activity.resources.displayMetrics.widthPixels), FrameLayout.LayoutParams.MATCH_PARENT,
            ).also { it.gravity = Gravity.END }
            btnBack.visibility = View.GONE
            root.setOnClickListener { dialog.dismiss() }   // the scrim; the panel eats its own taps
        }

        // The root word may be Hebrew: wrapped as its own run, or it turns the line round.
        dialog.findViewById<TextView>(R.id.usesTitle).text =
            listOfNotNull(lemma?.let { BidiFormatter.getInstance(false).unicodeWrap(it) }, uses.strongs).joinToString("  ·  ")
        dialog.findViewById<TextView>(R.id.usesSummary).text = if (uses.capped) {
            activity.getString(R.string.bible_uses_capped, uses.verses.size, uses.total)
        } else {
            activity.resources.getQuantityString(R.plurals.bible_uses_count, uses.total, uses.total)
        }
        val rows = dialog.findViewById<LinearLayout>(R.id.usesRows)
        body = rows
        val found = uses.verses.associate { it.hit.verseKey to it.found }
        hits = HitPager(
            activity, dialog, rows,
            snippet = { SearchSnippet.window(it.text, found[it.verseKey].orEmpty()) },
            onPicked = onPicked,
        )
        dialog.setOnKeyListener { _, _, event -> hits.onKey(event) }
        hits.show(uses.verses.map { it.hit })

        dialog.window?.let { Immersive.hideBars(it) }
        dialog.show()
    }

    /** Safe when nothing is showing: the screen's close hygiene calls it unconditionally. */
    fun dismiss() { if (dialog.isShowing) dialog.dismiss() }
}
