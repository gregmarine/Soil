# Biblesprout

The Bible reader: a Sprout app with no items of its own. Its position and recents live in Soil's
app store, over the seam. The text is the Berean Standard Bible (public domain,
https://bereanbible.com), bundled as `src/main/assets/bible/bsb.bible`, with Strong's Hebrew and Greek dictionary (1890, public domain;
Open Scriptures' transcription, markup CC-BY 4.0) beside it as `strongs.lexicon`. Both are SQLite
files built by `tools/bible` and copied once to the app's no-backup storage.
The fonts are Noto Serif (`fonts/FONTS.md`).
