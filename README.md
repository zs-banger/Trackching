# Trackching

A personal finance tracker. It prioritizes tracking cash flow and gives reports on your spending, income, accounts,
credit and IOUs by the day and by event. This will be available as a mobile application for Android.
A web app version is planned to be developed in the future for iPhones.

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
| `.github/workflows/` | CI: builds the app and runs all tests on every push and pull request. |

Built with Kotlin Multiplatform, Compose Multiplatform and (soon) SQLDelight.

## Two apps on one phone

| App | Application ID | Use it for | Install it with |
| --- | --- | --- | --- |
| **Trackching** | `app.trackching` | Your real money. Updates keep your data. | `./gradlew :androidApp:installRelease` on your own computer |
| **Trackching Dev** | `app.trackching.dev` | Testing. Uninstall it whenever you like. | ▶ Run in Android Studio, or the `trackching-dev-apk` from CI |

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
- On GitHub, the same four live in **Settings → Secrets and variables → Actions**: `TRACKCHING_KEYSTORE_BASE64`
  (the `.jks` file as base64), `TRACKCHING_KEYSTORE_PASSWORD`, `TRACKCHING_KEY_ALIAS` and `TRACKCHING_KEY_PASSWORD`.

Without a key (like a pull request from a fork), the release APK is signed with the debug key and the build says so.

**Moving from the debug key (once):** back up in Trackching, uninstall it, install the new release APK and restore the backup.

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
