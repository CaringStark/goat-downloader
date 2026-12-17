<p align="center">
  <img src="docs/logo.svg" width="88" height="88" alt="Goat Downloader icon">
</p>

<h1 align="center">Goat Downloader</h1>

<p align="center">
  <b>Save videos and photos from X and Instagram.</b><br>
  Personal, private, and yours.
</p>

<p align="center">
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin + Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Rust core" src="https://img.shields.io/badge/Rust-UniFFI-000000?logo=rust&logoColor=white">
  <a href="https://github.com/CaringStark/goat-downloader/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/CaringStark/goat-downloader?label=release&color=FF5A1F"></a>
  <a href="https://github.com/CaringStark/goat-downloader/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/CaringStark/goat-downloader/total?label=downloads&color=FF5A1F"></a>
  <a href="LICENSE"><img alt="MIT license" src="https://img.shields.io/github/license/CaringStark/goat-downloader?color=FF5A1F"></a>
</p>

Goat Downloader is a sideloaded Android app: a Rust extraction and download core behind a Kotlin + Jetpack Compose shell. No ads, no trackers, no analytics, no account of its own.

> **Internal names:** the app ID `dev.snag.app`, engine `snag-core` / `libsnag_core.so`, release keystore alias, and default folders `Download/Snag` and `Pictures/Snag` keep the original working name for compatibility. The download subfolder is configurable in Settings.

## Screenshots

<p align="center">
  <a href="docs/screenshots/home-preview-dark.png"><img src="docs/screenshots/thumbs/home-preview-dark.png" width="200" alt="Home screen with an X preview, dark theme"></a>
  <a href="docs/screenshots/home-light.png"><img src="docs/screenshots/thumbs/home-light.png" width="200" alt="Home screen, light theme"></a>
  <a href="docs/screenshots/settings-dark.png"><img src="docs/screenshots/thumbs/settings-dark.png" width="200" alt="Settings, dark theme"></a>
</p>
<p align="center">
  <a href="docs/screenshots/player.png"><img src="docs/screenshots/thumbs/player.png" width="200" alt="Player with floating controls"></a>
  <a href="docs/screenshots/instagram-sign-in.png"><img src="docs/screenshots/thumbs/instagram-sign-in.png" width="200" alt="Instagram sign-in screen"></a>
</p>

<p align="center"><sub>Click a screenshot to open it at full size.</sub></p>

## Features

- **Share or paste a link → preview → download.** Real variant sizes are probed before you choose; the download runs in a WorkManager foreground job with progress/cancel in the notification and can survive backgrounding.
- **Platforms**
  - **X** — public post media (MP4 renditions + HLS listed, photos).
  - **Instagram** — public posts/reels via the system WebView (real browser TLS fingerprint). Sign in once inside the app to get signed-in renditions (e.g. 1080p instead of a low logged-out copy). The password is typed only into Instagram's own page; Goat Downloader keeps the WebView session cookie until you sign out.
- **Library** — MediaStore-backed grid of `Download/Snag` (search, All/Videos/Photos, multi-select Share/Delete, video thumbnails). No storage permissions; files are written through MediaStore.
- **Player** — Media3 ExoPlayer full-screen with custom floating controls: scrub, mute, loop, **save frame** to `Pictures/Snag`.
- **Queue** — live state/progress of the download job with cancel.
- **Settings** — appearance (System/Light/Dark + Material You wallpaper colours), default quality (Best/Smallest), auto-download on share, subfolder under `Downloads`, file-name template, Instagram account, storage path, about.
- **Optimistic Glass UI** — Figtree typography (OFL), warm paper/ink/orange palette, translucent glass cards, ambient mesh, floating pill nav, spring sheet/preview motion, press feedback + haptics. Respects system reduced-motion and large font sizes.

## Install

