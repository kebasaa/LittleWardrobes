![Little Wardrobes: organise kids' clothing and growth for your family](img/banner.jpg)

# Little Wardrobes

**Clothes, growth and childhood memories for the whole family, kept on your own devices.**

Little Wardrobes is an Android app for parents. It keeps track of the clothes and everyday essentials you have for every child and what you still need, which sizes fit now and which come next, and how each child grows and develops. The pregnancy, measurements, milestones and photos come together in one timeline of their childhood. Your data stays on your own phones: no account, no server, no tracking.

## What it does

- **A wardrobe for each child.** Clothes are organised by size and season, with a count of what you have and what you want: "4/6" means two to go. Pick from an illustrated catalogue of children's clothing, or add, rename and annotate items and categories yourself. Sizes work in EU/Swiss lengths or by age.
- **Everyday essentials.** The same simple lists for bath time, sleep, play, feeding, outings and care.
- **Sizes that keep up.** Record height and weight, and the app estimates when your child will move up a size and what you are still missing for it.
- **Hand-me-downs made easy.** Copy or move a whole size, a season, a category or single items from one child to another, and get a suggestion when a younger sibling is ready for them.
- **The pregnancy.** Keep ultrasound images and the information from the check-ups together, week by week, and get the baby's wardrobe ready before the birth. Afterwards the pregnancy becomes the first chapter of your child's timeline.
- **Growth charts.** Height and weight plotted against the WHO child growth standards, with percentile curves and a photo for each measurement if you like. Before the birth, the values of the ultrasounds are drawn over the WHO fetal growth charts.
- **Milestones.** First smile, first steps, first words and many more, across motor, speech and language, social and cognitive development. See typical age ranges from recognised references, shown as a range of normal variation rather than a deadline.
- **One childhood timeline.** The pregnancy, measurements, milestones, size changes, special events, photos and videos in one chronological story. Add a photo of each child at regular intervals (with an optional reminder) and flip through them to watch them grow.
- **Shared between parents, at home.** Pair your phones once by scanning a QR code. From then on they sync directly with each other over your home Wi-Fi when you tap "Sync now" (or once a day, if you choose), encrypted, including photos and videos. Changes made at the same time are merged, and nothing is lost silently.
- **Your data stays yours.** Export everything, for one child or the whole family, as a documented ZIP: CSV and JSON files, a SQLite database and your original photos and videos. Import it again on a new phone, or to get back a child's profile that you deleted by mistake: the import adds what is missing and keeps what you changed since.

## Privacy by design

- All data is stored on your devices, in a local database and a folder of original media files.
- No account, no server, no internet connection needed.
- Backup to your Google account is optional and off by default. If you turn it on in the app's settings, it includes your records and settings, but not your photos and videos.
- An export is a file that you save where you choose. It is not encrypted, so that other programs can read it: keep it in a safe place.
- No analytics, advertising, tracking or crash reporting.
- Sync happens only between your own paired devices on the same local network, encrypted end to end.
- The QR code is used only to pair devices; it never carries your data.

## A note on health information

Growth percentiles and milestone comparisons are for information only, and pregnancy check-ups are shown exactly as you enter them, without any assessment. Children develop at different paces, and the median is not a target. Little Wardrobes is not a medical device and does not give diagnoses; talk to your doctor, midwife or paediatrician if you have concerns.

## Project status

Little Wardrobes is **in early development** and not usable yet. The full product specification, technical design and build roadmap are in [work_plan.md](work_plan.md).

Built with: Kotlin, Jetpack Compose, Room (SQLite), Android 8.0 or newer.

## Getting the app

The app is built only by GitHub Actions, never on a local PC, and only when a release is published or a build is started by hand. No release is out yet; the first will be version 0.1.

- every published [release](../../releases) has the APK attached under **Assets**;
- a build started by hand (**Actions** → **Android app** → **Run workflow**) offers a debug APK on its page under **Artifacts**.

Installation and release-signing instructions will follow here with the first build.

## Licence

Little Wardrobes is free software, licensed under the [GNU General Public License v3.0](LICENSE).
