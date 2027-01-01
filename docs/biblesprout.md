# Biblesprout

The Bible reader: the third Sprout app, and the first with no items of its own. Notesprout SN's
`NSE · Bible` extension brought across whole and put in Soil's shape: the same reader, pager,
Contents, Recents, Search, cross-references, footnotes and passage view, with its state in
Soil's app store over the seam instead of a host's, found by Soil as a Sprout app, and with
Send and the pushed notes index replaced by the clipboard and Soil's own link index. The
Berean Standard Bible (public domain), bundled as `bsb.bible`, 41 MB of SQLite, with Strong's
dictionary beside it as `strongs.lexicon`, 2.5 MB. Both are built by `tools/bible` (its README has
the recipe) and copied once to the app's no-backup storage.

## The parts

| Module | What |
|---|---|
| `:bible-ref` | Pure Kotlin, shared by every app and Soil: the canon (66 books, aliases, chapter counts), `VerseKey`, `ReferenceParser`, `ReferenceCodec` (the wire), `ReferenceResolver`, `ReferenceText` (typed words to a wire, a wire to its label), `ReferenceScan` (references in prose, each on one line: "1. Genesis" never reaches the next line's number), `VerseCap` |
| `:biblesprout` | The app: `BibleActivity` and its panels, `ChapterLoader`, `BibleDatabase`, `LexiconDatabase`, `ContentInstaller`, `BibleStore` over the seam's store lease, `PassageService` |
| `:seam` | `BibleAddress` (`bible:<wire>`), `ISeamStore` and `openAppStore`, `bibleBacklinks`, `passageText` and `IBibleText`, `ACTION_OPEN_BIBLE`, `EXTRA_BIBLE_WIRE` |
| `:soil` | `ItemApps.findBible`, `FollowLinkActivity`'s Bible branch, `AppStoreLease`, `BibleTextClient`, the index's Bible columns and `LinkRebuild` |

## The reference

A reference is read by one grammar everywhere, SN's: a book by name, code or alias, with Roman
and ordinal prefixes; chapters, verses, dashes of any kind, lists that carry the chapter forward
(`John 3:14-16, 18`), several references in one line (`; Acts 1:3`). Its wire is
`USFM:c:v-c:v` per range, joined by `,`, a whole chapter as `c:0-c:999`: byte for byte SN's, so
an SN notebook's Bible links read. The chapters are bounded by the canon's own counts; whether a
verse exists only the reader knows, and it says so when a link is followed.

## Reaching it

Biblesprout's icon, and its row in Soil's side menu, open the reader where it was left. Soil
finds the app by the screen that answers `ACTION_OPEN_BIBLE`, as it finds an item app by
`ACTION_OPEN_ITEM`; the screen is guarded by the seam permission. A link into the Bible from a
notebook or a document is followed through Soil (`ACTION_FOLLOW` with `EXTRA_BIBLE_WIRE`), and
the reader opens on the passage over the app that followed it, in passage mode. Standard launch
mode on purpose: Full chapter and a cross-reference tap stack a second reader over the first,
and Back comes back.

## The store

The last-read position and the recents live in Soil's app store, `garden/app_<package>.db`,
under the global key, re-keyed and backed up with everything else. The reader declares its three
tables once (`BibleSchema`: `state`, `recent`, `recent_ref`) and opens the store with
`openAppStore`; Soil lends an `ISeamStore` minted for the app's uid, every statement checked,
no DDL through the gate, dead with the app's process. A store Soil will not lend costs the
bookmark and the recents and nothing else. The position is written from the app's scope, not the
screen's, so the last turn's write lands after the screen closes, and the lease is closed only
after it; a lease that arrives after the screen has gone is closed at once.

## The word behind a word

A finger or the pen held still on a word, on any device, opens the original word behind it (2027-01-01): the
English that word became, which is often more than the one pressed ("In the beginning"), the form
that stands in the verse and its transliteration, its parsing, and its entry in Strong's: root
word, definition, derivation, how the King James renders it, and the number. It works in a chapter,
in a psalm's superscription and in a passage. The words wear no mark: the page looks like print
until it is asked.

- **Where a word stands.** The page is drawn from atoms, and each word of scripture carries its
  address in the source: the block, and the character it starts at. `ReaderTypography` records the
  addresses only for a page that will be drawn, never while it measures, and nothing about a word
  is read until one is pressed (60 to 75 ms, both devices), so opening a chapter and turning a
  page cost what they did.
- **A hit is exact.** `ReaderView.wordAt` finds the character under the finger and `PageWords`
  the printed word around it. White paper, a space, a margin, an indent, a verse number, a
  footnote's `*`, a section heading and a parallel-passage line do nothing. Nor does an English
  word with no original of its own.
- **One printed word may hold two** ("earth—the"). The character pressed decides, and on
  punctuation the nearest.
- **The passage view** reads its verses as `VerseSlice`s, the spans of the blocks each verse is
  printed in, in place of the plain `verse.text`, which has no addresses. The builder fails if the
  two ever differ by a word. Copy and the passage service still read the plain text.
- **The panel** (`WordPopup`) is the footnote's box (`AnchoredPanel`): bordered, no dim, by the
  line that was pressed, under it if it fits, else over it, else against the side with more room.
  Any entry longer than the glass scrolls under its heading. Hebrew is wrapped as its own run in
  views pinned left to right, or it turns the line round and takes the brackets with it.
- **The hold** is `ListSwipe`'s, in `:paper`: the same still finger its tap is made of, after the
  system's long-press time. What follows it is no tap and no swipe.

### Every verse that uses it

The Strong's number at the foot of the panel is underlined, and opens every verse that uses the word
(2027-01-01): the Search panel's shape, titled with the root word and the number, in reading order,
a verse once however often it uses it.

- **At most 300**, and the line under the title says so: "First 300 of 5364 verses" for the Greek
  article. The count is of verses whose English **shows** the word; the source holds no others.
- **The word's own English is bold**, found by its address and not by its spelling: the "and" that
  is this word, and not the one beside it.
- **A verse opens over the list**, in a second reader on that verse's page, and is a recent as a
  search hit is. Back, or a swipe up, comes back to the list on the page it was left on.
- **Only the blocks the word stands in are read** (`BibleDatabase.usesOf`): reading whole chapters
  took a second on the Nomad, for a word met in two hundred of them. Each block's part of a verse is
  looked for in the verse's plain text; the 19 lines in the whole Bible that their verse says twice
  are told apart by reading the chapter.
- `HitPager` is the rows and the pager of both this panel (`WordUsesPanel`) and Search.

## Picking verses

A tap on a verse's number picks the verse, by the finger or the pen, in a chapter and in a passage
(2027-01-01). `VersePicks` is the rule, and `ReaderView` the mark.

- **The taps.** The first picks one verse. A tap past either end reaches that verse and takes
  everything between; a tap on a picked verse lets it go, which is how a gap is made; a tap in a gap
  picks that verse alone. In a passage "between" is what the passage shows, and no more.
- **The mark** is a line under the verse, its number and every word of it, over the pages it runs
  on to. It is drawn over the page as it was laid out: nothing moves, and the page is drawn again only when
  something on it changed.
- **The number has room round it**, 16 dp at the sides and 8 dp above and below its line, and the nearest number
  wins. A footnote's `*` and a cross-reference go first. A word inside that room still opens its
  panel on a hold.
- **Picks outlive** a page turn, the toolbars going and coming back, and a Copy. Another chapter or
  another passage starts with none. They are the screen's: a second reader over this one has its own.
- **Clear**, an ✕ at the start of the top bar's end group, lets them all go. It is there only while
  verses are picked, so it also says so when the picked ones are on another page.
- **Copy** takes the picked verses, and with none what it always did. Neighbours are one range, also
  over a number the BSB leaves out (John 5:3–5) and across a chapter's end inside one range. A clip's
  wire holds 512 characters, some thirty separate ranges; past that Copy says it did not copy.
- **A titled psalm's verse 1 is numbered** where its words begin. The source sets that number in the
  title, where it was cut out and shown nowhere, in 116 psalms and in Zechariah 12, so the verse
  could not be picked.

Full chapter, in a passage, is the book icon on the bar as it is in the column.

## The pen

In the Bible the pen does the same on every device (Greg, 2027-01-01): what it does on MINI it does
on a Supernote, which only adds the finger. So a pen's tap opens a footnote and a cross-reference,
a tap on a verse's number picks it, its double-tap on blank paper hides and shows the toolbars, and
its hold opens a word. A hand
resting on the glass spoils none of them. Its drags turn no pages, on MINI or anywhere. This is the
Bible alone for now; the other apps are as they were.

To test it over adb: on the Nomad (Android 11) `input stylus` arrives with no tool type and is taken
for a finger, so it proves nothing about the pen. MINI's is a pen. On the Nomad a `MotionEvent` built
with `TOOL_TYPE_STYLUS` and injected from `app_process` is one.

## The Notes panel

Notes, at the pager's end, lists what in the library cites the verses on screen: the chapter's
band, or in passage mode the passage's own ranges. The rows come from Soil's link index over the
seam (`bibleBacklinks`), one row per range of each link, grouped per notebook page or document
in the order the references point. A row opens its page or document through Soil over the
reader. There is no Rebuild door here: Soil's Settings has one for the whole index.

## Copy

Copy, on the top bar, puts the picked verses, or with none picked the passage on screen, or the chapter being read as a whole chapter,
on Soil's clipboard in the `bible` slot with its verses (`clipboard.md`). The reader stays. A
label longer than a clip may carry (200 characters) is cut with "…" on the clip, the verses keep
it whole; a clip a paste could not read is never written, and the copy-failed dialog says so.

## The passage service

`PassageService` answers Soil alone with a passage's words as Markdown (`PassageMarkdown`: a
bold label line, then the verses as prose with plain numbers, a paragraph per chapter run), up
to a chapter. Soil relays it as `passageText`; a notebook applies the page's cap first. A Bible
that cannot be installed or read answers `BIBLE_UNREADABLE`, never a bare failure.

