# Little Wardrobes export

This ZIP file was written by the Android app Little Wardrobes. Everything in it is in open formats, so it can be
read without the app.

- **What it holds:** {scope}
- **Written:** {time} (UTC)
- **App version:** {app}, database version {schema}

**The file is not encrypted.** It holds personal data and photos of a family. Keep it where only the family can
open it.

## What is where

| Path | What it is |
|---|---|
| `manifest.json` | What this export holds: version, scope, tables, every file with its size and SHA-256 checksum, and which photo or video belongs to which record. |
| `SCHEMA.md` | Every table and column, explained. |
| `data/json/<table>.json` | One file for each table: a list with an object for each row. |
| `data/csv/<table>.csv` | The same tables for a spreadsheet: UTF-8, separated by commas (RFC 4180). |
| `data/littlewardrobes.sqlite` | The same tables as a SQLite database. |
| `data/settings.json` | Which reminders are on or off on this phone. Only in the export of the household. |
| `media/<year>/<checksum>.<type>` | The original photos and videos, unchanged. The year is the one in which a file was added to the app. |

JSON, CSV and SQLite hold the same data. Use the one that suits you.

## Good to know

- **Entries that were removed in the app are still in the tables**, with a time in the column `deletedAt`. The app
  needs them to merge this file with the data on another phone. Leave them out if you only want what the app
  shows. A child or pregnancy that was deleted for good is not in the file.
- Photos and videos that were not on this phone are listed in `manifest.json` under `missingMedia`. Those whose
  file had changed on the phone have `isDamaged`.
- The export of one child holds nothing that belongs to other children. Two things can still point to them: the
  history of copied and moved clothes has the ID of the other child, with the names of the clothes, and the
  entries of a pregnancy are shared by twins, while the measured values are only those of this child.
- In the export of one child or pregnancy, a photo or video that only removed entries show is left out. Its line in
  `MediaLink` is still there.
- In a spreadsheet, choose UTF-8 when you open a CSV file, or accents may look wrong.
- What is not in any export: the settings for the look of the app, and what the phones need to connect with each other.
  The export of the household lists its phones in the table `Device`, with their names and public fingerprints. The app
  never writes a key or password into an export.
- The app can import this file again, on this phone or another one. It only takes it as it is: after any change to a
  file in it, the checksums do not fit any more.
- `manifest.json` is written last. A ZIP file without it is not complete.
