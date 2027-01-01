# References, and Strong's in the Bible — plan (2027-01-01)

**Standing: approved by Greg, 2027-01-01. The ledger at the end says what is built.**

One branch, `references`, twelve phases, each sized for one session and walked by Greg on the
Nomad and on MINI before the next begins. Merged when Greg is happy with the whole, not before. (Not to be
confused with `references.md`, which says where older code and documents live.)

## Starting a session on this plan

1. Read `CLAUDE.md`, this file whole, and the documents the phase names.
2. Be on the branch `references`, up to date. The ledger at the end says which phase is next.
3. Do that phase only. What a later phase needs is not built early.
4. `./gradlew test` and both builds green; debug installs on the Nomad (`SN078D10012852`) and
   on MINI (`9619626100000084`), and on nothing else.
5. Hand Greg the walk one test at a time, and wait for each answer.
6. Write what was learned into the part's document and the ledger here. Commit and push.

To start one: *"Do the next phase of docs/cross-references-plan.md."*

## What Greg decided (2027-01-01)

**The Bible**

- Full chapter on the normal bar is the book icon the column already wears.
- Long press a word: its Strong's panel, as the original Biblesprout had it. Tapping the number
  lists every verse that uses it. The Bible's data grows to about 42 MB for it.
- The pen and the finger do the same in the Bible on every device; the only difference between MINI
  and the Nomad is that the Nomad also has touch. The Bible alone for now.
- Tap a verse number to pick verses. Add and Copy use the picked verses; with none picked, what is
  on screen.

**References**

- The Bible's Notes panel becomes **References**, with the same icon, in every app: Note, Document,
  Sketch, Bible, Calendar. The icon is always there, on the bottom bar's far end and in the
  column. It replaces the links button in Document and "links to here" on the page sheets. The
  Scratch Pad has none.
- It lists everything that connects to what is showing: links written in the content, links from
  elsewhere, and a new kind, the **attached** reference, which shows nowhere in the content itself.
- An attached reference joins any two of: a notebook, a sketchbook or a document; a page of a
  notebook or of a sketchbook; a Bible passage; a calendar month, week or day. It can be made from
  either end, in all five apps.
- Panels are grouped by what a reference belongs to:

  | App | Sets, in order |
  |---|---|
  | Bible | Your references · Cross-references in the Bible text |
  | Note, Sketch | This page · The whole notebook or sketchbook |
  | Document | This document |
  | Calendar, Month | This month · Weeks that fall in it · Days in it |
  | Calendar, Week | This week · Days in it |
  | Calendar, Day | This day |

- A row wears its kind's icon and says how it is connected: *Attached*, *Written here*, *Links to
  here*. Only an attached row has Remove, and Remove takes off the connection and nothing else.
- **Add** is at the top of the panel. A passage is an editable field, filled from the picked
  verses or the screen. An item is new or existing; for an existing notebook or sketchbook: the
  whole, **a new page**, or one of its pages.
- A new item uses the Garden's own New screen and its naming (the folder's scheme, else the date
  and time). The folder is the last one used here, shown on a line and changed by a tap. What is
  made opens at once, and Back comes back.
- Document gets a bottom bar: the name at the start, References at the end, always shown unless
  the toolbars are hidden.
- Tapping the name renames in Note and Sketch too.
- Copying a page copies its attached references with it, into another notebook or sketchbook too.
- Debug testing is on the Nomad and MINI.
- Set aside in `BACKLOG.md`: references on calendar events; commentaries as a set in the panel.

## What is proposed here, and stands unless Greg says otherwise

- **Where an attached reference is kept.** Once, in the file of the item it touches. Between two
  items, in the one Add was tapped in. Between two things that are not items (a day and a passage),
  in a small store of Soil's own. Backups and passphrase changes cover both already.
- **Add is one screen of Soil's**, started by all five apps, so the flow is built once. The panel
  is one shared panel in `:paper`.
- **The seam goes to version 2.** Soil and the five apps are installed together from then on.
- The same two ends added twice are one reference. A thing is never attached to itself.
- Deleting a page hides its attached references; Undo brings them back with the page.
- A copied page's attached references are taken at the copy, with the clip, so a paste has them
  even when the original has gone since. The pasted page has its own: removing one there leaves the
  original's alone. A month, week or day copied from Calendar onto a page does not bring the
  period's.