Download the latest signed APK from **[Releases](https://github.com/CaringStark/goat-downloader/releases/latest)**. Install it with:

```powershell
adb install -r android/app/build/outputs/apk/release/app-release.apk
```

Share a link to Goat Downloader from X or Instagram (it appears in the share sheet), or paste it into the app.

If you have a debug build installed, uninstall it before installing the release APK: debug and release use different signing keys, and Android will clear app data when switching.

## Build

Requirements:

- Rust 1.99 (`rustup target add aarch64-linux-android`), `cargo-ndk`
- Android SDK platform **36**, build-tools **36.1.0**, an NDK 30.x (tested with **30.0.16248370**)
- JDK **25** (Android Studio's JBR works), Gradle **9.9.4** (wrapper included)

`scripts/build.ps1` finds tools via environment variables / standard locations: `ANDROID_HOME` (or `%LOCALAPPDATA%\Android\Sdk`), `ANDROID_NDK_HOME` (or newest under `<SDK>\ndk`), `JAVA_HOME` (or Android Studio's JBR), Gradle via `SNAG_GRADLE` / `gradle` on PATH / `android\gradlew.bat`, and adb via `SNAG_ADB` / `<SDK>\platform-tools\adb.exe` / PATH.

```powershell
# Debug APK → android/app/build/outputs/apk/debug/app-debug.apk
pwsh scripts/build.ps1

# Signed, R8-minified release APK → android/app/build/outputs/apk/release/app-release.apk
pwsh scripts/build.ps1 -Release
```

The script builds the Rust core (host debug for UniFFI metadata + `arm64-v8a` release), regenerates the Kotlin bindings, then runs Gradle. Build paths are relative to the script, so the project folder can be moved freely.

<details>
<summary><b>Release signing</b></summary>

Release builds read `android/keystore.properties` (not committed; `.gitignore` covers `keystore/`, `*.jks` and `android/keystore.properties`):

```properties
storeFile=../keystore/snag-release.jks
storePassword=…
keyAlias=snag
keyPassword=…
```

Generate a keystore with `keytool -genkeypair -keystore keystore/snag-release.jks -alias snag -keyalg RSA -keysize 2048 -validity 10000`. **Keep the keystore and passwords safe.** Debug and release APKs use different signing keys, so installing release over a debug install requires uninstalling first — Android will then clear app data (settings, Instagram session) and files downloaded by the old install become invisible to the Library (they stay on disk). Release builds without the properties file produce an unsigned APK.

</details>

## Release 0.2.1

- **APK:** 8.27 MB signed release (8,671,895 bytes) — R8 minify + resource shrinking, `arm64-v8a` only.
- **Cold start:** 1023 / 590 / 608 ms COLD (`am start -W`, Android 16) — median **608 ms**.
- **Signing:** APK Signature Scheme v2.
- **Baseline Profile:** not generated yet.

## Permissions

Declared by Goat Downloader: `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS`. WorkManager adds its standard `ACCESS_NETWORK_STATE`, `WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED`, plus the signature-level `dev.snag.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. No storage/media, location, contacts or other permissions. The app has `allowBackup=false`.

## Known limitations

- HLS variants are shown but disabled; HLS segment download/mux is not implemented.
- Only X and Instagram are implemented (the platform enum has reserve values for others).
- Instagram extraction requires a working system WebView; logged-out access offers only a low rendition. Goat Downloader does not bypass private accounts or login walls.
- Use it only for content you have the right to download; respect X/Instagram terms and copyright.
- One download at a time (single-slot queue).
- No content-hash dedupe (duplicate names get a timestamp suffix).
- Glass is translucent fills + gradients + hairlines + shadows; true backdrop blur is not implemented (works on Android 10+ without extra dependencies).
- True shared-element Library → Player transition is not implemented (scale/fade Activity transition instead).
- Material You colours/contrast vary with the user's wallpaper.

## Third-party

- **Figtree** font — SIL Open Font License (licence at `android/app/src/main/assets/licenses/OFL-Figtree.txt`)
- UniFFI + JNA (Rust ↔ Kotlin bridge), Rust crates (reqwest, serde, etc.)
- Jetpack Compose / Material 3, Media3, Coil + coil-video, WorkManager, kotlinx.coroutines

## License

[MIT](LICENSE) © 2026 CaringStark. Third-party components remain under their own licenses — see [Third-party](#third-party).
