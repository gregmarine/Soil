# Handoff: Sketch on the Penstar Mini

> **Done, 2026-12-31.** Greg chose way C, for all three pens, and walked it (tests 14 to 23); it is merged. What was
> built is in `docs/sketchsprout.md`, "On the Penstar eNote Mini". The rest of this file is a record; never
> resume from it.

Written 2026-12-31 for a fresh session. Everything before Sketch is built, walked green by Greg and
pushed. Sketch is the last app and nothing of it is started. This is a record and a starting
point, not a granted plan: what is marked **proposed** or **not measured** is exactly that.

## Where things stand

| | |
|---|---|
| Soil | `~/git/Soil`, branch `penstar`, pushed, **not merged**. Last code commit `4155bc7` |
| g-paper | `~/git/g-paper`, branch `penstar`, pushed, **not merged**, at `2228ef2`, version `0.1.71-penstar.1` in mavenLocal |
| Tests | 2,322 debug unit tests in Soil, 0 failed |
| On MINI | debug apps: Soil, Note, Calendar, Bible, Document and the extensions, plus g-paper's demo and probe. **Not Sketch** |

Nothing merges to `main` in either repository until Greg is happy with it.

**Installing Sketch on MINI has not been approved.** It was asked twice; Greg answered with other
work, then with this handoff. Get a plain yes before the first `adb install` of Sketch. The auto
mode check blocks installs to MINI that Greg has not asked for; do not work around it.

## Read first

1. This file, then `docs/sketchsprout.md` (the app, its decisions and traps).
2. `~/git/g-paper/probe-penstar/README.md`: everything measured on MINI. `~/git/g-paper/PLAN.md`, last section.
3. `gpaper-penstar/.../PenstarPaperView.kt`, its class comment above all.
4. Memory: `project_penstar_engine.md`, `project_mini_support_probe.md`, `project_mini_buttons_decisions.md`,
   `project_sketchsprout_effort.md`, `feedback_device_tests_one_at_a_time.md`.

## The device

MINI is Greg's Penstar eNote Mini: serial `9619626100000084`, HANVON `N10mini`, Android 14,
1404 × 1872, about 301 dpi. The page and its pitch match the Nomad's, so
`SketchPalette.PPI = 300` holds.

- **No finger touch, by design**, though it reports a touchscreen. `FingerTouch.absent` goes by name.
- **No hover.** Everything the pen service needs must be told before the pen lands.
- Pressure 1,024 levels, about 250 points a second, **tilt always 0**. One pointer.
- The stylus has a side button (state 32) and an eraser end (its own tool type). Neither inks; g-paper's
  base erases with both.
- Five buttons: 1 previous page (`VOLUME_UP`), 2 next page (`VOLUME_DOWN`), 3 Back, 4 toolbars (531),
  5 Contents (529). Greg set 4 and 5 in MINI's own settings.
- Greys need refresh mode 7. **Greg sets the refresh mode per app himself; our code never sets the mode
  or the contrast.** A newly installed app starts in mode 13, where dark greys turn black. So after
  Sketch's first install, ask Greg to set it as he did the others, before judging any shade.

### Never do this

The live-ink service (`hvpen`) runs inside Android's `system_server` and checks nothing it is sent.
**`setPen(4)` crashed the whole of Android.** Send only pens 1, 2, 6, 15, 20, 22; statuses 0, 1, 4;
colours 1 to 4; widths 3 to 80 on pen 15. Never sweep numbers. A value outside these needs a
reason, Greg's agreement and a single careful try in `probe-penstar`.

## How the Penstar engine works today

**Ink under:** the service draws the live line; at the lift it hands back its own points (2 to 22 ms
later), the same stroke is drawn in the window beneath, and the service's ink stays standing. So
nothing on the glass changes. The lift is held back up to 60 ms for those points. The standing
ink is dropped only when the page under it changes, after the frame that shows the change.

- Only `StrokeStyle.PEN` goes through the service (pen 15, widths 3 to 80, rounded to a whole pixel).
  **Every other style is drawn live in the window: exact, but it lags.**
- Greys are previewed by the service's two dot patterns (`LiveInk`); the true grey shows 0.7 s after
  the hand pauses. Greg is happy with that.
- The lassoes' loop is the service's dashed line. Sketch has no lasso.
- Releasing an area costs half a second: move it, and keep it claimed but switched off while the page
  is blocked. One hole per area; it goes round all floating chrome.
- Service calls go on a background queue, never the main thread.

## What Sketch is made of

`SketchActivity` (about 1,900 lines) is a `PaperScreenActivity` over g-paper's **RASTER** page mode: three
page-sized pictures, graphite, ink and marker, with strokes baked in at the lift.

| Tool | Engine style | Sizes in px | On MINI today, from the code |
|---|---|---|---|
| Pencil | `PENCIL`: grain, pressure darkens | 1, 2, 4, 59.1 | window only, laggy |
| Gel pen | `PEN`: even line | 1.2, 4.5, 5.9, 8.3, 11.8 | service, except 1.2 (under 3): window |
| Marker | `MARKER`: 45 % translucent, flat ends | 11.8, 35.4, 59.1, 118.1, 236.2 | window only; the last two are past the service's 80 |
| Eraser | rubs graphite only, 12 px | | base code, untested here |
| Smudge | `Tool.SMUDGE`, 24 px | | base code, untested here |

Sixteen shades each. Pencil default `#505050` at 1 px; pen black at 0.5 mm; marker black at 3 mm.
**The raster page has never run on `PenstarPaperView`.** The engine overrides the raster calls only
to let a held lift through first. The demo has a raster mode, so the engine can be tried there
without Sketch.

## Proposed order

