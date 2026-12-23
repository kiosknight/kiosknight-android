# KioskKnight — Android Kiosk Mode App

**KioskKnight is an open-source Android kiosk mode app that locks any tablet into a single app or URL — planned free for your first tablet.** It uses Android **Device Owner** (fully managed device) mode to turn a standard tablet into a dedicated kiosk, with a **PIN** protecting kiosk settings and exit.

## What is Android kiosk mode?

Android kiosk mode turns a tablet into a single-purpose device: only the chosen app or website is visible, while the home screen, notifications, recent apps, and system settings are blocked. It is widely used for digital signage, reception and check-in tablets, point-of-sale, classrooms, warehouses, and shared-use devices.

KioskKnight is built for **single app kiosk** and **single URL kiosk** deployments on Android tablets, using Android's **Device Owner** APIs so kiosk mode works at the system level without root.

## Features

- **Single app kiosk** — lock the tablet to one installed Android app.
- **Single URL kiosk** — lock the tablet to one web page or web app.
- **URL rotation** — rotate through a playlist of web pages on a schedule.
- **Device Owner mode** — provision the tablet as a fully managed device for reliable, system-level kiosk mode.
- **PIN protection** — require a PIN to exit kiosk mode or change kiosk settings.
- **Open source (MIT)** — the Android app source is public on GitHub; planned free for your first tablet, one-time buyout per extra device.

## Pricing

KioskKnight is planned to be free for your first tablet. Each additional tablet is a planned one-time **$9.90 buyout per device**, with volume discounts for 10+ devices — see [kiosknight.com/pricing](https://kiosknight.com/pricing). The Android app source is open under the [MIT License](LICENSE).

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
2. Open KioskKnight. On first launch an onboarding flow walks through the app and requires you to create a 4–8 digit exit PIN before kiosk mode can start. Then choose **Single app** or **URL / rotation** and press **Start kiosk**.
3. To leave kiosk mode:
   - **Single-app kiosk**: press Home to open the KioskKnight gate, then tap **Exit kiosk mode** (or long-press anywhere) and enter the PIN. **Back to app** returns immediately; if nobody enters the PIN, the gate returns to the locked app automatically after 15 seconds (the timer pauses while the PIN dialog is open).
   - **URL kiosk**: long-press the top-left corner of the screen and enter the PIN.
   - In any kiosk you can also pull down the notification shade, tap **KioskKnight is running**, and enter the PIN.

Device Owner mode works without root. Single-app kiosk and the ongoing-notification PIN exit need Android 9 (API 28) or newer; on Android 8.x (API 26–27) use URL kiosk mode (exit with the top-left corner long-press and PIN).

## License keys

KioskKnight is planned to be free for one tablet; a license key unlocks additional tablets. Keys are verified offline with ECDSA P-256 (`KN1.<payload>.<signature>`); the app embeds only the public key. Issue keys with `tools/issue_license.py` (Python 3 + `cryptography`) and keep the private key outside the repository:

```sh
python3 tools/issue_license.py --private-key /secure/license-signing-key.pem --max-devices 5
```

Optional flags: `--android-id <id>` binds a key to one tablet (the Device ID is shown in the app's License card), `--days N` sets an expiry, and `--id` sets the visible license ID.

## Download

KioskKnight is in early development. Google Play and GitHub Releases download links will be added here once they are live.

## Links

- Website: https://kiosknight.com
- GitHub: https://github.com/kiosknight/kiosknight-android
- Organization: https://github.com/kiosknight

## License

MIT — see [LICENSE](LICENSE).
