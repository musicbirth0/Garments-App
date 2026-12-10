# Cloth 'O' Fit

Android 9+ inventory starter. Stock records are stored on the device; this repository is public and must not contain customer records, secrets or signing keys.

## Cloud builds

The [Actions page](https://github.com/musicbirth0/Garments-App/actions) shows automatic Gradle builds on standard hosted runners. Each successful build produces a debug test APK and an unsigned production APK. Test APKs use a separate application ID and are not official updates. They may use different debug certificates on subsequent runs. Use sample data only.

The production app needs a consistent private release signing key. Sign and test it before publishing it as Garments-App.apk on a stable GitHub Release. The release-indexing workflow validates the APK and updates update.json. No official release has been published yet.

## Local development

Open this repository in Android Studio with JDK 17, SDK 35 and Gradle 8.9. The source is public for cloud builds. Do not store sensitive business data or signing credentials here.
