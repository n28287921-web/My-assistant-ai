# Jarvis AI — Signed APK & Release Build Guide

## Prerequisites
- Android Studio Ladybug / Meerkat or newer (JDK 11+)
- Android 10 (API 29) or higher device/emulator (project supports `minSdk = 24`, `targetSdk = 36`)
- `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` (already provisioned for Firebase AI Logic & App Check)

## 1. Create an Upload Keystore (First Time Only)
Run the following command in the project root:

```bash
keytool -genkey -v -keystore my-upload-key.jks \
  -keyalg RSA -keysize 2048 -validity 10000 -alias upload
```

## 2. Configure Signing Environment Variables
Do **not** commit keystore passwords to source control. Export them in your shell or CI secrets before building:

```bash
export KEYSTORE_PATH="$(pwd)/my-upload-key.jks"
export STORE_PASSWORD="your-keystore-password"
export KEY_PASSWORD="your-key-password"
```

## 3. Configure Release App Check (reCAPTCHA Enterprise)
For release builds (`BuildConfig.DEBUG == false`), `app/src/main/res/values/firebase_applet_config.xml` supplies `recaptcha_site_key`. Ensure the SHA-1 / SHA-256 fingerprints of your release/upload keystore are registered in the Firebase Console under **Project Settings -> Your Apps -> Android** and **App Check**.

## 4. Build Debug or Signed Release APK / AAB

```bash
# Debug APK
./gradlew :app:assembleDebug

# Signed Release APK
./gradlew :app:assembleRelease

# Signed Android App Bundle (for Google Play)
./gradlew :app:bundleRelease
```

Outputs are generated at:
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Signed Release APK: `app/build/outputs/apk/release/app-release.apk`
- Signed Release AAB: `app/build/outputs/bundle/release/app-release.aab`