- A reference to something deleted is not listed.
- A tap inside the picked verses unpicks that verse; a tap outside them extends to it. Turning to
  another chapter clears the picks.
- In Sketch's Guides, "Reference" becomes "Reference image".
- Web addresses in a document are not listed: Soil does not index them.
- The existing typed `cal:` links and the link pickers go on naming days only.
- The round ends in debug builds on the Nomad and MINI. A release, and the Manta, are Greg's to ask for.

## What is true in the code today

| Fact | Where |
|---|---|
| A file's `soil_link` is rebuilt by its app: a document's save drops every row of page `""` and writes them again. An attached reference kept there would be lost, so it needs a table of its own | `DocumentLinks.mirror` |
| Apps cannot name a `soil_` table except through five admitted statements. A table only Soil writes needs no new exception | `SeamSql`, `SeamNames` |
| Soil gives a file its own tables on every open, so an older file gains a new one by itself | `ItemFiles.ownTables` |
| One connection per open file; a write by Soil to an open item must go through it | `ItemSessions` |
| Backup copies an item when its `updatedAt` moved: a write by Soil must touch it | `BackupPredicates`, `IndexStore.touch` |
| Every `.db` in the garden is backed up and re-keyed | `SoilFiles.storeNames`, `GlobalRotation` |
| The index knows each item's live pages | `item_page`, `setPages` |
| Nothing checks the seam's version on either side | `SeamHello` |
| Note, Document and Sketch are `singleTask`: opening another item of the same kind replaces the one showing, with a trail back | each manifest, `LinkTrail`, `DocTrail` |
| The Word data built from today's sources matches the shipped Bible's `block` table exactly, and every Strong's number in it has an entry | trial build, 2027-01-01 |
| The passage view draws from plain verse text, which has no word addresses | `PassageAtoms` |

## The shape of it

**`soil_ref`**, in each item file: `id`, `pageId` (`''` for the whole), then the far end: an item
with a page or none; or a wire; or a calendar kind and date; and `createdAt`. The same table, with
both ends spelled out, in Soil's store for pairs without an item. The index gains step 12, a
`reference` table with both ends, one row per range for a wire, rebuilt from the files and the
store by the same walk as the links.

**The seam**: a `SeamPlace` names an end (item and page, wire, or calendar kind and date).
`references(place)` answers rows from both tables, links and attached, each with its far end,
how it is connected, and the name and page number to show. `addReference(from, to)` and
`removeReference(id)`. `ACTION_ADD_REFERENCE` starts Soil's Add screen; `EXTRA_CAL_KIND` lets a
follow open a month or a week; `EXTRA_NEW_PAGE_ID` on an open asks the app for a new last page
with that id, which Soil has already attached.

## The phases

### 1. Strong's: the data and the word panel

Full chapter's icon. The builder brought into `tools/bible` with a compact word layer (glossed
words only, FTS4 kept) and the lexicon builder beside it, with their tests. `bsb.bible` rebuilt
with words; `strongs.lexicon` bundled and installed the same way. Word atoms carry their block
address in both views, the passage view included. Long press, by the finger or the pen on every device, opens
the word panel: bordered, no dim, Hebrew kept from flipping the line. No commentary button.

*Done when* a word in Genesis 1, in John 1, in a Psalm's title and in a passage each open the right
entry; a press on blank paper does nothing; page turns are as quick as before.
*Documents:* `biblesprout.md`; Biblesprout's `CLAUDE.md`, `WordPopup.kt`.

### 2. Strong's: every verse that uses it

The number on the word panel opens a paged list in the Search panel's shape, capped at 300 and
saying so. A verse opens as a search hit does, and Back comes back.

*Done when* a rare number, a common one and the capped Greek article all read right.

### 3. Picking verses

Tap a verse number, with room round it for a finger; picks may have gaps and cross pages. Marked
on the page without laying it out again. Copy uses them. Cleared by a tap, or by another chapter.

*Done when* picks hold across a page turn and the toolbars hiding, and Copy pastes exactly them
into a note and a document.

### 4. Attached references: Soil and the seam

`soil_ref`, the store, index step 12, the rebuild, the seam's calls and version 2. Import under a
new id mints new ids. No screen. Writes to an item that is open, parked and shut, each tested.

*Done when* the JVM tests and the debug self-test on both devices pass, and every existing link still
lists and follows.
*Documents:* `links.md`, `seam.md`, `items.md`, `backup.md`.

