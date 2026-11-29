# Privacy Policy for G-Utils

**Effective Date:** November 29, 2026  
**Last Updated:** November 29, 2026

This Privacy Policy describes how **G-Utils** ("we", "us", or "our", published by SXC Automation) handles information when you use our Android phone and Android TV utility application (`com.stas.castremote`).

---

## 1. Information We Access and How It Is Used

### A. Local Network & Device Discovery (On-Device Only)
* **LAN Discovery & Control**: G-Utils scans your local Wi-Fi/Ethernet network (via mDNS/NSD and direct local TCP/TLS connections) to discover and control Chromecast devices, Google TV / Android TV devices, and local HDMI inputs.
* **Local Preferences & Logs**: Your tile layout, hidden blocks, favorite devices, Android TV Remote pairing certificates, HDMI auto-switch settings, Nest alert rules, and temperature change logs are stored locally on your device using Android `SharedPreferences` and app-private storage.
* **No Developer Backend**: We do not operate private servers and do not collect, store, transmit, or sell your personal data, passwords typed to your TV, local network inventory, or device logs.

### B. Google Sign-In & Google Home Access
* **Optional Google Home Integration**: If you choose to connect your Google Home account, G-Utils uses the official **Google Home Mobile SDK** (`com.google.android.gms:play-services-home`) through Google Play Services to:
  * Read the list of smart home devices and their power/media state in your authorized home structures.
  * Send power/control commands to supported TVs and media devices at your request.
  * Read Nest thermostat temperatures/setpoints, monitor user-configured temperature alert rules, and restore target temperatures when you tap an alert action.
* **Authentication Handling**: OAuth sign-in and permissions are managed directly by Google Play Services and Google's consent screen. G-Utils never sees your Google account password and never sends your Google Home data to any third-party or developer server. You can revoke access at any time in your Google Account permissions or Google Home app.

### C. Advertising (Google AdMob)
G-Utils integrates the **Google Mobile Ads SDK (AdMob)** to display advertisements (at most once every 15 minutes on app launch). Google AdMob and its mediation/ad partners may automatically collect and process data in accordance with Google's Privacy Policy, including:
* IP address (for approximate location and fraud prevention)
* Device and advertising identifiers (such as Google Advertising ID)
* Ad interaction metrics (impressions, clicks)
* SDK diagnostic and performance data

For details on how Google uses data from apps using AdMob, please review:  
[How Google uses information from sites or apps that use our services](https://policies.google.com/technologies/partner-sites)

### D. Crash & Diagnostic Information
* G-Utils does not integrate third-party analytics SDKs (such as Firebase Analytics or Mixpanel).
* Basic diagnostic/crash logs are written strictly to app-private local storage on your device to help troubleshoot connectivity issues. They are never uploaded automatically and leave your device only if you explicitly tap **Copy / Share Log**.
* Standard crash reports collected by Google Play (Android Vitals) may be shared with the developer in anonymized/aggregated form if you opted into Usage & Diagnostics in Android system settings.

---

## 2. Android Permissions Used

* `INTERNET` & `ACCESS_NETWORK_STATE`: Required for local network communication, Google Home API calls, and loading Google AdMob advertisements.
* `ACCESS_WIFI_STATE` & `CHANGE_WIFI_MULTICAST_STATE`: Required for discovering Cast and Android TV devices on your local Wi-Fi network via mDNS.
* `POST_NOTIFICATIONS` & `VIBRATE`: Used to deliver Nest thermostat temperature alerts and status notifications.
* `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_DATA_SYNC`: Used while optional background Nest temperature monitoring is enabled by the user.
* `RECEIVE_BOOT_COMPLETED`: Used on Android TV devices when optional HDMI Auto-Boot switching is armed.

---

## 3. Data Retention & Deletion

* All app preferences, pairing data, and local logs remain solely on your device and are permanently deleted when you clear the app's storage or uninstall **G-Utils**.
* To revoke Google Home access, visit [myaccount.google.com/permissions](https://myaccount.google.com/permissions) and remove **G-Utils**.

---

## 4. Children's Privacy

G-Utils is not directed to children under the age of 13, and we do not knowingly collect personal information from children.

---

## 5. Changes to This Privacy Policy

We may update this Privacy Policy from time to time. Updates will be published at this URL with a revised "Last Updated" date.

---

## 6. Contact Us

If you have questions, privacy requests, or feedback regarding **G-Utils**, please contact:

**Email:** [stas1986ch@gmail.com](mailto:stas1986ch@gmail.com)
