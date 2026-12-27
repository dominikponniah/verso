# Verso for Android (development build)

A native Android app for an Immich library, on the same Rust core as Verso's other editions (`shared/`). Unofficial,
not affiliated with Immich. The app is called "Verso Android (Dev)" (`io.github.dominikponniah.verso.dev`).

It signs in with an email and password or an API key, shows the library by years, months or all photos with a date
scroller, and views photos and videos with their details. Albums are shown read only, a photo's owner can make it a
favourite, and search looks for what is in the photos or for a file name.

Backup (account button on the Albums tab) sends the photos and videos of the chosen folders that the server does not
have yet; the camera's folder is chosen at first. "Back Up Now" does it by hand. With "Upload Automatically" on, new
photos go as they are taken, and every hour what that missed. Without "Use Cellular" it waits for Wi-Fi. Android stops
long work in the background after some minutes and carries on later, so a large first backup is quickest with the app
open. With "Folders as Albums" on, each folder's photos also go into the person's own album of its name, made where there is
none; nothing is taken out. Favourites, uploads and these albums are all the app changes on the server, and it deletes nothing, there or on the phone. A
file the server is known to have is not looked at again, so one deleted on the server is not sent back, until signing
out.

## Build

You need JDK 21 (17 or later), Rust with `rustup`, and the Android SDK with `platforms;android-37.2`,
`build-tools;37.0.0` and `ndk;30.0.16248370`. Then:

```bash
rustup target add aarch64-linux-android
```

```bash
cargo install cargo-ndk --version 4.1.2 --locked
```

Tell Gradle where the SDK is, with `ANDROID_HOME` or `sdk.dir=...` in `android/local.properties`, and build in
`android/`:

```bash
./gradlew assembleDebug
```

Gradle builds the bridge (`shared/verso-bridge`) and its Kotlin bindings itself. The APK is
`app/build/outputs/apk/debug/app-debug.apk`, for 64-bit ARM phones with Android 12 or later.

## Frame times

The account sheet (the button on the Albums tab) has a scroll test: it scrolls through 10,000 photos (the library needs that many)
and shows the frame times the system measured. A debug build draws Compose noticeably slower than a release build would.

## Licences

The font Inter (SIL Open Font License, `licenses/Inter-OFL.txt`). Icons from Lucide (ISC). The ThumbHash decoder is a
port of Evan Wallace's (MIT). The rest of Verso's credits are in [CREDITS.md](../CREDITS.md).

## Install

Copy the APK to the phone and open it (allow installing from that app when asked), or with the phone connected:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug build is signed with this computer's debug key. An APK built elsewhere has another key: uninstall the app
before installing it.

## What it keeps and where it connects

The server's address and the API key or session token, encrypted with a key in the Android Keystore, left out of
backups. It connects to that server alone. A plain `http://` address is allowed, as home servers often have one; the
sign-in then travels unencrypted. A certificate the phone does not trust is refused.
