package com.symmetricalpalmtree.soil.biblesprout

import android.content.Intent
import android.graphics.Rect
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import android.view.KeyEvent
import com.symmetricalpalmtree.soil.bibleref.*
import com.symmetricalpalmtree.soil.biblesprout.databinding.ActivityBibleBinding
import com.symmetricalpalmtree.soil.biblesprout.reader.ChapterPaginator
import com.symmetricalpalmtree.soil.biblesprout.reader.PageMark
import com.symmetricalpalmtree.soil.biblesprout.reader.ReaderView
import com.symmetricalpalmtree.soil.paper.chrome.BacklinksModel
import com.symmetricalpalmtree.soil.paper.chrome.BacklinksPanel
import com.symmetricalpalmtree.soil.paper.chrome.TouchlessTools
import com.symmetricalpalmtree.soil.paper.core.DeviceButton
import com.symmetricalpalmtree.soil.paper.chrome.TextChrome
import android.view.ViewConfiguration
import kotlin.math.hypot
import com.symmetricalpalmtree.soil.paper.core.DeviceButtons
import com.symmetricalpalmtree.soil.paper.core.Dialogs
import com.symmetricalpalmtree.soil.paper.core.ListSwipe
import com.symmetricalpalmtree.soil.paper.core.Slog
import com.symmetricalpalmtree.soil.paper.core.TopGuard
import com.symmetricalpalmtree.soil.seam.BibleAddress
import com.symmetricalpalmtree.soil.seam.ISeamStore
import com.symmetricalpalmtree.soil.seam.Seam
import com.symmetricalpalmtree.soil.seam.SeamClip
import com.symmetricalpalmtree.soil.seam.SeamShared
import com.symmetricalpalmtree.soil.seamkit.clip.BibleClip
import com.symmetricalpalmtree.soil.seamkit.SeamStoreRows
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

/**
 * **The reader's screen**: Notesprout SN's `BibleActivity`, whole, without SN's host handshake.
 * The one screen is the reader's whole surface: the chapter flow, the three panels' doors
 * (Contents, Recents, Search), the passage mode with its Full chapter door, cross-references and
 * footnotes. The doors live here, the models and the panels in their own files, and every door
 * shares the one `loading` latch, the one mode pair and the one position writer.
 *
 * There is no paper on it: no `PaperView`, no g-paper call and no EPD handoff. Do not add one.
 *
 * The work all belongs to [ChapterLoader] and happens on `Dispatchers.IO`: installing the bundled
 * source, opening it, turning a chapter's blocks into atoms and paginating them against the
 * band's real size. Main only draws the finished page. The band must be laid out before any of
 * it starts: pagination is against `readingWidth()`/`readingHeight()`, which are zero until then.
 *
 * **Where the user was.** The stored [Position] lives in Biblesprout's app store, opened over the
 * seam as the screen opens ([storeReady]); the chapter opens on the page carrying that verse, and
 * every committed turn writes the new one back, fire-and-forget. A store that will not answer
 * (Soil locked, Soil gone) costs the bookmark and the recents and nothing else: never a dialog.
 *
 * **The chapter flows.** A turn past the last page opens the next chapter at its first page, a
 * turn back off page 0 the previous chapter at its last; across books, by [ChapterCursor].
 * Genesis 1 page 1 and Revelation 22's last page are silent no-ops. While a chapter is loading,
 * further turns are ignored: a latch, never a queue.
 *
 * **The hand turns the page.** One [ListSwipe] over the reader, fed from `dispatchTouchEvent` as
 * an observer, so the pager buttons keep working, and it drops stylus sequences itself. A
 * one-finger swipe down opens the Contents, a two-finger swipe down the Recents, a one-finger
 * swipe up walks back along a trail of hops.
 *
 * **The passage view.** The same screen in a second mode: opened by Soil on a wire
 * ([Seam.EXTRA_BIBLE_WIRE], a link followed), the reader shows exactly the verses of that
 * reference under its canonical label, with a Full chapter door at the bar's end. A turn past
 * either end is a silent no-op and no position is written. Picking a chapter from the Contents
 * or the Recents switches this screen into chapter mode in place. Full chapter and a
 * cross-reference tap each launch a SECOND instance of this Activity over this one, so Back
 * comes back to where the reader was.
 *
 * **Nothing about what is read is ever logged**: book and chapter numbers, page counts and
 * durations only ("where, not what").
 */
class BibleActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBibleBinding
    private lateinit var readerView: ReaderView
    private lateinit var loader: ChapterLoader
    private lateinit var passages: PassageLoader

    /** The app store, once Soil has lent it; null when it would not. See [remember]. */
    private val storeReady = CompletableDeferred<BibleStore?>()

    /** Set on IO when Soil lends the store, taken on Main in [onDestroy]: whichever side comes
     *  second closes it, so a lease that arrives after the screen is gone is closed at once. */
    private val lease = AtomicReference<ISeamStore?>(null)

    /** Set first thing in [onDestroy]; read by [openStore] on IO. */
    @Volatile private var destroyed = false

    /** What the lease is bound to: this screen's life. */
    private val owner: IBinder = Binder()

    private var chapter: ChapterPages? = null

    /** The passage on screen. **Non-null is passage mode**, the one flag the screen branches on;
     *  [chapter] is null while it stands, and vice versa. */
    private var passage: PassagePages? = null

    private var pageIndex = 0

    /** The verses picked by their numbers, of the chapter or the passage on screen. They outlive
     *  a page turn and the bars going; another chapter or passage starts with none. */
    private var picked: Set<Int> = emptySet()

    /** A chapter-mode landing from our own Full chapter button, read from the Intent in
     *  [onCreate]; null for every other launch. Its presence wins over a wire. */
    private var landing: Landing? = null

    /** The wire this showing opens on, read once in [onCreate]; null for the reader where it was left. */
    private var openingReference: String? = null

    /** True when THIS process launched this instance, one screen further along a trail, which a
     *  swipe up walks back. The instance Soil or the launcher opened is the trail's origin. */
    private var ownLaunch = false

    /** The footnote popup while it is up; null otherwise. One at a time, dismissed on the way out. */
    private var footnotePopup: FootnotePopup? = null

    /** The same for the word panel, and the latch while its word is being read. */
    private var wordPopup: WordPopup? = null
    private var readingWord = false

    /** The verses that use a word, while they are up, and the latch while they are being read. */
    private var usesPanel: WordUsesPanel? = null
    private var gatheringUses = false

    /** A verse of that list is being opened over this reader, until this one is back. */
    private var openingUse = false

    /** True while a chapter is being built. The latch that makes a fast flip drop, not queue. */
    private var loading = false

    /** The one-finger flip, and the swipes, over the reading band. Built in [onCreate]. */
    private var swipe: ListSwipe? = null

    private var contentsPanel: ContentsPanel? = null
    private var recentsPanel: RecentsPanel? = null
    private var gatheringRecents = false
    private var copying = false
    private var notesPanel: BacklinksPanel<NotesModel.NoteGroup>? = null
    private var gatheringNotes = false
    private var searchPanel: SearchPanel? = null
    private var lastSearch: SearchResults? = null
    private var searching = false

    /** Position writes: the one in flight, and the latest one that arrived while it was. The
     *  writer runs in [BiblesproutApp.appScope], so the last write outlives the screen. */
    private var writing = false
    private var pendingWrite: String? = null
    private var writer: Job? = null

    /** The "Loading…" line, shown only if the work outlasts [LOADING_DELAY_MS]. */
    private val showLoading = Runnable { binding.loading.visibility = View.VISIBLE }

    /** The bars hidden and shown, on the state every app shares. */
    private lateinit var chrome: TextChrome

    /** The verse a re-laid page must hold. Kept from the last page the person turned to, so the
     *  bars going and coming back land on the page they left. */
    private var placeVerse = 1

    /** The same for a passage, as a share of its length: its pages carry no verses. */
    private var placeShare = 0f

    /** When and where the last tap on nothing was: a second one there flips the bars. */
    private var blankTapAt = 0L
    private var blankTapX = 0f
    private var blankTapY = 0f

    /** The touch in progress began on the corner button or its columns. */
    private var onChrome = false

    /** The buttons of a device without finger touch. They turn the page whether or not the pager
     *  is on the glass. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        (::chrome.isInitialized && DeviceButtons.handle(event) {
            when (it) {
                DeviceButton.PREVIOUS -> turnTo(pageIndex - 1)
                DeviceButton.NEXT -> turnTo(pageIndex + 1)
                DeviceButton.TOOLBARS -> chrome.toggle()
                DeviceButton.CONTENTS -> Unit
            }
        }) || super.dispatchKeyEvent(event)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        landing = landingFromIntent()
        openingReference = if (landing != null) null else wireFromIntent(intent)
        ownLaunch = landing != null || intent?.hasExtra(EXTRA_OWN) == true
        binding = ActivityBibleBinding.inflate(layoutInflater)
        setContentView(binding.root)
        TopGuard.applyInsetPadding(binding.root)

        loader = ChapterLoader(this)
        passages = PassageLoader(loader)
        openStore()

        readerView = ReaderView(this)
        binding.readerBand.addView(
            readerView,
            0, // under the loading line, which the band keeps on top
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        // Armed on the reading band only: a drag across the chrome is not a page turn.
        swipe = ListSwipe(
            region = { readerView },
            onFlipNext = { turnTo(pageIndex + 1) },
            onFlipPrevious = { turnTo(pageIndex - 1) },
            onSwipeDown = { openContents() },
            onSwipeUp = { walkBack() },
            onTwoFingerSwipeDown = { openRecents() },
            onTap = { x, y -> onPageTap(x, y) },
            onLongPress = { x, y -> onPagePress(x, y) },
        )

        binding.title.setText(R.string.bible_title)
        binding.btnBack.setOnClickListener { finish() }
        binding.btnBack.setOnLongClickListener { hint(R.string.cd_bible_back) }
        val seedling = TouchlessTools.menu(binding.startGroup, this, Intent(Seam.ACTION_QUICK_MENU).setPackage(BuildConfig.SOIL_PACKAGE))
        // Two doors to the same panel: the button, and the title that names where you are.
        binding.btnContents.setOnClickListener { openContents() }
        binding.btnContents.setOnLongClickListener { hint(R.string.cd_bible_contents) }
        binding.title.setOnClickListener { openContents() }
        binding.title.setOnLongClickListener { hint(R.string.cd_bible_contents) }
        binding.btnRecents.setOnClickListener { openRecents() }
        binding.btnRecents.setOnLongClickListener { hint(R.string.cd_bible_recents) }
        binding.btnSearch.setOnClickListener { openSearch() }
        binding.btnSearch.setOnLongClickListener { hint(R.string.cd_bible_search) }
        binding.btnFullChapter.setOnClickListener { openFullChapter() }
        binding.btnFullChapter.setOnLongClickListener { hint(R.string.bible_full_chapter) }
        binding.btnClearPicks.setOnClickListener { pick(emptySet()) }
        binding.btnClearPicks.setOnLongClickListener { hint(R.string.cd_bible_clear_picks) }
        binding.btnCopy.visibility = View.VISIBLE
        binding.btnCopy.setOnClickListener { copyPassage() }
        binding.btnCopy.setOnLongClickListener { hint(R.string.cd_bible_copy) }
        binding.btnNotes.visibility = View.VISIBLE
        binding.btnNotes.setOnClickListener { openNotes() }
        binding.btnNotes.setOnLongClickListener { hint(R.string.cd_bible_notes) }
        binding.btnPrevPage.setOnClickListener { turnTo(pageIndex - 1) }
        binding.btnPrevPage.setOnLongClickListener { hint(R.string.cd_bible_prev_page) }
        binding.btnNextPage.setOnClickListener { turnTo(pageIndex + 1) }
        binding.btnNextPage.setOnLongClickListener { hint(R.string.cd_bible_next_page) }
        for (button in listOf<View>(
            binding.btnBack, binding.btnContents, binding.btnSearch, binding.btnRecents,
            binding.btnClearPicks, binding.btnFullChapter, binding.btnCopy, binding.btnPrevPage, binding.btnNextPage, binding.btnNotes,
        )) {
            TooltipCompat.setTooltipText(button, button.contentDescription)
        }
        // The title is centred on the SCREEN, so its margins must clear the WIDER of the two
        // groups, and the end one grows by a button when Full chapter shows.
        binding.topBarRow.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> balanceTitle() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finish()
        })

        val prefs = BiblesproutPrefs(this)
        val app = application as BiblesproutApp
        chrome = TextChrome(
            this, binding.readerBand,
            listOf(binding.topBarRow, binding.topLine, binding.pagerLine, binding.pager),
            entries = {
                listOfNotNull(
                    binding.btnBack, seedling, binding.btnContents, binding.btnClearPicks, binding.btnFullChapter,
                    binding.btnSearch, binding.btnRecents, binding.btnCopy, binding.btnNotes,
                ).map { TextChrome.Entry(it) }
            },
            local = prefs.chromeHidden,
            readShared = app::sharedChromeHidden,
            writeShared = app::putSharedChromeHidden,
            onChanged = { prefs.chromeHidden = it },
        )
        // The bars gone or back: the page is another size, and its words are laid out again.
        readerView.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (oldBottom > oldTop && bottom - top != oldBottom - oldTop) readerView.post { relay() }
        }

        // Pagination needs the band's real size, so nothing starts before its first layout.
        binding.readerBand.doOnLayout { openFirst() }
    }

    /** A link followed while this instance is up: the passage opens in place, a deliberate move. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val wire = wireFromIntent(intent) ?: return
        if (readerView.readingWidth() <= 0) { openingReference = wire; return }
        openPassage(wire, stamp = true)
    }

    override fun onDestroy() {
        destroyed = true
        super.onDestroy()
        // A Dialog outliving its finishing Activity is a window leak.
        contentsPanel?.dismiss()
        recentsPanel?.dismiss()
        notesPanel?.dismiss()
        searchPanel?.dismiss()
        footnotePopup?.dismiss()
        wordPopup?.dismiss()
        usesPanel?.dismiss()
        binding.root.removeCallbacks(showLoading)
        loader.close()
        // The position writer drains its pending write first (it runs on Main, past this
        // screen), and only then is the lease closed.
        val held = lease.getAndSet(null) ?: return
        val drain = writer
        BiblesproutApp.appScope.launch {
            drain?.join()
            withContext(Dispatchers.IO) { runCatching { held.close() } }
        }
    }

    /** The swipe detector is an observer fed from here: it consumes nothing, so dispatch always
     *  continues to the views and every button keeps its tap. */
    override fun onResume() {
        super.onResume()
        openingUse = false
        chrome.follow()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (chrome.spend(ev)) return true
        // A touch on the corner button or its columns is not one on the page under them.
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) onChrome = chrome.over(ev)
        if (!onChrome) swipe?.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    // --- the store ----------------------------------------------------------

    /**
     * The app store, lent by Soil over the seam, opened as the screen opens and never waited for
     * on Main. Everything that needs it ([openFirst], the recents, the position) takes
     * [storeReady]; a store Soil would not lend is null there, logged by class only.
     */
    private fun openStore() {
        lifecycleScope.launch(Dispatchers.IO) {
            val store = runCatching {
                val seam = (application as BiblesproutApp).soil.seam()
                val opened = seam.openAppStore(BibleSchema.SCHEMA, owner)
                lease.set(opened)
                // The screen went while Soil was answering: nothing will use it, close it now.
                if (destroyed) {
                    lease.getAndSet(null)?.let { runCatching { it.close() } }
                    return@runCatching null
                }
                BibleStore(SeamStoreRows(opened))
            }.onFailure { e ->
                Log.w(TAG, "the store could not be opened: ${e.javaClass.simpleName}")
            }.getOrNull()
            storeReady.complete(store)
        }
    }

    /** The store, when it has answered; null before that and when there is none. Cheap. */
    private fun storeNow(): BibleStore? = if (storeReady.isCompleted) storeReady.getCompleted() else null

    // --- reading ------------------------------------------------------------

    /**
     * The first open, in the mode this instance was launched in: our own Full chapter landing,
     * else the wire Soil handed over, else the stored position, or Genesis 1 when there is none.
     */
    private fun openFirst() {
        landing?.let { at ->
            openChapter(at.ref) { pages -> ChapterPaginator.pageContaining(pages.anchors, at.verse) }
            return
        }
        openingReference?.let { wire ->
            // Followed from a notebook or a document: a deliberate move, and therefore a pick.
            openPassage(wire, stamp = true)
            return
        }
        lifecycleScope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching { storeReady.await()?.readPosition() }.getOrNull()
            }
            val at = Position.decode(raw) ?: Position.GENESIS_1
            openChapter(ChapterRef(at.usfm, at.chapter)) { pages ->
                ChapterPaginator.pageContaining(pages.anchors, at.verse)
            }
        }
    }

    /** Loads [ref] and shows the page [pageFor] picks out of it (first, last, or a verse's). */
    private fun openChapter(ref: ChapterRef, keep: Int? = null, pageFor: (ChapterPages) -> Int) {
        if (loading) return
        val width = readerView.readingWidth()
        val height = readerView.readingHeight()
        if (width <= 0 || height <= 0) return
        loading = true
        binding.root.postDelayed(showLoading, LOADING_DELAY_MS)
        lifecycleScope.launch {
            val began = SystemClock.elapsedRealtime()
            val built = withContext(Dispatchers.IO) { runCatching { loader.chapter(ref, width, height) } }
            binding.root.removeCallbacks(showLoading)
            binding.loading.visibility = View.GONE
            loading = false
            built
                .onSuccess { pages ->
                    if (chapter?.ref != pages.ref) pick(emptySet())
                    chapter = pages
                    // A chapter established: whatever passage stood here is over. Done on SUCCESS
                    // only: a failed open must leave the screen as it was.
                    passage = null
                    applyMode()
                    Slog.d(TAG) {
                        "chapter ${pages.usfm} ${pages.chapter}: ${pages.size} page(s) in " +
                            "${SystemClock.elapsedRealtime() - began} ms"
                    }
                    binding.title.text = getString(R.string.bible_chapter_title, pages.bookName, pages.chapter)
                    show(pageFor(pages).coerceIn(0, pages.size - 1))
                    if (keep != null) placeVerse = keep
                    prefetchNeighbours(ref, width, height)
                }
                .onFailure { e ->
                    // The chapter reference, never its text: "where, not what".
                    Log.w(TAG, "could not open ${ref.usfm} ${ref.chapter}", e)
                    Dialogs.problem(this@BibleActivity, R.string.bible_unavailable_title, R.string.bible_unavailable_body)
                }
            relayIfWanted()
        }
    }

    /**
     * Opens a passage: [wire] decoded, read, flowed and paginated by [PassageLoader], then page 1.
     * [stamp] records it as a pick: true for the wire Soil opened us on and for a row re-picked
     * from the Recents. The same `loading` latch a chapter takes. A wire the source has nothing
     * for is the problem dialog; **the wire itself is never logged**.
     */
    private fun openPassage(wire: String, stamp: Boolean, share: Float = 0f) {
        if (loading) return
        val width = readerView.readingWidth()
        val height = readerView.readingHeight()
        if (width <= 0 || height <= 0) return
        loading = true
        binding.root.postDelayed(showLoading, LOADING_DELAY_MS)
        lifecycleScope.launch {
            val began = SystemClock.elapsedRealtime()
            val built = withContext(Dispatchers.IO) { runCatching { passages.passage(wire, width, height) } }
            binding.root.removeCallbacks(showLoading)
            binding.loading.visibility = View.GONE
            loading = false
            built
                .onSuccess { pages ->
                    if (passage?.wire != pages.wire) pick(emptySet())
                    passage = pages
                    chapter = null
                    Slog.d(TAG) { "passage: ${pages.size} page(s) in ${SystemClock.elapsedRealtime() - began} ms" }
                    binding.title.text = pages.label
                    applyMode()
                    show((share * pages.size + 0.01f).toInt().coerceIn(0, pages.size - 1))
                    placeShare = share
                    if (stamp) recordRecentReference(pages.wire)
                }
                .onFailure { e ->
                    Log.w(TAG, "could not open a passage", e)
                    Dialogs.problem(this@BibleActivity, R.string.bible_unavailable_title, R.string.bible_passage_unavailable_body)
                }
            relayIfWanted()
        }
    }

    /** The reading band changed size under the page on screen: the same place, laid out for the
     *  new one. While something is being opened it waits: that was laid out for the old size. */
    private fun relay() {
        if (isFinishing || isDestroyed) return
        if (loading) { relayWanted = true; return }
        // The keyboard under the search panel is not the page changing.
        if (searchPanel != null) return
        passage?.let { openPassage(it.wire, stamp = false, share = placeShare); return }
        val verse = placeVerse
        chapter?.let { openChapter(it.ref, keep = verse) { pages -> ChapterPaginator.pageContaining(pages.anchors, verse) } }
    }

    /** Whatever was being opened has: lay it out again if the band changed size meanwhile. */
    private fun relayIfWanted() {
        if (!relayWanted) return
        relayWanted = false
        relay()
    }

    private var relayWanted = false

    /** Builds the chapters on either side into the loader's cache, after the current chapter is
     *  on screen, so a flow across a chapter edge is one `invalidate()`. */
    private fun prefetchNeighbours(ref: ChapterRef, width: Int, height: Int) {
        val cursor = loader.cursorNow() ?: return
        val neighbours = listOfNotNull(cursor.next(ref), cursor.prev(ref)).filter { loader.cached(it) == null }
        if (neighbours.isEmpty()) return
        lifecycleScope.launch(Dispatchers.IO) {
            for (neighbour in neighbours) {
                if (!isActive) return@launch
                runCatching { loader.chapter(neighbour, width, height) }
                    .onFailure { Slog.d(TAG) { "prefetch ${neighbour.usfm} ${neighbour.chapter} skipped" } }
            }
        }
    }

    /** A turn, from a pager tap or a swipe. Inside the chapter it is a page; off either end it
     *  flows into the neighbouring chapter, and at the ends of the book it is a silent no-op. */
    private fun turnTo(index: Int) {
        if (loading) return
        passage?.let { pages ->
            if (index in 0 until pages.size) show(index)
            return
        }
        val pages = chapter ?: return
        when {
            index in 0 until pages.size -> show(index)
            index >= pages.size -> loader.cursorNow()?.next(pages.ref)?.let { openChapter(it) { 0 } }
            else -> loader.cursorNow()?.prev(pages.ref)?.let { next -> openChapter(next) { it.size - 1 } }
        }
    }

    /** Draws page [index] and remembers it: every committed turn in chapter mode is a written
     *  position; a passage writes none. */
    private fun show(index: Int) {
        passage?.let { pages ->
            pageIndex = index
            placeShare = index.toFloat() / pages.size
            readerView.show(pages.rendered[index])
            binding.pageIndicator.text = getString(R.string.bible_page_indicator, index + 1, pages.size)
            return
        }
        val pages = chapter ?: return
        pageIndex = index
        placeVerse = pages.anchors.getOrElse(index) { 1 }
        readerView.show(pages.rendered[index])
        binding.pageIndicator.text = getString(R.string.bible_page_indicator, index + 1, pages.size)
        remember(pages, index)
    }

    // --- the Contents -------------------------------------------------------

    /** The Contents panel over the loader's one read of the source's `book` table. Before the
     *  first chapter has shown there are none and the call does nothing; while one is up a second
     *  call is a no-op too. A picked chapter opens at its first page. */
    private fun openContents() {
        if (contentsPanel != null) return
        val books = loader.booksNow()
        val at = currentChapter() ?: return
        if (books.isEmpty()) return
        contentsPanel = ContentsPanel(
            this, books, at,
            onDismissed = { contentsPanel = null },
            onPicked = { picked -> goTo(picked) },
        ).also { it.show() }
    }

    /** A **pick**: a chapter chosen by name, as opposed to a turn. It opens at its first page and
     *  is recorded as a recent. Dropped whole while a load is running. */
    private fun goTo(ref: ChapterRef) {
        if (loading) return
        recordRecent(ref)
        openChapter(ref) { 0 }
    }

    /** A passage pick, from the Recents: opens in place and is re-stamped as the newest recent. */
    private fun goToPassage(wire: String) {
        if (loading) return
        openPassage(wire, stamp = true)
    }

    // --- the Recents --------------------------------------------------------

    /** The Recents panel: the rows read from the store on IO first (a store that will not answer
     *  is an empty list, never a dialog), then selected by [RecentChapters.select] and shown. */
    private fun openRecents() {
        if (recentsPanel != null || gatheringRecents) return
        gatheringRecents = true
        lifecycleScope.launch {
            val began = SystemClock.elapsedRealtime()
            val stored = withContext(Dispatchers.IO) {
                val store = runCatching { storeReady.await() }.getOrNull()
                runCatching { store?.readRecents(RecentChapters.KEEP) }.getOrNull().orEmpty() to
                    runCatching { store?.readRecentRefs(RecentChapters.KEEP) }.getOrNull().orEmpty()
            }
            gatheringRecents = false
            if (recentsPanel != null || isFinishing || isDestroyed) return@launch
            val (storedChapters, storedRefs) = stored
            val rows = RecentChapters.select(storedChapters, storedRefs, chapter?.ref, passage?.wire)
            Slog.d(TAG) {
                "recents: ${rows.size} of ${storedChapters.size}+${storedRefs.size} in ${SystemClock.elapsedRealtime() - began} ms"
            }
            recentsPanel = RecentsPanel(
                this@BibleActivity, rows,
                onDismissed = { recentsPanel = null },
                onPicked = { picked -> goTo(picked) },
                onPickedPassage = { wire -> goToPassage(wire) },
            ).also { it.show() }
        }
    }

    /** Stamps [ref] at the front of the recents, fire-and-forget on IO. A failure is a log line,
     *  never a dialog, and the reference itself is never logged. */
    private fun recordRecent(ref: ChapterRef) {
        val at = System.currentTimeMillis()
        lifecycleScope.launch(Dispatchers.IO) {
            val store = runCatching { storeReady.await() }.getOrNull() ?: return@launch
            runCatching { store.writeRecent(ref, at, RecentChapters.KEEP) }.onFailure { Slog.d(TAG) { "recent not saved" } }
        }
    }

    /** [recordRecent] for a passage: the wire is the row's key, and it is never logged. */
    private fun recordRecentReference(wire: String) {
        val at = System.currentTimeMillis()
        lifecycleScope.launch(Dispatchers.IO) {
            val store = runCatching { storeReady.await() }.getOrNull() ?: return@launch
            runCatching { store.writeRecentRef(wire, at, RecentChapters.KEEP) }.onFailure { Slog.d(TAG) { "recent reference not saved" } }
        }
    }

    // --- Copy ---------------------------------------------------------------

    /** [next] are the picked verses: marked on the page, and Clear is there while there are any. */
    private fun pick(next: Set<Int>) {
        picked = next
        readerView.mark(next)
        binding.btnClearPicks.visibility = if (next.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun verseRuns(): List<List<Int>> = passage?.verseRuns ?: chapter?.verseRuns.orEmpty()

    /**
     * **Copy**: the picked verses, or with none the passage on screen, or the chapter being read
     * as a whole chapter, to Soil's clipboard in the `bible` kind's slot, with its words, so a notebook or a document pastes
     * it as the reference alone or the verses too without asking here again. The reader stays
     * where it is. A tap before anything is open, or while a load runs, does nothing.
     */
    private fun copyPassage() {
        if (loading || copying) return
        val passages = VersePicks.passages(verseRuns(), picked).ifEmpty { null }
            ?: passage?.let { ReferenceCodec.decode(it.wire) }
            ?: chapter?.ref?.let { listOf(ReferenceCodec.wholeChapter(it)) }
            ?: return
        val wire = ReferenceCodec.encode(passages)
        val fullLabel = ReferenceCodec.label(passages)
        // A long list of references labels itself past what a clip may carry: shortened, so
        // the copy still pastes. The words keep the whole label.
        val label = PassageMarkdown.clipLabel(fullLabel, BibleClip.MAX_LABEL_CHARS)
        copying = true
        lifecycleScope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    val text = loader.withDatabase { db ->
                        val verses = ArrayList<VerseRow>()
                        for (p in passages) for (r in p.ranges) verses.addAll(db.versesForRange(r.startKey, r.endKey))
                        PassageMarkdown.build(fullLabel, verses)
                    }
                    val clip = BibleClip(BibleClip.VERSION, wire, label, text, System.currentTimeMillis())
                    // Only what a paste can read goes on the clipboard: a clip decode would
                    // refuse would replace the one there with nothing pasteable.
                    val bytes = BibleClip.encode(clip)?.takeIf { BibleClip.decode(it) != null } ?: error("not a clip")
                    val region = SeamShared.write(bytes)
                    try {
                        (application as BiblesproutApp).soil.seam().putClip(BibleClip.SLOT, SeamClip(BibleClip.PAYLOAD_KIND, "", clip.copiedAt), region)
                    } finally {
                        region.memory.close()
                    }
                }.onFailure { Log.w(TAG, "the passage was not copied: ${it.javaClass.simpleName}") }.isSuccess
            }
            copying = false
            if (isFinishing || isDestroyed) return@launch
            if (written) Toast.makeText(this@BibleActivity, getString(R.string.bible_copied_toast, label), Toast.LENGTH_SHORT).show()
            else Dialogs.problem(this@BibleActivity, R.string.bible_copy_failed_title, R.string.bible_copy_failed_body)
        }
    }

    // --- the Notes ----------------------------------------------------------

    /**
     * The Notes panel: everything in the library that cites **what is on screen**. The scope is
     * the chapter's whole verse band, or in passage mode the passage's own ranges
     * ([NotesModel.scope]); nothing open yet is an empty scope and a silent no-op. The rows come
     * from Soil's link index over the seam, on IO, one ask per range; Soil that will not answer is
     * an empty list, never a dialog. One showing and one gather at a time, the Recents' rule.
     * **Counts and durations only** in the log.
     */
    private fun openNotes() {
        if (notesPanel != null || gatheringNotes) return
        val scope = NotesModel.scope(chapter?.ref, passage?.let { ReferenceCodec.decode(it.wire) })
        if (scope.isEmpty()) return
        gatheringNotes = true
        lifecycleScope.launch {
            val began = SystemClock.elapsedRealtime()
            val rows = withContext(Dispatchers.IO) {
                runCatching {
                    val seam = (application as BiblesproutApp).soil.seam()
                    scope.flatMap { range -> seam.bibleBacklinks(range.startKey, range.endKey) }
                }.getOrElse { e ->
                    Log.w(TAG, "the notes could not be read: ${e.javaClass.simpleName}")
                    emptyList()
                }
            }
            gatheringNotes = false
            if (notesPanel != null || isFinishing || isDestroyed) return@launch
            val groups = NotesModel.group(rows)
            Slog.d(TAG) { "notes: ${groups.size} entr(ies) of ${rows.size} row(s) over ${scope.size} range(s) in ${SystemClock.elapsedRealtime() - began} ms" }
            // The shared backlinks panel (:paper, since Calsprout): the rows are worded here.
            val pageWord = getString(com.symmetricalpalmtree.soil.paper.R.string.backlinks_page_word)
            val documentWord = getString(com.symmetricalpalmtree.soil.paper.R.string.backlinks_document_word)
            notesPanel = BacklinksPanel(
                this@BibleActivity,
                title = getString(R.string.bible_notes_title),
                emptyText = getString(R.string.bible_notes_empty, binding.title.text.toString()),
                rows = groups.map { BacklinksModel.Row(it, NotesModel.title(it, pageWord, documentWord), NotesModel.detail(it)) },
                onDismissed = { notesPanel = null },
                onPicked = ::followNote,
            ).also { it.show() }
        }
    }

    /** A row followed: Soil opens the page, or the document, in its app over this reader, and
     *  Back comes back here. */
    private fun followNote(group: NotesModel.NoteGroup) {
        if (isFinishing) return
        Slog.d(TAG) { "open a note: ${group.kind}" }
        val started = runCatching {
            startActivity(
                Intent(Seam.ACTION_FOLLOW).setPackage(BuildConfig.SOIL_PACKAGE)
                    .putExtra(Seam.EXTRA_ITEM_ID, group.itemId)
                    .putExtra(Seam.EXTRA_PAGE_ID, group.pageId.takeIf { it.isNotEmpty() }),
            )
        }.isSuccess
        if (!started) Dialogs.problem(this, R.string.bible_notes_title, R.string.bible_notes_no_soil)
    }

    // --- the Search ---------------------------------------------------------

    /** The Search panel. One showing at a time; it opens on the last results, if any. */
    private fun openSearch() {
        if (searchPanel != null) return
        searchPanel = SearchPanel(
            this, lastSearch,
            onDismissed = { searchPanel = null },
            onQuery = { typed -> search(typed) },
            onPicked = { hit -> goTo(hit.ref, hit.verse) },
        ).also { it.show() }
    }

    /**
     * What was typed, answered. A reference is checked against the source on IO (one the source
     * has no verses for is searched as words) and opened through the doors a pick takes, the
     * panel dismissed first. Words are searched on IO and handed back to the panel. One search at
     * a time. **Nothing typed is ever logged**, and neither is what was found.
     */
    private fun search(typed: String) {
        if (searching) return
        val panel = searchPanel ?: return
        searching = true
        lifecycleScope.launch {
            val began = SystemClock.elapsedRealtime()
            val route = withContext(Dispatchers.IO) {
                runCatching { loader.withDatabase { db -> SearchRoute.classify(typed, db::chapterCount) } }
                    .getOrElse { SearchRoute.classify(typed) }
            }
            val exists = when (route) {
                is SearchRoute.Words -> false
                is SearchRoute.Chapter -> withContext(Dispatchers.IO) {
                    runCatching { loader.withDatabase { db -> route.ref.chapter <= db.chapterCount(route.ref.usfm) } }.getOrDefault(false)
                }
                is SearchRoute.Passage -> withContext(Dispatchers.IO) {
                    runCatching {
                        loader.withDatabase { db -> ReferenceResolver.valid(route.passages, db::chapterCount, db::verseExists) }
                    }.getOrDefault(false)
                }
            }
            if (isFinishing || isDestroyed) { searching = false; return@launch }
            if (exists) {
                searching = false
                panel.dismiss()
                when (route) {
                    is SearchRoute.Chapter -> goTo(route.ref)
                    is SearchRoute.Passage -> goToPassage(route.wire)
                    is SearchRoute.Words -> Unit
                }
                return@launch
            }
            if (panel.isShowing) panel.showSearching()
            val found = withContext(Dispatchers.IO) { runCatching { loader.withDatabase { db -> db.search(typed) } } }
            searching = false
            found
                .onSuccess { results ->
                    lastSearch = results
                    Slog.d(TAG) { "search: ${results.hits.size} of ${results.total} in ${SystemClock.elapsedRealtime() - began} ms" }
                    if (panel.isShowing) panel.showResults(results)
                }
                .onFailure { e ->
                    Log.w(TAG, "search failed", e)
                    if (panel.isShowing) panel.showResults(SearchResults(typed, emptyList(), emptyList(), 0))
                }
        }
    }

    /** A [goTo] that lands on the page carrying [verse]: a search hit's door. */
    private fun goTo(ref: ChapterRef, verse: Int) {
        if (loading) return
        recordRecent(ref)
        openChapter(ref) { pages -> ChapterPaginator.pageContaining(pages.anchors, verse) }
    }

    // --- where the user was -------------------------------------------------

    /** Writes the page's position, fire-and-forget. **Coalesced**: while one write is in flight
     *  the next replaces the one waiting. A failure costs the bookmark and is swallowed with a
     *  log line. A store not yet lent costs this one write and nothing else. The writer is not
     *  the screen's: it runs in the app's scope, so the last turn's write still lands after the
     *  screen is destroyed, and [onDestroy] closes the lease only once it has. */
    private fun remember(pages: ChapterPages, index: Int) {
        val store = storeNow() ?: return
        val verse = pages.anchors.getOrElse(index) { 1 }
        val value = Position(pages.usfm, pages.chapter, verse).encode()
        if (writing) {
            pendingWrite = value
            return
        }
        writing = true
        writer = BiblesproutApp.appScope.launch {
            var next: String? = value
            while (next != null) {
                val writeMe = next
                withContext(Dispatchers.IO) { runCatching { store.writePosition(writeMe) } }
                    .onFailure { Slog.d(TAG) { "position not saved" } }
                next = pendingWrite
                pendingWrite = null
            }
            writing = false
        }
    }

    // --- cross references -----------------------------------------------------

    /** A tap on the page: a chapter's `\r` lines' references and footnote callers, and in both
     *  views the verse numbers. A tap on nothing is half of a double-tap. */
    private fun onPageTap(x: Float, y: Float) {
        if (loading) return
        val mark = if (passage != null) null else readerView.markAt(x, y)
        if (mark == null) {
            val verse = readerView.verseNumberAt(x, y)
            if (verse != null) pick(VersePicks.tap(verseRuns(), picked, verse)) else blankTap(x, y)
            return
        }
        when (mark) {
            is PageMark.Number -> Unit // never markAt's: the number has room of its own
            is PageMark.Reference -> {
                Slog.d(TAG) { "cross-reference tap" }
                openPassageOver(XrefWire.of(mark.targetStartKey, mark.targetEndKey))
            }
            is PageMark.Caller -> showFootnote(mark)
        }
    }

    /** A tap on nothing, twice in one place: the bars go or come back, as a double-tap does on
     *  every paper screen. */
    private fun blankTap(x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        val slop = ViewConfiguration.get(this).scaledDoubleTapSlop
        val second = now - blankTapAt <= DOUBLE_TAP_MS && hypot(x - blankTapX, y - blankTapY) <= slop
        blankTapAt = if (second) 0L else now
        blankTapX = x
        blankTapY = y
        if (second) chrome.toggle()
    }

    /** The referenced passage, one screen further: a second instance in passage mode, so Back
     *  returns to this chapter, on this page. The extras never leave this process. */
    private fun openPassageOver(wire: String) {
        startActivity(Intent(this, BibleActivity::class.java).putExtra(Seam.EXTRA_BIBLE_WIRE, wire).putExtra(EXTRA_OWN, true))
    }

    /**
     * A one-finger swipe up on the page: the notebook's walk-back gesture, in the reader. An
     * instance this process launched finishes back onto the screen it came from; the instance
     * Soil opened on a link leaves to what followed it, as Back does. The reader opened from its
     * own icon is the origin of nothing, so the swipe is silent there.
     */
    private fun walkBack() {
        if (loading) return
        if (ownLaunch || openingReference != null) {
            Slog.d(TAG) { "walk back" }
            finish()
        }
    }

    /** The footnote behind a tapped caller, in a [FootnotePopup] under its line. One at a time. */
    private fun showFootnote(mark: PageMark.Caller) {
        if (footnotePopup != null) return
        val pages = chapter ?: return
        val note = pages.footnotesById[mark.footnoteId] ?: return
        val line = onScreen(readerView.lineBounds(mark) ?: return)
        val where = note.label
            ?: note.verseKey?.let { "${VerseKey.chapterOf(it)}:${VerseKey.verseOf(it)}" }
            ?: pages.chapter.toString()
        val heading = getString(R.string.bible_chapter_title_text, Canon.chapterTitleName(pages.usfm), where)
        Slog.d(TAG) { "footnote tap: ${pages.noteLinks[note.id].orEmpty().size} link(s)" }
        footnotePopup = FootnotePopup(
            activity = this,
            anchor = line,
            heading = heading,
            text = note.text,
            links = pages.noteLinks[note.id].orEmpty(),
            onDismissed = { footnotePopup = null },
            onNavigate = { startKey, endKey -> openPassageOver(XrefWire.of(startKey, endKey)) },
        ).also { it.show() }
    }

    /** A rect in the reader's coordinates, on the screen. */
    private fun onScreen(rect: Rect): Rect {
        val at = IntArray(2)
        readerView.getLocationOnScreen(at)
        return Rect(rect).apply { offset(at[0], at[1]) }
    }

    // --- the original words -------------------------------------------------

    /**
     * A finger or the pen held still on a word, in the chapter or in a passage: the original
     * word behind it, in a [WordPopup] by its line. Anything that is not a word of scripture, and
     * the few English words with no original of their own, do nothing. **Never logged**, neither
     * the word nor where.
     */
    private fun onPagePress(x: Float, y: Float) {
        if (loading || readingWord || gatheringUses || wordPopup != null) return
        val page = readerView.page ?: return
        val spot = readerView.wordAt(x, y) ?: return
        readingWord = true
        lifecycleScope.launch {
            val began = SystemClock.elapsedRealtime()
            val study = withContext(Dispatchers.IO) {
                runCatching { loader.wordStudy(spot) }
                    .onFailure { Log.w(TAG, "a word could not be read: ${it.javaClass.simpleName}") }
                    .getOrNull()
            }
            readingWord = false
            // The page was turned, or the screen left, while the word was read.
            if (study == null || readerView.page !== page || isFinishing || isDestroyed) return@launch
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
            Slog.d(TAG) { "word: entry=${study.entry != null} in ${SystemClock.elapsedRealtime() - began} ms" }
            wordPopup = WordPopup(
                this@BibleActivity, onScreen(spot.line), study,
                onDismissed = { wordPopup = null },
                onStrongs = { number -> openUses(number, study.entry?.lemma) },
            ).also { it.show() }
        }
    }

    /** Every verse that uses the word numbered [strongs], read on IO and then shown, in a
     *  [WordUsesPanel]. **Counts and durations only** in the log, never the word. */
    private fun openUses(strongs: String, lemma: String?) {
        if (usesPanel != null || gatheringUses) return
        gatheringUses = true
        lifecycleScope.launch {
            val began = SystemClock.elapsedRealtime()
            val read = withContext(Dispatchers.IO) { runCatching { loader.withDatabase { db -> db.usesOf(strongs) } } }
            gatheringUses = false
            if (isFinishing || isDestroyed) return@launch
            val uses = read.getOrElse { e ->
                Log.w(TAG, "a word's verses could not be read: ${e.javaClass.simpleName}")
                Dialogs.problem(this@BibleActivity, R.string.bible_unavailable_title, R.string.bible_uses_unavailable_body)
                return@launch
            }
            Slog.d(TAG) { "uses: ${uses.verses.size} of ${uses.total} in ${SystemClock.elapsedRealtime() - began} ms" }
            usesPanel = WordUsesPanel(
                this@BibleActivity, uses, lemma,
                onDismissed = { usesPanel = null },
                onPicked = ::openUse,
            ).also { it.show() }
        }
    }

    /** A verse of the list, on its own page of its chapter as a search hit is, but in a second
     *  instance over this one, so Back comes back to the list. */
    private fun openUse(hit: SearchHit) {
        if (openingUse) return
        openingUse = true
        recordRecent(hit.ref)
        openChapterOver(hit.ref, hit.verse)
    }

    // --- the passage's doors ------------------------------------------------

    /** **Full chapter**: a second instance of this Activity in chapter mode, opened at the first
     *  range's verse, so Back comes back to the passage. */
    private fun openFullChapter() {
        val pages = passage ?: return
        openChapterOver(pages.openAt, pages.openVerse)
    }

    /** [ref] on the page carrying [verse], one screen further, as [openPassageOver] is. */
    private fun openChapterOver(ref: ChapterRef, verse: Int) {
        startActivity(
            Intent(this, BibleActivity::class.java)
                .putExtra(EXTRA_USFM, ref.usfm)
                .putExtra(EXTRA_CHAPTER, ref.chapter)
                .putExtra(EXTRA_VERSE, verse)
                .putExtra(EXTRA_OWN, true),
        )
    }

    /** Our own chapter launch, or null for every other. Total: an extra set this build cannot
     *  read opens the reader where it was left, never a failure. */
    private fun landingFromIntent(): Landing? {
        val extras = intent ?: return null
        val book = Canon.tryUsfm(extras.getStringExtra(EXTRA_USFM) ?: return null) ?: return null
        val chapter = extras.getIntExtra(EXTRA_CHAPTER, 0)
        if (chapter < 1) return null
        return Landing(ChapterRef(book.usfm, chapter), extras.getIntExtra(EXTRA_VERSE, 1).coerceAtLeast(1))
    }

    /** The wire an Intent carries, when it carries one this build can read. Untrusted input. */
    private fun wireFromIntent(intent: Intent?): String? =
        intent?.getStringExtra(Seam.EXTRA_BIBLE_WIRE)?.takeIf { BibleAddress.isWire(it) && ReferenceCodec.decode(it) != null }

    /** Where the Contents and the Recents think the reader is: the chapter, or the passage's first. */
    private fun currentChapter(): ChapterRef? = chapter?.ref ?: passage?.openAt

    // --- chrome -------------------------------------------------------------

    /** The chrome the mode owns: the Full chapter door, which belongs to a passage and to
     *  nothing else. GONE, never disabled: a disabled button is invisible on e-ink. */
    private fun applyMode() {
        binding.btnFullChapter.visibility = if (passage != null) View.VISIBLE else View.GONE
    }

    /** Keeps the title's centre honest: its two margins must be equal and must clear the wider
     *  of the bar's two groups. Measured, never a dp constant. */
    private fun balanceTitle() {
        val widest = maxOf(binding.startGroup.width, binding.endGroup.width)
        if (widest <= 0) return
        val params = binding.title.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (params.marginStart == widest && params.marginEnd == widest) return
        params.marginStart = widest
        params.marginEnd = widest
        // Posted: we are inside the bar's own layout pass.
        binding.title.post { binding.title.requestLayout() }
    }

    /** Every icon button names itself on a long press: words read better than glyphs on e-ink. */
    private fun hint(res: Int): Boolean {
        Toast.makeText(this, getString(res), Toast.LENGTH_SHORT).show()
        return true
    }

    /** Where our own Full chapter launch lands: the chapter, and the verse to open on. */
    private class Landing(val ref: ChapterRef, val verse: Int)

    companion object {
        private const val TAG = "BibleScreen"

        /** A load faster than this says nothing; only a slow one gets a word on screen. */
        private const val LOADING_DELAY_MS = 300L

        /** Lift to lift, so longer than the system's own, which is lift to touch. */
        private const val DOUBLE_TAP_MS = 500L

        // Our own launches' extras: this screen launching itself, in-process only, so they are
        // not part of any contract and nothing outside this file writes them.
        private const val EXTRA_USFM = "com.symmetricalpalmtree.soil.biblesprout.USFM"
        private const val EXTRA_CHAPTER = "com.symmetricalpalmtree.soil.biblesprout.CHAPTER"
        private const val EXTRA_VERSE = "com.symmetricalpalmtree.soil.biblesprout.VERSE"

        /** Set on every launch this process makes: one hop along a trail a swipe up walks back. */
        private const val EXTRA_OWN = "com.symmetricalpalmtree.soil.biblesprout.OWN"
    }
}
