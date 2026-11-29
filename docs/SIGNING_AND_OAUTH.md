# Signing, Play App Signing & Google Home OAuth Setup (`G-Utils`)

This guide documents how release signing and Google Home APIs OAuth verification work for **G-Utils** (`applicationId = com.stas.castremote`, module `AndroidTVAndCastUtilities/`).

---

## 1. Where OAuth & Signing Are Configured

- **App Package Name**: `com.stas.castremote` (defined in `AndroidTVAndCastUtilities/app/build.gradle.kts`). Do **not** change this.
- **No `google-services.json` or Manifest OAuth Metadata**: `G-Utils` uses the Google Home Mobile SDK (`com.google.android.gms:play-services-home:17.1.0`) directly in `GoogleHomePowerBridge.kt` and `NestThermostatBridge.kt`.
- **How Google Verifies the App**: Google Play Services verifies the runtime **package name (`com.stas.castremote`) + APK signing certificate fingerprint (SHA-1 / SHA-256)** against the **Android OAuth 2.0 Client ID(s)** registered in your **Google Cloud Console** project linked to the **Google Home Developer Console**.

> Because release builds previously used the local debug keystore, Google Home sign-in will fail with `AUTH_REQUIRED` on Google Play builds until both your **new Upload Key** and **Play App Signing Key** fingerprints are registered.

---

## 2. Generate a New Upload Keystore (Local)

The previously committed `release-key.jks` has been removed and must be treated as **compromised**. Generate a fresh upload key outside the repository (or in a git-ignored path):

```bash
keytool -genkeypair -v \
  -keystore upload-keystore.jks \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -alias upload
```

Create `AndroidTVAndCastUtilities/keystore.properties` (git-ignored) using this template:

```properties
storeFile=upload-keystore.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=upload
keyPassword=YOUR_KEY_PASSWORD

# Production AdMob IDs (used only for release builds; debug always uses Google test IDs)
admobAppId=ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY
admobSplashAdUnitId=ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ
```

Extract the SHA-1 and SHA-256 fingerprints of your new upload key:

```bash
keytool -list -v -keystore upload-keystore.jks -alias upload
```

Copy both `SHA1` and `SHA256` from the output.

---

## 3. Enroll in Play App Signing & Collect Play Fingerprints

1. Open **Google Play Console** → select **G-Utils** (`com.stas.castremote`).
2. Go to **Setup → App signing** (or **Test and release → Setup → App signing**).
3. Enroll in **Play App Signing** (let Google generate and manage the app signing key; your `upload-keystore.jks` acts as the **upload key**).
4. Upload your first signed `.aab` to the **Closed testing** track.
5. On the **App signing** page, copy:
   - **App signing key certificate** → **SHA-1** and **SHA-256** (this is what end users & Play testers actually receive on their devices).
   - **Upload key certificate** → **SHA-1** and **SHA-256** (this is what local release APKs signed with `upload-keystore.jks` use).

---

## 4. Register Fingerprints in Google Cloud Console & Home Developer Console

1. Open **Google Cloud Console** → select the project linked to your **Google Home Developer Console** project.
2. Go to **APIs & Services → Credentials**.
3. Create (or verify) **Android OAuth 2.0 Client IDs** for package `com.stas.castremote`:
   - **Client 1 (Play App Signing — REQUIRED for Play Store & Closed Testing)**:
     - Application type: `Android`
     - Package name: `com.stas.castremote`
     - SHA-1 certificate fingerprint: `<Play App Signing SHA-1>`
   - **Client 2 (Local Upload Key — REQUIRED for local release testing)**:
     - Application type: `Android`
     - Package name: `com.stas.castremote`
     - SHA-1 certificate fingerprint: `<Upload Key SHA-1>`
   - *(Optional)* Keep your **Debug Key** Android OAuth client so local debug builds continue working.
4. Go to **Google Home Developer Console** → your project → **Home APIs / OAuth**:
   - Confirm the project is linked to the same Google Cloud project above.
   - Add your Play closed-test Google accounts to the OAuth consent screen **Test users** list (until OAuth verification is published).
   - If the Home Developer Console or Firebase / App Check prompts for SHA-256, add **both** the **Play App Signing SHA-256** and **Upload Key SHA-256**.

---

## 5. CI Signing Secrets (GitHub Actions)

To let GitHub Actions sign release AABs automatically, add these repository secrets in **GitHub → Settings → Secrets and variables → Actions**:

| Secret Name | Value |
| :--- | :--- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded contents of `upload-keystore.jks` |
| `RELEASE_STORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | `upload` |
| `RELEASE_KEY_PASSWORD` | Key password |
| `ADMOB_APP_ID` | Production AdMob App ID (`ca-app-pub-...~...`) |
| `ADMOB_SPLASH_AD_UNIT_ID` | Production AdMob Banner/Medium-Rectangle Ad Unit ID (`ca-app-pub-.../...`) |
| `GOOGLE_HOME_SDK_M2_URL` | Private download URL to a `.zip` containing `com/google/android/gms/play-services-home*` from `~/.m2/repository` (required for cloud CI because Google does not publish Home SDK 17.1.0 on public Maven) |
| `GOOGLE_HOME_SDK_M2_AUTH_HEADER` | *(Optional)* HTTP auth header (e.g. `Authorization: Bearer <token>`) if `GOOGLE_HOME_SDK_M2_URL` requires authentication |
| `GOOGLE_HOME_SDK_M2_B64` | *(Alternative to URL)* Base64-encoded `.zip` of `com/google/android/gms/play-services-home*` if under GitHub's 48 KB secret limit |

When neither `GOOGLE_HOME_SDK_M2_URL` nor `GOOGLE_HOME_SDK_M2_B64` is set, CI skips the Android build gracefully (green status) instead of failing. When the Home SDK is present but signing secrets are absent, CI builds `assembleDebug` and an unsigned `bundleRelease` AAB.
