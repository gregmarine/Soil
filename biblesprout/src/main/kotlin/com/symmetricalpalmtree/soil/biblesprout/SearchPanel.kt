package com.symmetricalpalmtree.soil.biblesprout

import com.symmetricalpalmtree.soil.paper.core.Immersive
import com.symmetricalpalmtree.soil.bibleref.*

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import com.symmetricalpalmtree.soil.paper.core.ListSwipe

/**
 * "Where does it say…?" — the reader's Search as a **side panel**: Biblesprout's
 * `FindActivity` in [RecentsPanel]'s shape — a full-window `Dialog` over the reader, mirrored to
 * the right like the Recents (its button sits beside the clock), at the Contents' 60 % because a
 * row carries a verse; full-screen behind a back arrow below the 480 dp breakpoint.
 *
 * **The header is the field.** One line, "Reference or words": what is typed goes up to the
 * screen as-is through [onQuery], and the screen decides — a reference dismisses this panel and
 * opens the place, words come back down as [showResults]. The panel never touches the database
 * and never classifies; it shows what it is handed. The soft keyboard comes up with the panel
 * when there is nothing to show yet, and goes away on a search — **unless a hardware keyboard is
 * attached**, because on Supernote such a keyboard delivers keys only while the IME is showing
 * (the host's reference dialog rule). The window resizes for the IME and the rows re-measure.
 *
 * **Rows** are the verse's address in bold and two lines of its text (always two, so every row is
 * one height), the matched words bold and the text windowed to the first match
 * ([SearchSnippet]); the count line above says how many, honestly, even when the list is capped.
 * The rows and their pages are [HitPager]'s. A one-finger horizontal swipe over the body flips
 * pages, from the dialog's own `dispatchTouchEvent`.
 *
 * A row tap dismisses and hands the hit up. The panel keeps no state of its own: the screen hands
 * it the last results on re-open, so a search survives the panel's closing for the life of the
 * screen, as Biblesprout's list survives a Back from the reader.
 */
class SearchPanel(
    private val activity: Activity,
    /** The last search, shown again — null for a fresh panel (the help shows instead). */
    private val initial: SearchResults?,
    private val onDismissed: () -> Unit,
    /** The field's trimmed text on submit, never blank. The panel is still up. */
    private val onQuery: (String) -> Unit,
    /** The chosen hit; the panel has dismissed itself by the time this runs. */
    private val onPicked: (SearchHit) -> Unit,
) {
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

    private var body: View? = null
    private var results: SearchResults? = initial

    private lateinit var input: EditText
    private lateinit var summary: TextView
    private lateinit var hits: HitPager
    private lateinit var help: View
    private lateinit var message: TextView

    val isShowing: Boolean get() = dialog.isShowing

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) { onDismissed(); return }
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_search)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnDismissListener { onDismissed() }
        dialog.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setElevation(0f)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            // The keyboard comes up with the panel only when there is nothing to read yet; a
            // re-opened list is for reading, and the field is one tap away. Either way the
            // window resizes for it, so the pager stays on screen and the rows re-measure.
            val state = if (initial == null) {
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
            } else {
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
            }
            setSoftInputMode(state or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }

        val root = dialog.findViewById<FrameLayout>(R.id.searchRoot)
        val panel = dialog.findViewById<LinearLayout>(R.id.searchPanel)
        body = dialog.findViewById(R.id.searchBody)
        input = dialog.findViewById(R.id.searchInput)
        summary = dialog.findViewById(R.id.searchSummary)
        hits = HitPager(
            activity, dialog, dialog.findViewById(R.id.searchRows),
            snippet = { SearchSnippet.render(it.text, results?.tokens.orEmpty()) },
            onPicked = { hit ->
                dialog.dismiss()
                onPicked(hit)
            },
        )
        help = dialog.findViewById(R.id.searchHelp)
        message = dialog.findViewById(R.id.searchMessage)
        val btnGo = dialog.findViewById<AppCompatImageButton>(R.id.btnSearchGo)
        val btnBack = dialog.findViewById<AppCompatImageButton>(R.id.btnSearchBack)
        listOf(btnGo, btnBack).forEach {
            TooltipCompat.setTooltipText(it, it.contentDescription)   // every icon button names itself
        }

        val metrics = activity.resources.displayMetrics
        val widthDp = activity.resources.configuration.screenWidthDp
        val fullScreen = ContentsLayout.fullScreen(widthDp)
        if (fullScreen) {
            root.setBackgroundColor(ContextCompat.getColor(activity, R.color.paperWhite))
            panel.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
            )
            panel.setBackgroundColor(ContextCompat.getColor(activity, R.color.paperWhite))
            btnBack.visibility = View.VISIBLE
            btnBack.setOnClickListener { dialog.dismiss() }
        } else {
            root.setBackgroundColor(Color.TRANSPARENT)
            panel.layoutParams = FrameLayout.LayoutParams(
                ContentsLayout.sidebarWidthPx(metrics.widthPixels), FrameLayout.LayoutParams.MATCH_PARENT,
            ).also { it.gravity = Gravity.END }
            btnBack.visibility = View.GONE
            root.setOnClickListener { dialog.dismiss() }   // the scrim; the panel is clickable in XML and eats its own taps
        }

        btnGo.setOnClickListener { submit() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) { submit(); true } else false
        }
        initial?.let { input.setText(it.query); input.setSelection(it.query.length) }

        dialog.setOnKeyListener { _, _, event -> hits.onKey(event) }

        renderState()
        dialog.window?.let { Immersive.hideBars(it) }
        dialog.show()
        input.requestFocus()
    }

    /** Safe when nothing is showing — the host's close hygiene calls it unconditionally. */
    fun dismiss() { if (dialog.isShowing) dialog.dismiss() }

    /** The screen is looking: a word in the body, the old list gone. */
    fun showSearching() {
        results = null
        summary.visibility = View.GONE
        help.visibility = View.GONE
        hits.show(emptyList())
        message.text = activity.getString(R.string.bible_searching)
        message.visibility = View.VISIBLE
    }

    /** What the screen found — a list, or "No results" as a real answer. */
    fun showResults(found: SearchResults) {
        results = found
        renderState()
    }

    private fun submit() {
        val typed = input.text?.toString()?.trim().orEmpty()
        if (typed.isEmpty()) return
        // The list wants the whole panel; the keyboard goes — unless a hardware keyboard is
        // attached, which on Supernote types only while the IME is showing.
        if (activity.resources.configuration.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_NO) {
            (activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                ?.hideSoftInputFromWindow(input.windowToken, 0)
        }
        onQuery(typed)
    }

    /** The body from [results]: the help, "No results", or the rows. */
    private fun renderState() {
        val found = results
        hits.show(found?.hits.orEmpty())
        help.visibility = if (found == null) View.VISIBLE else View.GONE
        if (found == null || found.hits.isEmpty()) {
            summary.visibility = View.GONE
            message.visibility = if (found == null) View.GONE else View.VISIBLE
            message.text = found?.let { activity.getString(R.string.bible_search_none, it.query) }
            return
        }
        message.visibility = View.GONE
        summary.text = if (found.capped) {
            activity.getString(R.string.bible_search_capped, found.hits.size, found.total, found.query)
        } else {
            activity.resources.getQuantityString(R.plurals.bible_search_count, found.total, found.total, found.query)
        }
        summary.visibility = View.VISIBLE
    }
}
