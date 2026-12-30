# Publishing Little Wardrobes on Google Play

What the Play Console asks for, with the answers that are true for this app (version 0.9.2, December 2026), and the steps only the developer can take. The answers follow the code; if the app changes (a new permission, a library that talks to the network), check them again. Google changes its forms now and then: what the Console shows wins over this file.

## What the build gives you

A published GitHub Release runs `.github/workflows/android-app.yml`, which builds and attaches:

- `LittleWardrobes-<version>-release.apk`: for GitHub and for installing by hand;
- `LittleWardrobes-<version>-release.aab`: the App Bundle that Google Play wants.

Both are signed with the release key from the repository secrets (README, "Release signing"). Without those secrets neither is signed and the bundle is not attached.

The `versionCode` in `app/build.gradle.kts` must go up with every upload to Play: Play refuses a bundle whose `versionCode` it has seen before, also in a test track.

## Signing: one key for every channel

Play re-signs every app it delivers with its "app signing key" (Play App Signing, required for new apps). You sign the bundle you upload with an "upload key".

Recommended: **give Google the existing release key as the app signing key** (Google makes a key of its own by default. Change that before the first upload: "Your steps", step 3). Then the app from Play, from GitHub and from F-Droid (if F-Droid publishes the developer's own signed APK, `docs/f-droid.md`) all have the same signature. A phone can update from any of them without losing data.

The workflow signs the bundle with that same key, so it is also the upload key. Google allows this but advises a separate upload key: if the release key ever leaked, someone could upload a bundle in your name, and you could no longer change the key that phones trust. A separate upload key can be reset by Google support if it is lost; the app signing key cannot. If you want a separate upload key later:

1. Create it with `keytool`, as for the release key.
2. In the Play Console, on the page of step 3 below, under "Upload key certificate": "Request upload key reset".
3. Change the workflow so that it signs the bundle with it (new secrets; the APK stays signed with the release key).

If you let Google create the app signing key instead, the app from Play has a different signature from the GitHub and F-Droid APKs: a phone then has to uninstall one to install the other, and loses its data unless it exported it first.

## Your steps

1. **Developer account.** Create a Google Play developer account at <https://play.google.com/console/signup> (one-time fee, USD 25). Choose a personal account. Google verifies your identity and, for a personal account, may ask to verify a phone number and address. The store shows the developer name, **and also your legal name, your country and the developer email**; this cannot be turned off. Google asks for an organisation account for "health apps, such as medical apps". Whether it counts this app as one because of the pregnancy record is not known before the review ("Health apps declaration" below).
2. **Create the app.** Name "Little Wardrobes", package name `io.github.kebasaa.littlewardrobes` (can never be changed), default language English (United States), app, free, and a contact email address for users. Accept the declarations: Developer Program Policies, US export laws, Play App Signing. Free apps can never be made paid later. Decided by the user on 2026-12-23: the app is free, with voluntary donations that unlock nothing.

   The app has a page "Support this app" in the overflow menu and behind a button in About, in every version, also the one from Play. Its three buttons open GitHub Sponsors, Buy Me a Coffee and PayPal in the browser. The app never asks for a donation by itself. The user decided this on Google's community guidance that donations may bypass Play's billing if they unlock nothing. Google's own pages, read on 2026-12-30, do not mention donations to the developer of an app:

   - The [Payments policy](https://support.google.com/googleplay/android-developer/answer/9858738) forbids buttons and links in an app that lead to another payment method. Its exceptions include peer-to-peer payments and tax-exempt donations, which donations to a private developer normally are not.
   - The [FAQ](https://support.google.com/googleplay/android-developer/answer/10281818) counts a tip from a user to a creator as a peer-to-peer payment if it unlocks nothing and 100 % of it goes to the creator. It does not say whether an app's developer is such a creator, or whether the fee of a payment service counts against the 100 %.

   So Google may object. Then take out the line `SUPPORT` in `OverflowDestination` (`ui/navigation/Destinations.kt`) and the button in About (`ui/about/AboutScreen.kt`), with their checks in `SupportScreenTest` and `AppShellTest`; nothing else depends on them. The links on GitHub and F-Droid can stay. The store texts never mention donations.
3. **Play App Signing.** Before the first upload: Protected with Play → Play Store distribution → "Go to Play app signing & Protected with Play" → Play Store protection → "Manage Play app signing" → "Change key" → "Provide a copy of your app signing key", then follow the instructions there. Google allows this only until a release reaches open testing or production, and it is best done first: a bundle uploaded before the change cannot be used any more, and testers who have installed it must uninstall it. If the page is not there before the first upload, the draft of the first release has the same choice under "App integrity" → "Change app signing key".
4. **Fill in "App content"** (Monitor and improve → Policy and programs → App content). Answers below.
5. **Store listing** (Grow users → Store presence → Main store listing). From `fastlane/metadata/android/en-US/`:
   - title (`title.txt`, at most 30 characters);
   - short description (`short_description.txt`, at most 80);
   - full description (`full_description.txt`, at most 4000).

   Images:
   - the icon, 512 × 512 PNG with alpha, at most 1 MB: `images/icon.png`, the card of `img/logo.png` filled to a square (Play rounds the corners);
   - the feature graphic, 1024 × 500 PNG without alpha: `images/featureGraphic.png`, made from the same drawing;
   - 2 to 8 phone screenshots, better at least 4 with 1080 pixels or more on the short side: PNG or JPEG without alpha, upright, the long side at most 2.3 times the short one. They show an **invented** child and no photos of real people. They are in `images/phoneScreenshots/`, which F-Droid reads too: `1.png` to `6.png`, to be uploaded in this order (children, wardrobe, growth, timeline, milestones, essentials). For new ones, cut off the status bar and the navigation bar.

   Category: Parenting. Contact email (Store settings → Contact details): required, shown publicly. Privacy policy URL: `https://github.com/kebasaa/LittleWardrobes/blob/main/PRIVACY.md`.
6. **Internal testing first.** Test and release → Testing → Internal testing. On the tab "Testers", create an email list with yourself and the other parent (at most 100 people) and copy the link. Then "Create new release", upload the `.aab` from the GitHub Release, and install through the link. This works before the app is fully set up; the link can take a few hours. Check that it installs over an older GitHub APK if you used the same key.
7. **Closed testing** (Test and release → Testing → Closed testing). A personal developer account created after 13 November 2023 must run a closed test with at least 12 testers who stay opted in for 14 days in a row before it can apply for production access. **Who is in the internal test cannot be in the closed one**, so its testers do not count: take them out of the internal list first. Check the numbers in the Console (Dashboard → "Apply for production"); they have changed before.
8. **Production.** Apply for production access (Google asks a few questions about the test), then create a production release with the same bundle or a newer one. A first review can take several days.

Every later version: raise `versionCode` and `versionName`, publish the GitHub Release, upload its `.aab` to a track, add release notes (the fastlane changelog `changelogs/<versionCode>.txt` has them).

## App content: the answers

### Privacy policy

`https://github.com/kebasaa/LittleWardrobes/blob/main/PRIVACY.md`

### Ads

No, the app contains no ads.

### App access

All functionality is available without special access: no login. You may add that a second phone is needed to try sync.

### Target audience and content

- Target age group: **18 and over** only. The app is for parents; children do not use it. Choosing an under-13 group would bring in the Families policy, which does not fit.
- "Could your store listing unintentionally appeal to children?": No. The illustrations are of clothes, and the text addresses parents.

### Content rating (IARC questionnaire)

- Category: "All other app types" (or the closest one the questionnaire offers for a utility/reference app).
- Violence, sexuality, language, controlled substances, gambling: none.
- "Does the app allow users to interact or exchange content?": **No.** Sync is only between the household's own phones paired by QR code; there is no contact with other users.
- "Does the app share the user's current physical location with other users?": No.
- "Does the app allow users to purchase digital goods?": No.
- Expected result: the lowest rating (e.g. Everyone, PEGI 3, USK 0).

### Data safety

Google counts data as **collected** when it is sent off the device, and as **shared** when it goes to a third party. It makes exceptions:

- data processed only on the device is neither;
- data sent with end-to-end encryption so that only sender and recipient can read it, and no one in between (not even the developer), is not collected;
- a transfer the user starts and expects (such as saving an export where they choose) is not sharing.

Source: Google's help page "Provide information for Google Play's Data safety section", <https://support.google.com/googleplay/android-developer/answer/10787469>.

For this app:

- Everything is stored on the device.
- The household sync goes directly between the user's own phones, over TLS with keys pinned through the QR code. No server and no developer is in between, so it is end-to-end encrypted in Google's sense.
- An export goes only where the user saves or shares it.
- Android's own backup is a system service, off by default in this app (an opt-in in Settings) and handled by Google's backup, not by code of the app.
- No library in the app sends anything: no analytics, no crash reporting, no ads, no Firebase, no Google Play services (`gradle/libs.versions.toml`).

So the answers are:

- "Does your app collect or share any of the required user data types?": **No.**
- "Is all of the user data collected by your app encrypted in transit?": not asked once the answer above is No; if it is, **Yes** (sync is TLS 1.3, or 1.2 on Android 8 and 9).
- "Do you provide a way for users to request that their data is deleted?": **No account and nothing collected.** If the form insists, the answer is that all data is on the device and is deleted with "Remove child" or by uninstalling.
- The store then shows "No data collected" and "No data shared with third parties".

Re-check this if Google's FAQ changes its view of Android backup. In that case declare the backed-up types (personal info: name; health and fitness: health info; photos and videos are not in it) as collected, optional, for "App functionality", not shared.

### Health apps declaration

Every app has to fill it in (App content → Health apps), also for a closed test. The app records growth measurements, milestones and pregnancy check-ups that the parents enter. Google's list has neither the growth of children nor a pregnancy record, so the closest entries are:

- Health and fitness → **Activity and Fitness**, which includes tracking weight: for the growth charts;
- Medical → **Reproductive and Sexual Health**: for the pregnancy record. It is listed under "Medical", but it is the truthful answer. "Period Tracking" does not fit: the app tracks no cycle and predicts nothing about one.

Not "Medical Device Apps" (only for regulated ones), and not "Clinical Decision Support": the app assesses nothing. The app says that its comparisons are "not a medical assessment" and that it "gives no medical advice". Google also wants the sentence "not a medical device and does not diagnose, treat, cure, or prevent any medical condition" in the description of a health app, and `full_description.txt` has it. The app uses no Health Connect data.

If Google then asks for an organisation account, there are three ways: get one, leave the pregnancy part out of the Play version, or stay with GitHub and F-Droid.

### Government, financial, news

Not a government app, no financial features, not a news app.

### Permissions

The manifest (`app/src/main/AndroidManifest.xml`) has only permissions that need no declaration form:

| Permission | Use | Declaration |
|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | Sync and finding the household's phones on the local network (mDNS) | none |
| `CAMERA` | Scanning the pairing QR code; Android also asks for it before the system camera takes a photo or video for the app | none (it is asked at run time, with an explanation in the app) |
| `POST_NOTIFICATIONS` | Reminders the user turns on, and the notice after a daily sync | none |

The app uses the Android photo picker and the Storage Access Framework, so it needs no `READ_MEDIA_IMAGES`/`READ_MEDIA_VIDEO` and no photo and video permissions declaration. It has no location permission, no foreground service of its own, no exact alarms, no accessibility service and no `QUERY_ALL_PACKAGES`.

The WorkManager library adds `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK` and `FOREGROUND_SERVICE` to the merged manifest, for the reminders and the daily sync. The app never starts a foreground service, so it declares no type of one. If the Console asks about foreground services all the same, look at the merged manifest of the uploaded bundle first (App bundle explorer > Permissions).

## Android developer verification

Google announced in August 2025 that apps installed on certified Android phones, also from outside Play, must come from a developer whose identity Google has verified and whose package name is registered, starting in a few countries in September 2026 and more in 2027. A Play developer account covers the apps it publishes on Play. Whether the same registration also covers the GitHub APK and the F-Droid build of `io.github.kebasaa.littlewardrobes` depends on the rules at the time. Check Google's page on Android developer verification (<https://developer.android.com/developer-verification>) when you create the account, and register the package name there too if it asks for it.
