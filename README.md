# KioskKnight — Android Kiosk Mode App

**KioskKnight is a free, open-source Android kiosk mode app that locks any tablet into a single app or URL.** It uses Android **Device Owner** (fully managed device) mode to turn a standard tablet into a dedicated kiosk, with a **PIN** protecting kiosk settings and exit.

## What is Android kiosk mode?

Android kiosk mode turns a tablet into a single-purpose device: only the chosen app or website is visible, while the home screen, notifications, recent apps, and system settings are blocked. It is widely used for digital signage, reception and check-in tablets, point-of-sale, classrooms, warehouses, and shared-use devices.

KioskKnight is built for **single app kiosk** and **single URL kiosk** deployments on Android tablets, using Android's **Device Owner** APIs so kiosk mode works at the system level without root.

## Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/home.png" width="220" alt="KioskKnight home screen"></td>
    <td><img src="docs/screenshots/onboarding.png" width="220" alt="KioskKnight onboarding and Device Owner acknowledgement"></td>
    <td><img src="docs/screenshots/kiosk-setup.png" width="220" alt="Kiosk setup screen"></td>
    <td><img src="docs/screenshots/exit-gate.png" width="220" alt="Kiosk exit gate"></td>
  </tr>
  <tr>
    <td align="center">Home</td>
    <td align="center">Onboarding</td>
    <td align="center">Kiosk setup</td>
    <td align="center">Exit gate</td>
  </tr>
</table>

## Features

- **Single app kiosk** — lock the tablet to one installed Android app.
- **Single URL kiosk** — lock the tablet to one web page or web app.
- **URL rotation** — rotate through a playlist of web pages on a schedule.
- **Device Owner mode** — provision the tablet as a fully managed device for reliable, system-level kiosk mode.
- **PIN protection** — require a PIN to exit kiosk mode or change kiosk settings.
- **Free and open source (MIT)** — the Android app is free to use and its source is public on GitHub.

## Pricing

The KioskKnight Android app is free and open source under the [MIT License](LICENSE). For businesses managing multiple devices, an optional web control center is planned with **per-device pricing** — see [kiosknight.com/pricing](https://kiosknight.com/pricing).

## Build from source

Requirements: JDK 17+ (tested with JDK 25), Android SDK Platform 36 and Build-Tools 36.0.0. The Gradle wrapper is included.

```sh
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A release keystore is not included; configure your own signing key outside the repository for release builds.

## Set up kiosk mode

1. Start with a new or factory-reset tablet (no accounts), enable USB debugging, and make KioskKnight **Device Owner** once:
   ```sh
   adb shell dpm set-device-owner com.kiosknight.app/.admin.KioskDeviceAdminReceiver
   ```
   Full step-by-step guide (Windows, macOS, Linux, troubleshooting): https://kiosknight.com/device-owner — the app's home screen and onboarding also link to it.
   Device Owner can only be set while the tablet has **no accounts**. If you installed KioskKnight from Google Play, remove all accounts in Settings → Accounts first (the app stays installed) and then run the command; or factory reset, skip sign-in during setup, `adb install` the signed APK, and then run the command.
2. Open KioskKnight. On first launch an onboarding flow walks through the app and requires you to create a 4–8 digit exit PIN before kiosk mode can start. Then choose **Single app** or **URL / rotation** and press **Start kiosk**.
3. To leave kiosk mode:
   - **Single-app kiosk**: press Home to open the KioskKnight gate, then tap **Exit kiosk mode** (or long-press anywhere) and enter the PIN. **Back to app** returns immediately; if nobody enters the PIN, the gate returns to the locked app automatically after 15 seconds (the timer pauses while the PIN dialog is open).
   - **URL kiosk**: long-press the top-left corner of the screen and enter the PIN.
   - In any kiosk you can also pull down the notification shade, tap **KioskKnight is running**, and enter the PIN.

The home screen also shows this device's **Device ID** with a copy button, ready for linking to a control center account when that launches.

Device Owner mode works without root. Single-app kiosk and the ongoing-notification PIN exit need Android 9 (API 28) or newer; on Android 8.x (API 26–27) use URL kiosk mode (exit with the top-left corner long-press and PIN).

## Download

- **GitHub Releases (signed APK):** https://github.com/kiosknight/kiosknight-android/releases/latest
- **Direct latest APK:** https://github.com/kiosknight/kiosknight-android/releases/latest/download/KioskKnight.apk
- **Google Play:** https://play.google.com/store/apps/details?id=com.kiosknight.app

The APK is signed with the KioskKnight upload key. For one-time Device Owner setup, see https://kiosknight.com/device-owner.

**Automatic update checks without Google Play:** install [Obtainium](https://github.com/ImranR98/Obtainium/releases/latest), add the repository `https://github.com/kiosknight/kiosknight-android`, and enable update checks for KioskKnight. Keep using the GitHub Releases channel on a device — do not mix it with a Google Play install, because Play re-signs apps with its own app signing key.

## Remove Device Owner

Android protects Device Owner so a normal release build cannot be removed with an ADB command. The reliable way is a **factory reset** (Settings → System → Reset options → Erase all data), which removes Device Owner and all kiosk restrictions. `adb shell dpm remove-active-admin --user 0 com.kiosknight.app/.admin.KioskDeviceAdminReceiver` only works on test-only builds with `android:testOnly="true"`.

## Links

- Website: https://kiosknight.com
- GitHub: https://github.com/kiosknight/kiosknight-android
- Organization: https://github.com/kiosknight

## License

MIT — see [LICENSE](LICENSE).
