package com.symmetricalpalmtree.soil.biblesprout

import android.app.Activity
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.symmetricalpalmtree.soil.biblesprout.reader.XrefLink
import kotlin.math.roundToInt

/**
 * A footnote's body, shown on a finger tap on its `*` caller, in an [AnchoredPanel] by the
 * caller's line, with the note's address as its heading ("1 Peter 3:8", the user's call: label +
 * text) and any cross-reference inside the body underlined and tappable. A tap on a reference
 * dismisses it and hands the target up.
 */
class FootnotePopup(
    private val activity: Activity,
    /** The caller's line, in screen coordinates. */
    anchor: Rect,
    private val heading: String,
    private val text: String,
    private val links: List<XrefLink>,
    onDismissed: () -> Unit,
    /** A reference inside the note was tapped; the popup has dismissed itself first. */
    private val onNavigate: (startKey: Int, endKey: Int) -> Unit,
) {
    private val box = AnchoredPanel(activity, anchor, WIDTH_DP, onDismissed)

    fun show() = box.show { panel ->
        val black = ContextCompat.getColor(activity, R.color.inkBlack)
        val serif = ResourcesCompat.getFont(activity, R.font.noto_serif) ?: Typeface.SERIF

        val body = SpannableString(text)
        for (link in links) {
            val s = link.start.coerceIn(0, body.length)
            val e = link.end.coerceIn(s, body.length)
            if (e <= s) continue
            body.setSpan(
                object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        dismiss()
                        onNavigate(link.targetStartKey, link.targetEndKey)
                    }
                    // Ink, underlined — the page's own link look; no accent colour anywhere.
                    override fun updateDrawState(ds: TextPaint) {
                        ds.color = black
                        ds.isUnderlineText = true
                    }
                },
                s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }

        panel.addView(
            TextView(activity).apply {
                this.text = heading
                typeface = Typeface.create(serif, Typeface.BOLD)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
                setTextColor(black)
                setPadding(0, 0, 0, (8 * resources.displayMetrics.density).roundToInt())
            },
        )
        panel.addView(
            TextView(activity).apply {
                this.text = body
                typeface = serif
                setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
                setTextColor(black)
                setLineSpacing(0f, 1.25f)
                highlightColor = Color.TRANSPARENT
                if (links.isNotEmpty()) movementMethod = LinkMovementMethod.getInstance()
            },
        )
    }

    fun dismiss() = box.dismiss()

    companion object {
        /** A note reads at two thirds of the page's 30 sp — an aside, still print. */
        private const val TEXT_SP = 20f
        private const val WIDTH_DP = 340f
    }
}
