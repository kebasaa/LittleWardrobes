![Little Wardrobes: organise kids' clothing and growth for your family](img/banner.jpg)

# Little Wardrobes

**Clothes, growth and childhood memories for the whole family, kept on your own devices.**

Little Wardrobes is an Android app for parents. It keeps track of the clothes and everyday essentials you have for every child and what you still need, which sizes fit now and which come next, and how each child grows and develops. The pregnancy, measurements, milestones and photos come together in one timeline of their childhood. Your data stays on your own phones: no account, no server, no tracking.

> [!IMPORTANT]
> **This is beta software.** The 0.9 versions are for testing: things can still go wrong, and things can still change. Make an export regularly (menu **⋮** → **Backup & export** → **Export**) and keep the file in a safe place. Please report problems under [Issues](../../issues).

## What it does

- **A wardrobe for each child.** Clothes are organised by size, with all seasons on one page and what is worn now on top, and a count of what you have and what you want: "4 of 6" means two to go. Pick from an illustrated catalogue of children's clothing, or add, rename and annotate items and categories yourself. Sizes work in EU/Swiss lengths or by age.
- **Shoes.** Shoes in EU sizes with their UK and US equivalents, and the length of the feet to go with them.
- **Everyday essentials.** The same simple lists for bath time, sleep, play, feeding, outings and care.
- **Sizes that keep up.** Record height and weight, and the app estimates when your child will move up a size and what you are still missing for it.
- **Hand-me-downs made easy.** Copy or move a whole size, a season, a category or single items from one child to another, and get a suggestion when a younger sibling is ready for them.
- **The pregnancy.** Keep ultrasound images and the information from the check-ups together, week by week, and get the baby's wardrobe ready before the birth. Afterwards the pregnancy becomes the first chapter of your child's timeline.
- **Growth charts.** Weight by height first (up to 5 years and 120 cm), then height and weight by age, drawn over the WHO child growth standards (up to 5 years) and the WHO growth reference (up to 19 years), with the percentiles as shaded bands and a photo for each measurement if you like. Head circumference and foot length have charts too, as you entered them. For a child born early, the app can use the corrected age. Save the charts and values as a PDF, for example for a visit to the doctor. Before the birth, the values of the ultrasounds are drawn over the WHO fetal growth charts.
- **Milestones.** First smile, first steps, first words and many more, across motor, speech and language, social and cognitive development. For six motor milestones (sitting without support, standing with and without help, crawling, walking with help and alone) the app shows the WHO's window of normal variation. For the others published references give no range, so the app says at most that most children do it by about a certain age, or by when half of the children did. These are never deadlines.
- **One childhood timeline.** The pregnancy, measurements, milestones, size changes, special events, photos and videos in one chronological story. Add a photo of each child at regular intervals (with an optional reminder) and flip through them to watch them grow.
- **Shared between parents, at home.** Pair your phones once by scanning a QR code. From then on they sync directly with each other over your home Wi-Fi when you tap "Sync now" (or once a day, if you choose), encrypted, including photos and videos. Changes made at the same time are merged, and nothing is lost silently. Grandparents or friends can get "viewing only": they see everything and change nothing.
- **Your data stays yours.** Export everything, for one child or the whole family, as a documented ZIP: CSV and JSON files, a SQLite database and your original photos and videos. Import it again on a new phone, or to get back a child's profile that you deleted by mistake: the import adds what is missing and keeps what you changed since.

## Privacy by design

- All data is stored on your devices, in a local database and a folder of original media files.
- No account, no server, no internet connection needed.
- Backup to your Google account is optional and off by default. If you turn it on in the app's settings, it includes your records and settings, but not your photos and videos.
- An export is a file that you save where you choose. It is not encrypted, so that other programs can read it: keep it in a safe place.
- No analytics, advertising, tracking or crash reporting.
- Sync happens only between your own paired devices on the same local network, encrypted end to end. It starts only when you tap "Sync now", right after pairing two phones, or once a day if you turn that on.
- The QR code is used only to pair devices; it never carries your data.

The full [privacy policy](PRIVACY.md) says what is stored, what goes where, and why each permission is needed.

## A note on health information

Growth percentiles and milestone comparisons are for information only, and pregnancy check-ups are shown exactly as you enter them, without any assessment. Children develop at different paces, and the median is not a target. Little Wardrobes is not a medical device and does not diagnose, treat, cure, or prevent any medical condition; talk to your doctor, midwife or paediatrician if you have concerns.

## Project status

Little Wardrobes is **in beta**. The 0.9 versions are pre-releases for testing; 1.0 follows once testing is done.

Built with: Kotlin, Jetpack Compose, Room (SQLite), Android 8.0 or newer.

## Getting the app

The app is built only by GitHub Actions, never on a local PC, and only when a release is published or a build is started by hand. The 0.9 versions are pre-releases for testing; 1.0 follows once they have been tested.

- **Releases.** Every published [release](../../releases) has the APK attached under **Assets** (`LittleWardrobes-<version>-release.apk`). This is the one to use. The App Bundle next to it (`.aab`) is for Google Play only and cannot be installed directly.
- **Test builds.** A build started by hand (**Actions** → **Android app** → **Run workflow**) offers a debug APK (`LittleWardrobes-<version>-debug.apk`) on the run's page under **Artifacts**. You need to be signed in to GitHub to download it. The debug app is called the same but is a separate app (`io.github.kebasaa.littlewardrobes.debug`): it installs next to the release, with its own data.

To install an APK, open it on the phone and allow your browser or file manager to install apps when Android asks. A newer release installs over an older one and keeps all your data, as long as both were signed with the same key. Android 8.0 or newer is needed.

## Release signing

Releases are signed in GitHub Actions with a key kept in the repository's secrets; nothing secret is in the repository. Debug builds use `app/debug.keystore`, which is committed on purpose: it has Android's public debug values (password `android`, alias `androiddebugkey`), so each debug APK installs over the last one.

To set up the release key once:

1. Create a keystore with `keytool` (it comes with every JDK). Use the same password for the store and the key when it asks:

   ```sh
   keytool -genkeypair -v -keystore littlewardrobes-release.jks -alias littlewardrobes -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Encode it as Base64 on one line:

   ```sh
   base64 -w0 littlewardrobes-release.jks > keystore.b64                # Linux
   base64 -i littlewardrobes-release.jks -o keystore.b64                # macOS
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\littlewardrobes-release.jks")) | Set-Content -NoNewline keystore.b64   # Windows PowerShell
   ```

3. Add four repository secrets (**Settings** → **Secrets and variables** → **Actions** → **New repository secret**, or `gh secret set <NAME>`):

   | Secret | Value |
   |---|---|
   | `SIGNING_KEYSTORE_B64` | the content of `keystore.b64` |
   | `SIGNING_STORE_PASSWORD` | the keystore password |
   | `SIGNING_KEY_ALIAS` | the alias, `littlewardrobes` above |
   | `SIGNING_KEY_PASSWORD` | the key password (the same as the keystore password) |

4. Delete `keystore.b64`, and keep `littlewardrobes-release.jks` and its password safe, outside the repository (`*.jks` files are ignored by git). Every later release must be signed with this same key: without it, a new version cannot be installed over the old one, and users would have to uninstall it and lose their data unless they exported it first.

Without these secrets a release is still built, but its APK is not signed: the workflow warns and attaches the debug APK instead.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | Only for the encrypted connections between your household's phones during a sync. The app connects only to addresses on the local network and never to a server. |
| `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | To find the household's phones on the Wi-Fi and to be found by them (Android's network service discovery, multicast DNS), only while a sync is possible: the app is open on a phone that has been paired, or a sync is running. |
| `CAMERA` | To scan the QR code when pairing two phones, and so that the camera can take photos and videos for the app. Asked only when the camera is about to open; the app works without it. |
| `POST_NOTIFICATIONS` | For the reminders you turn on (the next clothing size, the photo of the month) and for the progress and problems of a sync. On Android 13 and newer the app asks for it only when you turn on a reminder. |
| `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `FOREGROUND_SERVICE` | Added by Android's WorkManager library, which runs the reminders and the daily sync at the right time, also after the phone restarts. |
| `<app>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Added by the AndroidX Core library. It is private to the app and keeps other apps from sending it internal messages. |

