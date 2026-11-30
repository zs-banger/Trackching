# Trackching

A personal finance tracker. It prioritizes tracking cash flow and gives reports on your spending, income, accounts,
credit and IOUs by the day and by event. This will be available as a mobile application for Android.
A web app version is planned to be developed in the future for iPhones.

## Install

1. On your Android phone, open the [latest release](https://github.com/zs-banger/Trackching/releases/latest).
2. Under **Assets**, tap `trackching-<version>.apk` to download it, then open it.
3. Android asks once to allow installs from your browser or Files app. Allow it, then tap **Install**.

**Updates:** from 1.1.0, Home shows an UPDATE box when a new version is out. Tap **Download** and Android asks you to install it. It keeps your data.
The first time, Android asks you to allow Trackching to install apps. You can also download and open the new release's APK the same way as above.
To be told about new versions, add `https://github.com/zs-banger/Trackching` to [Obtainium](https://github.com/ImranR98/Obtainium).

**Going online:** Trackching goes online only to check GitHub for a new version, once a day. It sends nothing from the app:
no account, no device ID, none of your data. GitHub sees your IP address, like any website you open.
To keep the app fully offline, turn off **Settings › About › Check for updates**.

What's in each version: [CHANGELOG.md](CHANGELOG.md).

## About this project
Trackching is among a line of side projects of mine which I built with the purpose of project-based learning.

### Learning Objective
Learn software development workflow, specifically Android mobile app development.

### Methodology
Simulate a small team project, with planned stories, PR reviews and CI, where I act as an intern, client, and UI/UX designer at the same time with Claude acting as the project manager, designer, and developer.

## Project layout

| Folder | What lives there |
| --- | --- |
| `shared/` | Everything both apps share: screens (Compose Multiplatform), data and money logic. |
| `androidApp/` | The small Android shell: starts the app and shows the shared `AppShell()` screen. |
| `.github/workflows/` | CI builds the app and runs all tests on every push and pull request. Release publishes a tagged version. |

Built with Kotlin Multiplatform, Compose Multiplatform and SQLDelight.

## Three apps on one phone

| App | Application ID | Use it for | Install it with |
| --- | --- | --- | --- |
| **Trackching** | `app.trackching` | Your real money. Updates keep your data. | `./gradlew :androidApp:installRelease` on your own computer |
| **Trackching Dev** | `app.trackching.dev` | Testing. Uninstall it whenever you like. | ▶ Run in Android Studio, or the `trackching-dev-apk` from CI |
| **Trackching QA** | `app.trackching.qa` | Testing a shrunk build, like the release, before tagging one. | Build Variant `qa`, then ▶ Run |

Use only **Trackching** for real data. It's signed with the release key, on your computer and on CI,
so CI's `trackching-release-apk` and the one you build yourself both update the app on your phone.

### The release key

Every version of Trackching must be signed with the **same key**, or Android refuses to update it.
Lose the key and the only way forward is uninstalling, which deletes your data. So:

- Keep `trackching-release.jks` and its passwords in your password manager, plus one more copy off this computer.
- Never commit them. `.gitignore` blocks `*.jks` and `keystore.properties`.
- On your computer, `keystore.properties` (next to `settings.gradle.kts`) points to the key:

  ```properties
  storeFile=C:/Users/you/keys/trackching-release.jks
  storePassword=...
  keyAlias=trackching
  keyPassword=...
  ```
- On GitHub, three secrets live in **Settings → Secrets and variables → Actions**: `TRACKCHING_KEYSTORE_BASE64`
  (the `.jks` file as base64), `TRACKCHING_KEYSTORE_PASSWORD` and `TRACKCHING_KEY_PASSWORD`. The alias, `trackching`,
  isn't secret, so the workflows set it themselves.

Without a key (like a pull request from a fork), the release APK is signed with the debug key and the build says so.

**Moving from the debug key (once):** back up in Trackching, uninstall it, install the new release APK and restore the backup.

### Making a release

1. In `androidApp/build.gradle.kts`, add 1 to `versionCode` and set `versionName` (like `1.0.1`).
2. Add the version's entry at the top of `CHANGELOG.md`, under a `## [1.0.1] - YYYY-MM-DD` heading.
3. Merge that PR, then tag `main` and push the tag:

   ```sh
   git checkout main && git pull
   git tag v1.0.1
   git push origin v1.0.1
   ```
4. The **Release** workflow builds the signed APK and publishes it as a GitHub Release, with the changelog entry as its notes.
   It stops if the tag doesn't match `versionName`, `versionCode` isn't higher than the last release's, or the changelog has no entry for it.

### Changing a table

1. Change the `CREATE TABLE` in the `.sq` file.
2. Add the next migration in `shared/src/commonMain/sqldelight/migrations/` (`1.sqm` upgrades version 1 to 2).
3. Run `./gradlew :shared:generateCommonMainTrackchingDatabaseSchema` to save the new version's `.db`.
4. `./gradlew build` checks that the migrations and the `.sq` files agree.

## Build it yourself

Needs JDK 21 and the Android SDK (Android Studio installs both).

```sh
./gradlew build                      # build everything and run all tests
./gradlew :androidApp:installDebug   # install Trackching Dev on a connected phone
```

## How work is done

Work happens on a branch and comes in by pull request. CI must be green before a merge.