### 1. Get Sketch running, with the pens as they fall

- `SketchsproutApp.onCreate`: `PaperEngines.register()` in place of `RattaEngine.register()`; correct the
  comment in `PaperEngines` that says Sketch keeps Supernote's alone.
- `touchlessEntries = TouchlessTools.install(...)` before `initChrome`, as `NotebookActivity.kt:413` does:
  the seedling, Undo, Redo and the page menu. The hidden toolbar's column takes them by itself.
- `override fun onPageButton(forward)`, as `NotebookActivity.kt:607`. Next past the last page makes a page, as the
  swipe does.
- The page menu needs **Insert page before / after** where there is no finger
  (`NotebookActivity.kt:1504`, Greg's decision).
- Check that the longer top bar fits: about eleven buttons of 99 px on 1404.
- Already in place: `menuShowing()` counts the shade and guides panels, `blockAll` uses `pageBlocked`, the
  shared hidden-toolbar flag, the corner mark, no status bar. Button 5 has no Contents to open here.
- Finger-only things: the finger rub (the Smudge tool stands for it), long-press for the page sheet
  (the page menu button), double-tap for the toolbars (button 4), swipes and undo gestures (buttons).
  On a page opened from a link, Back already leaves as the swipe up does.
- Walk: open, draw with each pen, turn pages, undo and redo, erase, smudge, guides, paper, copy and
  paste, export, sleep and wake, leave and return. Watch saving: a raster is copied on the main thread.

### 2. The live line for the pencil and the marker

The hard part. The three ways, none decided:

- **A. The window draws it** (what happens today). Exact and simple, but it lags. How much on a raster
  page is not measured; it may do for the wide marker sizes.
- **B. The service previews, the page shows the real mark at a pause**, as greys do now. Pen 1 looks like a
  pencil and darkens with pressure; pen 15 with a dot pattern is close to a light marker. No lag, but the
  line changes look at the pause, and a grain cannot match the service's own. Not measured: widths under 3
  (the pencil's default is 1), and pens 1 and 6 with our drawing beneath.
- **C. We paint the panel's ink layer ourselves** (`/dev/ebc`, requests 0x7006 and 0x7007), as the Supernote
  engine paints its panel with the very pixels that bake. This could match exactly. The probe showed
  one solid square works and stays while the service inks beside it. Not measured: speed at 250
  points a second, whether the two share that layer safely in one stroke, how greys must be dithered. The
  requests differ from Supernote's, so `gpaper-ratta`'s `EbcPanel` cannot be reused as it is; the grain
  and dither code in `gpaper-core` and its live-layer method can be followed.

Proposed: see A in the app first; then try B for the pencil in the demo and let Greg judge the change at
the pause; probe C if B is not good enough. Ask Greg before choosing.

### 3. Tune, then finish

Eraser and smudge by feel, the shades in mode 7, every size. Then the documents: `sketchsprout.md`, `shell.md`
(it says the sketchbook has no quick menu yet), `design.md`, `building.md`, `CLAUDE.md`, g-paper's `PLAN.md`; and this
file's record. The merge and the version numbers are Greg's to call.

## What the other apps settled (do not reopen)

- A single pen tap opens a link or a sticky note; the pen held half a second opens a calendar day.
- Under an open menu the page takes no ink, and the contact that closes a menu does nothing else until
  it lifts (no-touch devices). It replaced two earlier rules; older notes may say otherwise.
- Hidden toolbars leave a tiny quarter circle in the corner; a tap opens the **column**, never the full
  bars. One hidden state for every app, Document and Bible included.
- The seedling opens the quick menu on every device that is not a Supernote; no floating button over
  other apps. A Supernote keeps its side menu.
- No status bar anywhere: `Immersive.everywhere` per app, `Dialogs.style` for dialogs, `Immersive.hideBars` in any new
  full-window `Dialog`.
- Copy page takes the page on the screen; Copy full day takes both halves. Sketch's Paste ink still takes
  only the first page of a copied day: left as it is, not asked for.
- `:paper` never depends on `:seam`. A button that does nothing is absent, never greyed.

## Building and trying

Soil:

```bash
export ANDROID_HOME=~/development/android-sdk && ./gradlew testDebugUnitTest assembleDebug --continue -q --parallel
```

After a g-paper change: raise `GPAPER_VERSION` in its `gradle.properties` (`0.1.71-penstar.2`), publish, then the three
pins in Soil's `paper/build.gradle.kts`:

```bash
cd ~/git/g-paper && ANDROID_HOME=~/development/android-sdk ./gradlew publishToMavenLocal
```

- After a reinstall open the Garden first, wait about six seconds, then the app. Never `am force-stop` Soil.
- `adb shell input tap x y` presses buttons. `adb shell input stylus tap|swipe` **writes real ink**. The pen service reads
  the pen itself, so an injected stroke never shows its live line: only Greg's hand tests that.
- Toolbars may already be hidden: take a screenshot before pressing 531.
- Sketch's debug doors: `am broadcast -a com.symmetricalpalmtree.soil.sketchsprout.dev.SKETCH_FILL` bakes test strokes with the armed
  pen, `...SKETCH_DUMP` writes the page as a PNG to `files/dump/`. They only work while Sketch is in front.
- Do not draw in Greg's own items. Use a test sketchbook, and tell Greg it is there.
- Pen log: `adb logcat -s GPaperPenstar:I`.

## Working with Greg

- **One device test per message:** set the device up first, say exactly what to do and what to report as
  A, B, C, D, then wait. Tests are numbered; the buttons walk ended at 13, all green.
- Explain first, then ask, one question at a time. Decisions are Greg's; mark the rest as proposed.
- Commit and push together. Personal details never go to outside services.
