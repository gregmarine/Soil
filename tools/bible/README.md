# The Bible's data

Two builders, Python 3 standard library only, for the two files the Bible app ships in
`biblesprout/src/main/assets/bible/`. They came from Biblesprout by way of Notesprout; these are
the ones Soil is built from.

| File | Built from | Size |
|---|---|---|
| `bsb.bible` | The Berean Standard Bible's USFM and translation tables (bereanbible.com, public domain) | 41 MB |
| `strongs.lexicon` | Strong's Hebrew and Greek dictionaries (1890, public domain; Open Scriptures' transcriptions, markup CC-BY 4.0) | 2.5 MB |

The sources are read from `~/git/Biblesprout/data` and are in no repository; each builder's own
comment names the addresses they come from.

```
python3 -m unittest discover -s tools/bible
python3 tools/bible/build_bible_db.py --out biblesprout/src/main/assets/bible/bsb.bible
python3 tools/bible/build_lexicon_db.py --bible biblesprout/src/main/assets/bible/bsb.bible \
  --out biblesprout/src/main/assets/bible/strongs.lexicon
```

## What a build checks itself

- Every cross-reference lands on a verse the source has, in the book its words name.
- Every verse put together again from its blocks is `verse.text`, word for word: the passage
  view reads the blocks, the search and Copy read the text.
- Every Strong's number the Bible uses has an entry in the dictionary (`--bible`).

## The word layer

One row for each original word that has English of its own: 386,045 of them. Left out are 57,563
words the BSB gives no English (the Hebrew object marker, many a Greek article) and 17 whose
English is not in the text (Deuteronomy 32:43, Habakkuk 3:19 and two more, where the tables
follow another reading). So a list of the verses that use a number is a list of the verses where
the BSB **shows** it. 4,114 words have a form and a parsing and no Strong's number.

Built 2027-01-01: 31,086 verses, 46,360 blocks, 4,854 footnotes, 3,271 cross-references, every
table that was in the file before exactly as it was.
