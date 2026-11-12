# HearWay (सुरक्षित मार्ग)
### Audio-First, Offline-Resilient Highway Hazard & V2V Safety Copilot

[![Android 15+](https://img.shields.io/badge/Platform-Android%2015%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin%202.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![MapLibre Native](https://img.shields.io/badge/Map-MapLibre%20Native%2011.8-006699?logo=maplibre&logoColor=white)](https://maplibre.org)
[![Android Auto](https://img.shields.io/badge/Infotainment-Android%20Auto%201.4-00E676?logo=androidauto&logoColor=white)](https://developer.android.com/training/cars/apps)
[![Room SQLite](https://img.shields.io/badge/Storage-Room%20DB%20v3-02569B?logo=sqlite&logoColor=white)](https://developer.android.com/training/data-storage/room)
[![FastAPI](https://img.shields.io/badge/Backend-FastAPI%202.0-009688?logo=fastapi&logoColor=white)](https://fastapi.tiangolo.com)

---

## 1. Executive Summary & Core Philosophy

> **"HEAR 1ST — Eyes on the Highway. Ears on the Horizon."**

Traditional navigation apps (Google Maps, Apple Maps, Waze) are visual-first and route-centric: they compel drivers cruising at 90–100 km/h to divert their gaze from the road to decipher complex turn graphs or tap tiny hazard icons. Furthermore:
* They lack micro-road anomaly data (unmarked concrete speed breakers, sudden flyover dips, post-monsoon pothole clusters).
* In-cabin ADAS cameras (Level 1/2) frequently fail in heavy monsoon rain, dense winter fog, or unpainted asphalt where lane markings vanish.

**HearWay** transforms any standard Android smartphone into an **autonomous edge-compute safety sensor pod and vehicle-to-vehicle (V2V) warning node**. It alerts drivers through **spatial acoustic cues and concise spoken warnings** *before* demanding a 0.2-second glance.

```
                    ┌────────────────────────────────────────┐
                    │        DRIVER COGNITIVE HIERARCHY       │
                    ├────────────────────────────────────────┤
                    │  1. PRIMARY: Spatial Audio Chimes &    │
                    │     Directional TTS Spoken Warnings    │
                    │  2. PERIPHERAL: HUD Speedometer Ring   │
                    │     & Dynamic Radar Halo (150m-300m)   │
                    │  3. GLANCE (0.2s): Zero-Glare Pitch-   │
                    │     Black Critical Action Card         │
                    └────────────────────────────────────────┘
```

---

## 2. System Architecture

HearWay is designed as a decoupled, multi-module Android project paired with a lightweight FastAPI consensus backend:

```mermaid
flowchart TD
    subgraph SENSORS ["Tier 0: Phone Edge Sensors (Universal)"]
        GPS["Fused GPS Telemetry\n(1Hz strict filter)"]
        IMU["Tri-axial Accelerometer & Gyro\n(50Hz Z-axis jolt & yaw)"]
        CAM["Front Camera / DMS\n(Face Mesh EAR & MAR)"]
        MIC["Audio Engine\n(Decibel & spoken notes)"]
    end

    subgraph CORE [":core — Edge Intelligence Engine"]
        LOC["HearWayLocationEngine\n(Null-Island Rejection)"]
        GEOFENCE["SpeedGeofenceEngine\n(150m-300m+ Adaptive Radar)"]
        FUSION["4-Pillar Anomaly Fusion\n(OSM + IMU + GhostBrake + Crowd)"]
        V2V_BUS["V2V Ephemeral Mesh Bus\n(60s TTL Beacon Decay)"]
        TTS["VoiceAlertManager\n(Indian English TTS + Ducking)"]
        ROOM["Room SQLite DB v3\n(corridor_hazards 500m buffer)"]
    end

    subgraph PROJECTION ["Multi-Surface Presentation"]
        APP[":app — Jetpack Compose 3-Stage HUD\n(MapLibre 60 FPS Vector Tiles)"]
        AUTO[":auto — Android Auto Head Unit\n(SurfaceCallback Radar + NavigationTemplate)"]
    end

    subgraph CLOUD ["Cloud Consensus Mesh"]
        FASTAPI["FastAPI 2.0 Sentinel Server\n(hearway_server.db)"]
    end

    GPS --> LOC --> GEOFENCE
    IMU --> FUSION
    CAM --> V2V_BUS
    LOC --> ROOM
    GEOFENCE --> FUSION
    FUSION --> ROOM
    ROOM <--> FASTAPI
    FUSION --> TTS
    GEOFENCE --> APP
    TTS --> APP
    ROOM --> APP
    FUSION --> AUTO
```

---

## 3. The 3-Stage Google Maps-Inspired Cockpit

HearWay organizes the driver's journey into a distraction-free, 3-stage visual architecture:

### Stage 1: Route Preview & 500m Offline Corridor Pre-Cache
* **Origin -> Destination Card**: Displays journey origin (`Chandigarh NH-5 Corridor`) and destination (`Ludhiana via Kharar & Gharuan`).
* **500m SQLite Buffer Pre-Cache**: Downloads and verifies all known corridor anomalies into Room SQLite before vehicle departs.
* **Interactive Chips**:
  * `Broadcast as Learner (L)`: Activates a 100m purple safety aura broadcasting safe-overtaking advisories to trailing drivers.
  * `Refresh NH-5 Corridor`: Synchronizes clean, >1.5 km spaced highway waypoints.
* **Start Navigation CTA**: Full-width launch action (`Start Navigation • 18 min • 14.2 km`).

### Stage 2: Active Highway Driving Cockpit
* **Indian Highway Signboard Header**: High-contrast NHAI signboard green (`#047857`) banner showing highway code (`NH-5`), target flyover (`Towards Kharar / Gharuan • 4.2 km`), and inline `Auto-Drive` simulation button.
* **Status Pills**:
  * `👁 DMS: Eyes on Road`: Real-time driver attentiveness state (cycles to `Micro-Sleep Warning`).
  * `Radar: 150m/300m • Style`: Current speed-scaled geofence radius and active map layer.
* **Dynamic V2V Sub-Banner**: Slides into view when a learner, erratic, or high-speed vehicle enters the 500m corridor.
* **Floating Speedometer**: Google Maps-style circular badge with an adaptive ring (Electric Blue `< 80 km/h`, Crimson `> 80 km/h`).
* **MapLibre 3D Vector Canvas**: Pitch-tilted (45°-60°) road perspective with vehicle chevron and speed-adaptive radar ring.

### Stage 3: Zero-Glare Audio-First Critical Alert
* **Automatic Invocation**: Triggered when approaching a high-severity hazard (`<= 120m` at speed).
* **Pitch-Black OLED Palette (`#060911`)**: Zero night-driving glare; prevents cockpit light bloom.
* **Content**: Large distance readout (`• 60 m ahead`), 4-Pillar confidence breakdown, and active audio waveform indicator.
* **One-Handed Highway Ergonomics**: Oversized `+1 Confirm` and `Dismiss` buttons built for quick peripheral reach.

---

## 4. The 4-Pillar Self-Sustaining Anomaly Score

Static highway logs are notoriously out of date. HearWay uses a dynamic, weighted consensus algorithm (0–100%) to verify anomalies:

$$\text{Confidence} = w_1 \cdot P_{\text{OSM/Meteo}} + w_2 \cdot P_{\text{IMU}} + w_3 \cdot P_{\text{GhostBrake}} + w_4 \cdot P_{\text{Crowd}}$$

| Pillar | Weight | Description |
| :--- | :---: | :--- |
| **1. OSM Overpass & Open-Meteo** | **+30%** | Speed tables, construction zones, live rain/fog risk. Expands radar from 300m to 450m in wet conditions. |
| **2. Passive IMU Z-Axis Jolts** | **+25%/car** | Tri-axial accelerometer filter detects vertical suspension jolts (`\|a_z\| > 1.8g` at `> 25 km/h`) without touching the screen. |
| **3. Collective Ghost-Braking** | **+20%/car** | Telemetry detects clusters where multiple vehicles suddenly decelerate (`> 0.4g`) or swerve on straight highway segments. |
| **4. Crowd Consensus & Spoken Tags** | **+40%/vote** | Direct driver `+1 Confirm` taps and offline voice hazard notes. Any spot reaching `≥ 70%` becomes verified. |

---

## 5. Android Auto Infotainment Projection (`:auto`)

HearWay includes full Android Auto automotive projection built against `androidx.car.app:app:1.4.0`:
* **`HearWayCarAppService`**: Registered foreground navigation service with `androidx.car.app.category.NAVIGATION`.
* **Live `SurfaceCallback` Radar**: Renders dynamic threat rings and oncoming vehicle beacons directly onto the in-dash car display.
* **`NavigationTemplate` Countdown**: Pushes distance countdowns and step maneuvers directly to the head unit cluster.
* **Hands-Free `+1 Confirm`**: Steering wheel / in-dash one-touch buttons to confirm hazards safely while driving.

---

## 6. Repository Module Structure

```
HearWay/
├── app/                               # Mobile Application (:app)
│   ├── src/main/java/com/quantamspark/hearway/
│   │   ├── MainActivity.kt            # 3-Stage Google Maps-style Compose Root
│   │   ├── ui/
│   │   │   ├── HearWayMapAndHud.kt    # MapLibre Canvas, Radar Ring, HUD
│   │   │   ├── viewmodel/
│   │   │   │   ├── HearWayViewModel.kt# Telemetry, Auto-Drive, Corridor Bus
│   │   │   │   └── HearWayUiState.kt  # Immutable UI State & Route Presets
│   │   │   └── theme/                 # Glance-Safe Highway Color Tokens
├── core/                              # Shared Business Logic & Engines (:core)
│   ├── src/main/java/com/quantamspark/hearway/core/
│   │   ├── audio/VoiceAlertManager.kt # Offline Indian English TTS + Ducking
│   │   ├── db/HearWayDatabase.kt      # Room SQLite Database (Schema v3)
│   │   ├── data/                      # CorridorCacheRepository & DAOs
│   │   ├── location/                  # Fused GPS Engine & Telemetry Bus
│   │   ├── spatial/                   # Haversine & Dynamic Speed Geofencing
│   │   └── network/                   # Retrofit Client & Network Monitoring
├── auto/                              # Android Auto Projection Module (:auto)
│   ├── src/main/java/com/quantamspark/hearway/auto/
│   │   ├── HearWayCarAppService.kt    # CarAppService Session Provider
│   │   └── HearWayCarScreen.kt        # SurfaceCallback Canvas & NavTemplate
│   └── src/main/res/xml/automotive_app_desc.xml
├── backend/                           # Cloud FastAPI Consensus Backend
│   ├── main.py                        # FastAPI 2.0 Real-Time Sync API
│   ├── requirements.txt               # Dependencies (FastAPI, Uvicorn, SQLite)
│   └── hearway_server.db
└── build.gradle.kts                   # Root Gradle Configuration
```

---

## 7. Getting Started & Build Instructions

### Prerequisites
* **Android Studio**: Ladybug / Meerkat (2024.2+)
* **JDK**: Version 17 (`sourceCompatibility = JavaVersion.VERSION_17`)
* **Android SDK**: `compileSdk = 35`, `minSdk = 26`
* **Python**: 3.10+ (for running the optional FastAPI backend)

### 1. Build and Run the Android App
```bash
# Clone the repository
git clone https://github.com/aryanrajtiwari47-cell/HearWay.git
cd HearWay

# Compile all modules (:core, :auto, :app)
./gradlew :app:assembleDebug

# Install on a connected physical device or emulator
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Grant required runtime location permissions
adb shell pm grant com.quantamspark.hearway android.permission.ACCESS_FINE_LOCATION
adb shell pm grant com.quantamspark.hearway android.permission.ACCESS_COARSE_LOCATION
adb shell pm grant com.quantamspark.hearway android.permission.POST_NOTIFICATIONS

# Launch MainActivity
adb shell am start -n com.quantamspark.hearway/.MainActivity
```

### 2. Run the Indoor Auto-Drive Demo
Tap the **`▶ Auto-Drive`** button on the top highway header. The vehicle will smoothly glide along NH-5 at **68 km/h**, dynamically expanding the threat radar, triggering the upcoming hazard countdown, and firing the hands-free Indian English voice alert upon approaching the Gharuan flyover crest.

### 3. Run the FastAPI Backend Server
```bash
cd backend
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000 --reload
```

---

## 8. Intellectual Property & Academic Notice

This project embodies research on **Audio-First Spatial Co-Pilots, Passive In-Cabin IMU Anomaly Fusion, and Low-Latency Ephemeral V2V Beacons** for highway safety in developing transport networks. Prepared for evaluation, academic research, and Invention Disclosure Form (IDF) patent filing.

---

## 9. License

Proprietary / All Rights Reserved © 2026 Aryan Tiwari (`aryanrajtiwari47-cell`).