The app asks for no storage or photo permission: photos and videos are chosen with Android's photo picker, and exports and imports go through Android's file dialog, to the place you choose.

## Sources of the growth and milestone data

The reference data comes from the publications below. Names, descriptions and texts in the app are our own, and none of these organisations or authors has endorsed this app. The full details, licence decisions and checks are in the `SOURCES.md` files under [`app/src/main/assets/reference/`](app/src/main/assets/reference).

- **Growth of children.** WHO Child Growth Standards (birth to 5 years: length or height and weight by age, weight by length or height) and WHO growth reference (5 to 19 years), taken unchanged from the WHO's R packages [anthro](https://github.com/WorldHealthOrganization/anthro) and [anthroplus](https://github.com/WorldHealthOrganization/anthroplus), © World Health Organization, GNU General Public License version 3.
  - WHO Multicentre Growth Reference Study Group (2006). *WHO Child Growth Standards: Length/height-for-age, weight-for-age, weight-for-length, weight-for-height and body mass index-for-age: Methods and development.* Geneva: World Health Organization.
  - de Onis M, Onyango AW, Borghi E, Siyam A, Nishida C, Siekmann J (2007). Development of a WHO growth reference for school-aged children and adolescents. *Bulletin of the World Health Organization* 85:660–667.
- **Growth before birth.** Kiserud T, Piaggio G, Carroli G, et al. (2017). The World Health Organization Fetal Growth Charts: A Multinational Longitudinal Study of Ultrasound Biometric Measurements and Estimated Fetal Weight. *PLoS Medicine* 14(1): e1002220. <https://doi.org/10.1371/journal.pmed.1002220>. Licence [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/); five of its tables were put into one file, no number was changed. The pregnancy's values are drawn over these curves but never assessed.
- **Milestones: windows of normal variation** for six motor milestones (sitting without support, standing with assistance, hands-and-knees crawling, walking with assistance, standing alone, walking alone), the 1st to 99th percentile of 816 children in five countries. WHO Multicentre Growth Reference Study Group (2006). WHO Motor Development Study: Windows of achievement for six gross motor development milestones. *Acta Paediatrica Supplement* 450:86–95. Only the ages are used; no text, table or figure.
- **Milestones: "most children by about …"**, the age of the checklist by which at least 75 % of children do it. Milestone checklists of "Learn the Signs. Act Early.", developed by the US Centers for Disease Control and Prevention (CDC) and available free of charge at [cdc.gov/act-early](https://www.cdc.gov/act-early/milestones/index.html). Using this material does not mean that the CDC, the US Department of Health and Human Services or the US Government endorses this app. The checklists are not standards and not meant for diagnosis.
- **Milestones: "half of the children by about …"** (median ages) for 19 milestones. Ertem IO, Krishnamurthy V, Mulaudzi MC, et al. (2018). Similarities and differences in child development from birth to age 3 years by sex and across four countries: a cross-sectional, observational study. *Lancet Global Health* 6(3): e279–e291. <https://doi.org/10.1016/S2214-109X(18)30003-2>. © The Authors, licence [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/); the app shows a selection of the medians for all children.

Other credits: the font of names and headings is [Fredoka](https://github.com/google/fonts/tree/main/ofl/fredoka), © 2016 The Fredoka Project Authors (SIL Open Font License 1.1, [text](licenses/Fredoka-OFL.txt)); icons are [Material Symbols](https://github.com/google/material-design-icons) by Google (Apache License 2.0). The app is built with Kotlin, Android Jetpack (AndroidX), Coil, Vico, Media3 and ZXing, all under the Apache License 2.0.

## Support the project

Little Wardrobes is free, has no ads, and is complete for everyone. If you like it and want to help it along, you can make a donation. Donations are voluntary and unlock nothing.

[![Donate with GitHub Sponsors](https://img.shields.io/badge/GitHub_Sponsors-donate-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/kebasaa)
[![Donate with Buy Me a Coffee](https://img.shields.io/badge/Buy_Me_a_Coffee-donate-FFDD00?style=for-the-badge&logo=buymeacoffee&logoColor=black)](https://buymeacoffee.com/kebasaa)
[![Donate with PayPal](https://img.shields.io/badge/PayPal-donate-003087?style=for-the-badge&logo=paypal&logoColor=white)](https://paypal.me/kebasaa)

## Licence

Little Wardrobes is free software, licensed under the [GNU General Public License v3.0](LICENSE).
