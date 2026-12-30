# Publishing Little Wardrobes on F-Droid

How the app gets into the official F-Droid repository (f-droid.org), as researched in December 2026. F-Droid builds every app itself from the public source code, with its own build server. It then publishes either its own build, signed with F-Droid's key, or (with reproducible builds) the developer's own signed APK. This file covers both, and recommends the second: then the app from GitHub, Google Play (if Play uses the same key, `docs/play-store.md`) and F-Droid can update each other.

The rules and the build server change now and then. Check the linked pages when you submit.

## Does the app qualify?

The inclusion policy (<https://f-droid.org/docs/Inclusion_Policy/>) asks for:

- A free licence: GPL-3.0 (`LICENSE`). Yes.
- Built from source with free tools. Yes: Gradle, the Android Gradle plugin, Kotlin.
- Dependencies only from free repositories (Maven Central, Google's Maven) and free themselves. Yes: AndroidX, Media3, CameraX, Coil, Vico, ZXing, kotlinx (`gradle/libs.versions.toml`). There is no Google Play services, no Firebase, no analytics and no crash reporting. F-Droid's scanner checks this again on every build.
- No downloading of code at run time. Yes.
- A unique application ID: `io.github.kebasaa.littlewardrobes`.
- A public repository with release tags, actively maintained. F-Droid normally expects about six months of public development; for a newer app, say why in the merge request.

Anti-features (<https://f-droid.org/docs/Anti-Features/>) are labels F-Droid shows for things users may want to avoid. None should apply, with one point to raise in the merge request (the last one):

- no ads, no tracking;
- no non-free network service: sync is only between the household's own phones on the local network;
- no non-free assets: the WHO's growth tables are GPL-3.0 and its fetal growth charts CC BY 4.0, the median ages of milestones (Ertem et al.) are CC BY 4.0, the CDC's checklist ages are in the public domain, the icons are Material Symbols under Apache 2.0, and the font Fredoka is under the SIL Open Font License 1.1 (`licenses/Fredoka-OFL.txt`);
- **to raise:** the WHO's windows for six motor milestones have no free licence. The app has only the 54 ages as bare numbers, taken without asking the WHO, on the view that single measured facts are not protected by copyright (`app/src/main/assets/reference/milestones/SOURCES.md`, "Decision"). F-Droid may see it differently. The values can be taken out, and the app works without them.

## How F-Droid builds it

F-Droid's build server runs Debian 13 (trixie) with JDK 21. It calls its own `gradlew-fdroid` (<https://gitlab.com/fdroid/gradlew-fdroid>), which downloads the Gradle version the app needs and checks it against a published checksum. It never runs the app's own `gradlew` or `gradle-wrapper.jar`, and its scanner deletes them from the source.

`gradlew-fdroid` finds the Gradle version, in this order:

1. in `gradle/wrapper/gradle-wrapper.properties` (the `distributionUrl` line);
2. from the Android Gradle plugin version in `build.gradle(.kts)`, but only when it is written out as `com.android.tools.build:gradle:X` or `id("com.android.application") version "X"`, not through a version catalogue as here;
3. otherwise the build stops with "No suitable gradle version found". Since May 2026 there is no fallback to the newest Gradle.

No metadata field sets the Gradle version. Gradle 9.9.4 is in F-Droid's checksum log, so it can be used.

## What the repository needs

Three changes to the build, all made (WP-11.7):

1. **The Gradle version for F-Droid.** `gradle/wrapper/gradle-wrapper.properties` has the Gradle version and its checksum (the user agreed on 2026-12-21):

   ```properties
   distributionUrl=https\://services.gradle.org/distributions/gradle-9.9.4-bin.zip
   distributionSha256Sum=b2e9488498a2495d12f499d55c9a16fc48b1961ef051d384e13276e333de9f9b
   ```

   This is not a Gradle wrapper: there is no `gradlew` script and no jar, and the CI and the "never build locally" rule are unaffected. The checksum is the one gradle.org publishes, and it is the same in F-Droid's Gradle transparency log. **A Gradle update changes this file and `gradle-version` in `.github/workflows/android-app.yml` together**, so that F-Droid builds with the same Gradle as the release.

2. **A reproducible release date.** `BuildConfig.RELEASE_DATE` is the day of the built commit, from `SOURCE_DATE_EPOCH`. F-Droid's build server sets it to the commit time, and the CI does the same (`git log -1 --format=%ct`), so both builds have the same date. About shows the date of the release commit; a build without the variable (a local IDE sync) has today's.

3. **No dependency metadata block in the APK.** By default the Android Gradle plugin puts an encrypted "Dependency metadata" block into the APK signature, which F-Droid's scanner rejects. `app/build.gradle.kts` turns it off for the APK and keeps it in the App Bundle for Google Play:

   ```kotlin
   dependenciesInfo {
       includeInApk = false
       includeInBundle = true
   }
   ```

The JDK must be the same on both sides for a byte-identical APK. The CI stays on JDK 17 (decided with the supervisor); trixie has none, so the recipe installs 17 from Debian 12 (bookworm), as several recent F-Droid recipes do.

## Reproducible builds: the developer's own APK

With `Binaries:` and `AllowedAPKSigningKeys:` in the recipe (<https://f-droid.org/docs/Reproducible_Builds/>):

1. F-Droid builds the app from the tagged commit, unsigned. Its build has no signing secrets, so `app/build.gradle.kts` leaves the release build unsigned.
2. It downloads the APK attached to the GitHub Release (`LittleWardrobes-<version>-release.apk`).
3. It copies that APK's signature onto its own build and checks it. If they are identical apart from the signature, it publishes the developer's APK; if not, it skips the version and reports it.

So:

- **Never replace an APK of a published release, and never move a tag.** The workflow's `gh release upload --clobber` is only for a failed run of the same release.
- The release APK must be built from a clean checkout of exactly the tagged commit. The workflow does that. The version-control information the Android Gradle plugin puts into the APK (`META-INF/version-control-info.textproto`) then matches.
- `AllowedAPKSigningKeys` is the SHA-256 of the release certificate, in lower case without colons:

  ```sh
  apksigner verify --print-certs LittleWardrobes-0.9.2-release.apk | grep SHA-256
  ```

  or `keytool -list -v -keystore littlewardrobes-release.jks -alias littlewardrobes` (SHA256 line, colons removed).
- The first time, compare F-Droid's build with the release APK (`diffoscope`, or F-Droid's verification log) and fix what differs. Things that can differ: the baseline profiles that the Compose libraries bring (`assets/dexopt/`), the resource shrinker (`isShrinkResources`), and the revision of the Android 36 platform.
- Sign only through the Gradle signing config, as the workflow does. Re-signing with the `apksigner` command from build-tools 35 or newer adds padding that F-Droid's signature copy cannot handle.

If the builds cannot be made identical, F-Droid can sign its own build instead: leave out `Binaries:` and `AllowedAPKSigningKeys:`. Then F-Droid's app and the GitHub/Play app have different signatures and cannot update each other; F-Droid does not allow switching to the developer's signature later.

## Draft recipe

The file `metadata/io.github.kebasaa.littlewardrobes.yml` in fdroiddata (field reference: <https://f-droid.org/docs/Build_Metadata_Reference/>):

```yaml
Categories:
  - Inventory
  - Health Manager
License: GPL-3.0-only
AuthorName: kebasaa
SourceCode: https://github.com/kebasaa/LittleWardrobes
IssueTracker: https://github.com/kebasaa/LittleWardrobes/issues
Changelog: https://github.com/kebasaa/LittleWardrobes/releases
Donate:
  - https://github.com/sponsors/kebasaa
  - https://buymeacoffee.com/kebasaa
  - https://paypal.me/kebasaa

AutoName: Little Wardrobes

RepoType: git
Repo: https://github.com/kebasaa/LittleWardrobes.git
Binaries: https://github.com/kebasaa/LittleWardrobes/releases/download/v%v/LittleWardrobes-%v-release.apk

Builds:
  - versionName: '0.9.2'
    versionCode: 3
    commit: <the full 40-character commit hash that tag v0.9.2 points to>
    subdir: app
    sudo:
      - echo "deb https://deb.debian.org/debian bookworm main" > /etc/apt/sources.list.d/bookworm.list
      - apt-get update
      - apt-get install -y -t bookworm openjdk-17-jdk-headless
      - update-java-alternatives -s java-1.17.0-openjdk-amd64
    gradle:
      - yes

AllowedAPKSigningKeys: <sha-256 of the release certificate, lower case>

AutoUpdateMode: Version
UpdateCheckMode: Tags ^v[0-9.]+$
CurrentVersion: '0.9.2'
CurrentVersionCode: 3
```

Notes:

- `License`: the README says "GPL v3.0"; the licence headers do not say "or later", so `GPL-3.0-only`. Use `GPL-3.0-or-later` if the user means that.
- Categories must be names from fdroiddata's `config/categories.yml`; check them when submitting.
- The name, summary, description and changelogs come from `fastlane/metadata/android/en-US/`, so the recipe has none.
- Keep the version name in quotes: YAML would read one like `1.0` as a number.
- With `AutoUpdateMode: Version` and `UpdateCheckMode: Tags`, F-Droid adds each new `v…` tag by itself, with the Gradle version of that tag's `gradle-wrapper.properties`.

## What the developer does

Before submitting:

1. Make the repository public on GitHub.
2. Publish the release `v0.9.2` (the workflow attaches the signed APK). Check that the tag points at the commit that was built.
3. Add the store graphics to fastlane (<https://f-droid.org/docs/All_About_Descriptions_Graphics_and_Screenshots/>):
   - `fastlane/metadata/android/en-US/images/icon.png` (512 × 512, from `img/logo.png`);
   - `fastlane/metadata/android/en-US/images/phoneScreenshots/1.png`, `2.png` …;
   - optionally `images/featureGraphic.png` (from `img/banner.png`).
4. One changelog per version: `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, at most 500 characters. The texts that are there are within F-Droid's limits (title 30, summary 80, description 4000 characters).

Submitting (<https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/>):

1. Create a GitLab account and fork <https://gitlab.com/fdroid/fdroiddata> (public, with unprotected branches so that its CI can run).
2. In a branch named `io.github.kebasaa.littlewardrobes`, add the recipe above with the placeholders filled in.
3. Optionally test it locally in F-Droid's container (`registry.gitlab.com/fdroid/fdroidserver:buildserver`):

   ```sh
   fdroid readmeta
   fdroid rewritemeta io.github.kebasaa.littlewardrobes
   fdroid checkupdates --allow-dirty io.github.kebasaa.littlewardrobes
   fdroid lint io.github.kebasaa.littlewardrobes
   fdroid build -v -l io.github.kebasaa.littlewardrobes
   ```

   A local `fdroid build` skips the `sudo` lines: run them by hand in the container first.
4. Commit as "New App: io.github.kebasaa.littlewardrobes", push, and open a merge request titled "New app: Little Wardrobes" with the default template. Tick its checklist: you are the author, fastlane metadata is upstream, reproducible builds are set up. The fork's CI runs lint, the scanner and a build; all must pass.
5. Answer the reviewers. After the merge the app appears in the F-Droid client within about one or two days.

Every later version: raise `versionCode` and `versionName`, add `changelogs/<versionCode>.txt`, publish the release with its signed APK. F-Droid finds the new tag by itself.

## Android developer verification

Google announced that from September 2026 (in a few countries first, more from 2027) it requires a verified developer and a registered package name for apps installed on certified Android phones, also from outside Play (`docs/play-store.md`). F-Droid opposes it. A reproducible build signed with the developer's key is the case most likely to keep working, because the APK is the developer's own. Check the current state on F-Droid's blog before submitting.

## Sources

- F-Droid documentation: Inclusion Policy, Anti-Features, Build Metadata Reference, Reproducible Builds, Submitting Quick Start Guide, All About Descriptions, Graphics and Screenshots (links above).
- `gradlew-fdroid`, `gradlew.py`: <https://gitlab.com/fdroid/gradlew-fdroid/-/blob/main/gradlew.py>.
- fdroidserver (`build.py`, `common.py`, `scanner.py`, `buildserver/`): <https://gitlab.com/fdroid/fdroidserver>.
- A build that failed without the properties file: fdroiddata merge request 53160.
- The JDK 17 lines: recent fdroiddata recipes, e.g. merge request 62307.
- The dependency metadata block: <https://forum.f-droid.org/t/build-fails-with-found-extra-signing-block/29220>.
- The signature padding of apksigner 35: <https://github.com/obfusk/apksigcopier/issues/105>.
