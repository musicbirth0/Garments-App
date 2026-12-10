# Garments App

Public distribution repository for official Android APK updates. No APK is available yet.

## Releases

Official downloads will be available on the [Releases page](https://github.com/musicbirth0/Garments-App/releases).

The planned in-app updater will check for newer versions over HTTPS. Each release must have an increasing Android versionCode, the same application ID and a compatible signing certificate. Android requires the user's approval to install an update.

## Release process

1. Build and test the application from its source project.
2. Sign the APK using the existing release signing key.
3. Publish the APK, version metadata and release notes to GitHub Releases.
4. Verify that an existing installation detects and installs the update without losing data.

Automatic builds and update checks will be configured once the Android source project and release signing setup are available.

Do not store signing keys, credentials, customer records or confidential business data in this public repository.