## Walked on the Nomad

Phase 2 (the reader), 2026-10-05; phases 3 to 8, 2026-10-05.

## Decisions (Greg, 2026-10-05)

- The reader is SN's, as it was; only what touched SN's host is new.
- A reference in a document becomes a link on its own, after a pause in typing; a notebook's
  handwriting is converted through the lasso's Bible button, as in SN. (Built: a reference the
  caret is in, or just past a `:`, a dash or a `,` after it, waits, so "John 3:" half typed is
  never linked as `John 3`.)
- The parser lives in a shared module, not behind a binder.
- Back references live in Soil's link index, not in a table pushed to the reader.
- The reader's state lives in Soil's app store over the seam.
- Copy in the reader, Paste in a notebook or a document, asked each time: the reference, or the
  verses with it. No Send.
- A removed reference link in a document is remembered with the document and never linked
  again by the pass; Relink Bible, on the selection's own menu and only for a removed reference,
  links it again and forgets the removal. The Link tool stays the tool for addresses.

Proposed by the build and standing until Greg says otherwise: the `bible:` address; the mirror's
three Bible columns with an empty item id; one mirror row per range; `ACTION_OPEN_BIBLE` for an
app with no items; the passage words relayed through Soil rather than bound by the apps; the
scanner's capital initial and the period a two-letter alias needs; the removal remembered by
the words and the wire; the Settings row that rebuilds the index.

## Hidden toolbars (2026-12-31)

The top bar and the pager hide together, on the state every app shares (`TextChrome`,
`docs/shell.md`): MINI's Full screen button, or a double-tap on a blank part of the page. The
page is laid out again for the new height. The place kept is the verse of the last page turned
to, so hiding and showing comes back to the same page; a passage keeps its share of the length.
The page buttons turn the page with the pager hidden.

## Traps

From SN, each guarded: `noCompress` for both files, or an asset cannot be opened by SQLite nor stamped;
the installer's one lock, or two first opens tear the copy; `configChanges="keyboard|keyboardHidden"`
on the reader, or a keyboard attaching dismisses the Search panel; a paragraph span's end is
exclusive, or it grows into every later append; no README inside `res/font/`. New: the index's
`targetItemId` is `''` for a Bible row and any future join on it must say so; a first
`passageText` call waits for the reader's copy of its Bible.
