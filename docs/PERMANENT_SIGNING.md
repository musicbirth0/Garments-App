# Permanent Android signing (one-time setup)

The production APK uses application ID com.garments.app. Old website builds used com.garments.app.debug. The two can coexist, preserving the old app and its private local data. Do not uninstall the old app or clear its storage. Sync all old pending samples and verify the actual Drive workbooks/photos. Set up the production app using the authorized QR or private URL/key. Local sample history does not automatically migrate.

## Generate a private key on your own computer

Install a JDK with keytool available in PowerShell. Run:

```powershell
keytool -genkeypair -v -storetype PKCS12 -keystore cloth-release.p12 -alias clothfit -keyalg RSA -keysize 3072 -validity 10000
```

Use a strong unique password. Keep the keystore and password in secure private backups; never commit either to GitHub or send them in chat.

In PowerShell, copy the keystore's base64 representation directly to your clipboard:
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path .\cloth-release.p12))) | Set-Clipboard
```

Open repository Settings > Secrets and variables > Actions. Under Secrets create:
- ANDROID_KEYSTORE_BASE64 (paste clipboard)
- ANDROID_KEYSTORE_PASSWORD (your keystore password)
- ANDROID_KEY_PASSWORD (same password for PKCS12)
- ANDROID_KEY_ALIAS (clothfit)

Run:
```powershell
keytool -list -v -keystore cloth-release.p12 -alias clothfit
```

Under Variables create ANDROID_CERT_SHA256 with the SHA256 certificate fingerprint (not the APK hash). Colons are accepted. Clear your clipboard after entering the secret. Keep the keystore offline and never put it inside the repository.

Run the Build Garments App workflow manually. Publication fails closed if signing material is absent or the certificate fingerprint differs. The production APK is signed, verified, and published along with its version and checksum. Its updater checks package ID, version, SHA256 and certificate before opening the Android installation prompt.

The original debug signing key is unavailable unless it was separately backed up. A newly generated key cannot update that old package in-place. The separate production app is the non-destructive transition.
