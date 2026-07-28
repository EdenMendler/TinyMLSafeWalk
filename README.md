# SafeWalk – TinyML Data Collector 📲

A lightweight Android companion app that connects to a wearable sensor device over Bluetooth Low Energy (BLE) and records motion data for the **SafeWalk** project — a TinyML-based system for detecting walking, resting, falls, and assault events from wearable sensor data.

This app is **not** the SafeWalk detection system itself. It's a supporting data-collection tool used to gather and label the raw sensor datasets that the SafeWalk ML models are trained on.

---

## 🎯 Purpose

Throughout the SafeWalk project, we needed real-world labeled sensor data across multiple activity classes:

- 🚶 Walking
- 🧍 Resting
- 🥊 Attack / Assault
- 🤕 Falling

Manually collecting this data from a physical device and exporting it in a usable format was a recurring bottleneck. This app solves that: it connects directly to the wearable, streams live sensor readings, timestamps them, and exports everything to a clean CSV file ready for use in model training pipelines.

---

## ⚙️ How It Works

1. **Connect** – The app scans for a nearby BLE device named `XIAO nRF52840 Sense` (the wearable used in this project) and connects to it automatically once found.
2. **Discover & Subscribe** – Once connected, it discovers the device's GATT service/characteristic and subscribes to notifications on the data characteristic.
3. **Stream Live Data** – Incoming sensor readings (accelerometer, gyroscope, altitude) are displayed live on screen and appended to an in-memory session buffer.
4. **Timestamp** – Each new line of sensor data is automatically stamped with a synthetic timestamp based on a fixed sampling interval, so the exported data can be aligned/used in time-series models.
5. **Export** – Tapping "Save" writes the session buffer to a CSV file (`timestamp,ax,ay,az,gx,gy,gz,alt`) and opens the Android share sheet so the file can be sent anywhere (Drive, email, a PC, etc.).

---

## 🧩 Main Components

| File | Responsibility |
|---|---|
| `BleManager.kt` | Singleton that owns the entire BLE lifecycle: scanning, connecting, service/characteristic discovery, enabling notifications, and parsing incoming raw data. Exposes a simple callback interface (`BleCallback`) to the UI layer. |
| `MainActivity.kt` | UI layer. Requests the required runtime permissions, drives the connect/disconnect flow, renders live incoming data and connection status, builds the session's CSV content, and handles saving/sharing the final file. |

### BLE Configuration
- **Target device name:** `XIAO nRF52840 Sense`
- **Service UUID:** `4fb949d0-08c3-4c91-a185-1d0e5135118f`
- **Data Characteristic UUID:** `4fb949d1-08c3-4c91-a1c5-1d0e5135118f`
- **Scan timeout:** 15 seconds
- **Sampling interval:** 60 ms (~16.6 Hz), matching the wearable's onboard sampling rate

---

## 📋 Required Permissions

| Android Version | Permissions |
|---|---|
| Android 12+ (API 31+) | `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` |
| Android 11 and below | `ACCESS_FINE_LOCATION` |

Permissions are requested at runtime the first time the user taps **Connect**.

---

## 📄 Output Format

Each recording session is exported as a CSV file named `SafeWalk_Ready_<yyyyMMdd_HHmm>.csv` with the following columns:

```
timestamp,ax,ay,az,gx,gy,gz,alt
```

- `timestamp` — synthetic time in ms since the start of the session
- `ax, ay, az` — accelerometer readings (X/Y/Z)
- `gx, gy, gz` — gyroscope readings (X/Y/Z)
- `alt` — altitude reading

These files are the raw input used to build and label the walking / resting / falling / assault datasets for the main SafeWalk model.

---

## 🚀 Usage

1. Power on the wearable device.
2. Open the app and tap **Connect** — grant BLE permissions if prompted.
3. Wait for the status to change to **Connected ✓**.
4. Perform the activity you want to record (walk, rest, simulate a fall, etc.).
5. Tap **Save** to export the session as a CSV and share it.

> 💡 Tip: Label each recording session by activity type as part of your file naming/organizing workflow once shared, since the app itself does not tag activity labels automatically.

---

## 🛠️ Tech Stack

- **Language:** Kotlin
- **Platform:** Android (native), BLE via `android.bluetooth` / `android.bluetooth.le`
- **Architecture:** Singleton BLE manager + Activity-based UI with a simple callback contract

---

## 🔗 Relation to the SafeWalk Project

This app is one piece of the broader SafeWalk pipeline:

```
Wearable Sensor (XIAO nRF52840 Sense)
        │  BLE
        ▼
 This Data Collector App
        │  CSV export
        ▼
 Dataset labeling & preprocessing
        │
        ▼
 TinyML model training (walking / resting / falling / attack detection)
        │
        ▼
 SafeWalk on-device inference
```

---

## 📌 Notes

- Some in-app UI strings and log messages are in Hebrew, reflecting the original development context of the project.
- This app was built as a supporting tool for a final-year engineering project and is intended for controlled data-collection use, not as a production/consumer-facing app.
