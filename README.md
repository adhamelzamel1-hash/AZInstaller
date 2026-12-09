# Az installer

**Created by Adham Elzamel**

Az installer keeps every AZ Android app in one place. It checks each app's newest public GitHub release, shows what is installed, and installs or updates it after verifying the download.

## Apps

- **AZ Auto** — `org.adham.drivdeck`
- **AZ Downloader** — `com.adham.playlist_downloader_android`
- **Az installer** — `org.adham.azautomgr` (updates itself)

## Install

1. Open the [latest release](https://github.com/adhamelzamel1-hash/AZInstaller/releases/latest).
2. Download `AZInstaller-<version>.apk`.
3. Open the APK on your Android phone and allow installation from this source if Android asks.

Az installer requires Android 11 or newer.

## How updates work

- On open, every app card checks the newest GitHub release of its repository.
- A background check runs every 30 minutes (and right after installation) and posts a notification as soon as any app has a newer release. Android 13+ asks for notification permission on first launch.
- Each release publishes a small JSON manifest (`<App>-release.json`) with the version code, APK file name, SHA-256, and notes.
- Before installation, Az installer verifies the downloaded APK against that SHA-256, the expected package name and version code, and the app's pinned signing certificate.
- Tapping **Install** or **Update** opens Android's installer.
- A **Shizuku** button appears when Shizuku is running; it installs the same verified package silently after your explicit confirmation.

## Build

Requirements: JDK 17, Android SDK 36. The signing key at `keystore/az-debug.jks` is the public Android debug key, kept so updates install over earlier builds.

```bash
./gradlew assembleRelease
```

The APK is at `app/build/outputs/apk/release/app-release.apk`.

## Publishing a release

1. Bump `versionCode` and `versionName` in `app/build.gradle`.
2. Build, then write `release/<Repo>-release.json` with the new version code, APK name, SHA-256, and notes.
3. Create a GitHub release and upload the APK, its `.sha256` file, and the JSON manifest.

## Third-party components

- [Shizuku](https://shizuku.rikka.app/) API and provider (Apache-2.0)
- AndroidX Core and WorkManager (Apache-2.0)
