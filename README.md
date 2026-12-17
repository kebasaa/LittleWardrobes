![Little Wardrobes: organise kids' clothing and growth for your family](img/banner.jpg)

# Little Wardrobes

**Clothes, growth and childhood memories for the whole family, kept on your own devices.**

Little Wardrobes is an Android app for parents. It keeps track of every child's clothes, which sizes fit now and which will be needed next, and how each child grows and develops. Measurements, milestones and photos come together in one timeline of their childhood. Everything stays on your phones: no account, no cloud, no tracking.

## What it does

- **A wardrobe for each child.** Add clothes in a few taps, with an optional photo of each item, size, category, condition, brand and notes. Filter and sort by size, category or condition. Use the built-in categories or create your own.
- **Sizes that keep up.** Record height and weight, and the app estimates when your child will move up a size. It tells you what to put away, what to bring out of storage, and where you are short of clothes in the next size.
- **Hand-me-downs made easy.** Store outgrown clothes in named boxes and get suggestions when a younger sibling is ready for them. Every item keeps its history, from first owner to last.
- **Growth charts.** Height and weight plotted against the WHO child growth standards, with percentile curves and a photo for each measurement if you like.
- **Milestones.** First smile, first steps, first words and many more, across motor, speech and language, social and cognitive development. See typical age ranges from recognised references, shown as a range of normal variation rather than a deadline.
- **One childhood timeline.** Measurements, milestones, size changes, special events, photos and videos in one chronological story. Add a photo of each child at regular intervals (with an optional reminder) and flip through them to watch them grow.
- **Shared between parents, at home.** Pair your phones once by scanning a QR code. From then on they sync directly with each other over your home Wi-Fi, encrypted, including photos and videos. Changes made at the same time are merged, and nothing is lost silently.
- **Your data stays yours.** Export everything, for one child or the whole family, as a documented ZIP: CSV and JSON files, a SQLite database and your original photos and videos. Import it again on a new phone.

## Privacy by design

- All data lives on your devices, in a local database and a folder of original media files.
- No account, no server, no cloud, no internet connection needed.
- No analytics, advertising, tracking or crash reporting.
- Sync happens only between your own paired devices on the same local network, encrypted end to end.
- The QR code is used only to pair devices; it never carries your data.

## A note on health information

Growth percentiles and milestone comparisons are for information only. Children develop at different paces, and the median is not a target. Little Wardrobes is not a medical device and does not give diagnoses; talk to your paediatrician if you have concerns.

## Project status

Little Wardrobes is **in planning**. The full product specification, technical design and build roadmap are in [work_plan.md](work_plan.md).

Planned stack: Kotlin, Jetpack Compose, Room (SQLite), Android 8.0 or newer.

## Getting the app

The app is built only by GitHub Actions, never on a local PC, and only when a release is published or a build is started by hand. No release is out yet; the first will be version 0.1.

- every published [release](../../releases) has the APK attached under **Assets**;
- a build started by hand (**Actions** → **Android app** → **Run workflow**) offers a debug APK on its page under **Artifacts**.

Installation and release-signing instructions will follow here with the first build.

## Licence

Little Wardrobes is free software, licensed under the [GNU General Public License v3.0](LICENSE).
