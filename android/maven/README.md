# rustls-platform-verifier, the Android part

The AAR that [rustls-platform-verifier](https://github.com/rustls/rustls-platform-verifier) (MIT or Apache-2.0) needs in
an Android app, copied unchanged from its `maven-archive` branch (`android-release-support/maven`).

Its version must be the one of `rustls-platform-verifier-android` in `../../Cargo.lock`, or certificate checks crash at
run time. The app's build stops when they differ.
