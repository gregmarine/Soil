package com.symmetricalpalmtree.soil.biblesprout

import android.app.Activity
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.BidiFormatter
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import kotlin.math.roundToInt

/**
 * The original word behind a pressed one, in an [AnchoredPanel] by its line: the English it
 * became, which is often more than the word pressed ("In the beginning"), the form that stands in
 * the verse, its parsing, and its Strong's entry, whose number opens every verse that uses it. Biblesprout's panel, without its commentary
 * button. Hebrew quoted in English is kept from turning the line round: every view reads left to
 * right, and the Hebrew is wrapped as its own run.
 */
class WordPopup(
    private val activity: Activity,
    /** The pressed word's line, in screen coordinates. */
    anchor: Rect,
    private val study: WordStudy,
    onDismissed: () -> Unit,
    /** The Strong's number was tapped; the panel has dismissed itself first. */
    private val onStrongs: (String) -> Unit,
) {
    private val box = AnchoredPanel(activity, anchor, WIDTH_DP, onDismissed)
    private val black = ContextCompat.getColor(activity, R.color.inkBlack)
    private val serif = ResourcesCompat.getFont(activity, R.font.noto_serif) ?: Typeface.SERIF
    private val bold = Typeface.create(serif, Typeface.BOLD)

    fun show() = box.show { panel ->
        val word = study.word
        val entry = study.entry
        panel.textDirection = View.TEXT_DIRECTION_LTR
        panel.addView(text(word.english, HEAD_SP, bold))
        val form = listOfNotNull(word.original?.let(::isolated), word.translit).joinToString("  ·  ")
        if (form.isNotEmpty()) panel.addView(text(form, HEAD_SP))
        panel.addView(
            View(activity).apply { setBackgroundColor(black) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1f)).apply { topMargin = dp(10f) },
        )

        val details = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun section(label: Int, body: String?, size: Float = TEXT_SP) {
            if (body.isNullOrBlank()) return
            details.addView(heading(label))
            details.addView(text(body, size))
        }
        section(R.string.bible_word_parsing, word.parsing)
        section(
            R.string.bible_word_root,
            listOfNotNull(entry?.lemma?.let(::isolated), entry?.pronounce?.let { "($it)" }).joinToString(" "),
            HEAD_SP,
        )
        section(R.string.bible_word_definition, entry?.definition)
        section(R.string.bible_word_derivation, entry?.derivation)
        section(R.string.bible_word_usage, entry?.usage)
        word.strongs?.let { number ->
            details.addView(heading(R.string.bible_word_strongs))
            // Underlined as every link on the page is, with room round it for a finger.
            details.addView(
                text(number, TEXT_SP).apply {
                    paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                    setPadding(0, dp(4f), dp(28f), dp(16f))
                    setOnClickListener {
                        dismiss()
                        onStrongs(number)
                    }
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
        }
        // A few entries are longer than the glass: the details scroll, the word above them stays.
        panel.addView(
            ScrollView(activity).apply {
                isScrollbarFadingEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                addView(details)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
    }

    fun dismiss() = box.dismiss()

    private fun heading(words: Int) =
        text(activity.getString(words), LABEL_SP, bold).apply { setPadding(0, dp(8f), 0, 0) }

    private fun text(words: String, size: Float, face: Typeface = serif) = TextView(activity).apply {
        text = words
        typeface = face
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(black)
        setLineSpacing(0f, 1.1f)
    }

    private fun isolated(word: String): String = BidiFormatter.getInstance(false).unicodeWrap(word)

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, activity.resources.displayMetrics).roundToInt()

    companion object {
        private const val HEAD_SP = 22f
        private const val TEXT_SP = 18f
        private const val LABEL_SP = 14f
        private const val WIDTH_DP = 560f
    }
}