### 5. The References panel, in the Bible

`BacklinksPanel` grows sets, kind icons, the line saying how, and paging across sets. The Bible's
Notes becomes References, with the text's own cross-references from headings and footnotes.

*Done when* John 3 shows the same notes as before plus its own cross-references, each opening.

### 6. Add, to what exists

Soil's Add screen from the Bible: another passage, a calendar month, week or day, or an item or a
page picked in the Garden. The editable passage field. Remove. Follow opens a month or a week.

*Done when* each kind of target can be added from a picked verse, opened, and removed.

### 7. Add, making something new

New note, document and sketch through the Garden's New screens with the remembered folder; a new
page at the end of a notebook or a sketchbook, on its last page's paper. Cancel leaves nothing.

*Done when* each is made, opens, lists its passage, and Back returns to the Bible; a folder deleted
since falls back to the Garden's top.

### 8. Note and Sketch

The References icon, panel and Add in both; "links to here" off the page sheets; rename on the name,
with Document's dialog shared. Page delete and Undo. Copy and paste of a page carries its
attached references, within an item and into another. Adding a new note from a note comes back by
the trail. "Reference image" in Guides.

*Done when* a passage attached from either side shows on both, a page pasted into another notebook
and into another sketchbook lists what the original did, and the pen is unharmed by any of it.

### 9. Document

The bottom bar with the name and References, the panel and Add; the old links button gone.
Attached references outlive a save.

*Done when* an attached passage is still there after typing, a mode switch and a reopen, with a
Bluetooth keyboard attached.

### 10. Calendar

Months and weeks as ends; the panel's sets; the icon always there; Add.

*Done when* a note on September, one on a week crossing two months and one on a day list exactly
where the table above says.

### 11. The edges

Backup, restore, a restore of a backup made before this round, passphrase change, the Links rebuild,
export and import as a copy, deleted items on either end, the library locked.

*Done when* each is checked and what was found is fixed.

### 12. These documents

Every part's document as built, `design.md` §16, `CLAUDE.md`, `BACKLOG.md`. Then Greg's word to
merge.

Phases 1 to 3 need nothing from the rest, and 4 to 11 need them in order; 8, 9 and 10 can go in any
order among themselves.

## Ledger

| Phase | Standing |
|---|---|
| 1 | Done 2027-01-01: tests and both builds green, walked by Greg on the Nomad and MINI. Added at the walk, and walked on the Nomad: the pen's hold and its taps do in the Bible what the finger's do, on every device |
| 2 | Done 2027-01-01: tests and both builds green, walked by Greg on the Nomad and MINI |
| 3 | Done 2027-01-01: tests and both builds green, walked by Greg on the Nomad and MINI; Copy and Paste on MINI alone |
| 4 to 12 | Not begun |

**Learned in phase 1**

- The data is 44 MB, not 42: `bsb.bible` 41.3 and `strongs.lexicon` 2.5.
- For phase 2: the file already has the index the list needs, `word_strongs` on the number and the
  verse. It holds only words with English of their own, so a count is of verses where the BSB
  **shows** the word; the Hebrew object marker and many a Greek article are not in it.
- For phase 3: a verse number is told from a word already; `ReaderView.wordAt` is null on one.
- The Nomad ran release builds only. The debug Soil and Bible now sit beside them, with a library of
  their own that has not been set up. Installing it cleared the default home (`building.md`).

**Learned in phase 2**

- "Back comes back" is to the list: a verse opens in a second reader over it, where a search hit turns
  the reader it was asked from.
- A cursor counts every row its statement could give before it gives one, so a cap belongs in the SQL.
- The Greek article takes 0.8 s to open on MINI in a debug build; the widest other word tried, 0.2 s
  on the Nomad.

**Learned in phase 3**

- Chosen by the build and passed at the walk: the mark is a line under the verse, and one tap on an ✕
  on the top bar, there only while verses are picked, clears them.
- 116 titled psalms, and Zechariah 12, never showed a number for verse 1. They do now.
- For phases 5 and 6: `VersePicks.passages(verseRuns(), picked)` is the picks as a reference, empty for none.
- The Nomad's debug Soil has no library, so nothing that asks Soil can be walked there: Copy is refused.
  Phase 4 on needs it set up, and its recovery key written down by Greg.
