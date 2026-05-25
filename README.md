# ModernPager Native Android App

This is a native Android BLE controller for your ESP32 `ModernPager` firmware.

## Features

- Scan/connect to BLE device named `ModernPager`
- Send quick preset haptic payloads
- Send queue stress burst (x8)
- Read status notifications from firmware (`ACCEPTED`, `QUEUE_FULL`, `COMPLETED`, etc.)
- Custom pattern builder (vibrate/pause steps)
- Save custom presets locally on device

## Firmware UUIDs Used

- Write pattern characteristic: `f1debc9a-7856-3412-7856-341278563412`
- Status characteristic: `f2debc9a-7856-3412-7856-341278563412`

## Open and Run

1. Open Android Studio
2. `File -> Open` and choose:
   - `~/Documents/projects/modern_pager_v3/android_app`
3. Let Gradle sync complete
4. Connect Android phone (or use emulator with BLE passthrough if available)
5. Run the `app` configuration

## Phone Permissions

The app requests BLE permissions on first use.

- Android 12+: `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`
- Android 11 and below: location permission for BLE scan

Use **Grant Permissions** button first, then **Scan + Connect**.

## Notes

- Saved presets are stored in app `SharedPreferences`.
- Status notifications are shown in the app log panel.
