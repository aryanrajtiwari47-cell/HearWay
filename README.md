# HearWay — Audio-First Highway Safety & V2V Telemetry Mesh

> **"HEAR 1ST — Eyes on the Highway. Ears on the Horizon."**

HearWay is a multi-module Android (`:core`, `:app`, `:auto`) and FastAPI highway safety prototype designed for Indian highway corridors (e.g., NH-5 Chandigarh–Kharar–Gharuan–Ludhiana). It combines offline-resilient corridor caching, orientation-independent IMU pothole detection, bilingual voice-to-tag NLU, and 4-tier priority audio alerts.

---

## 1. Module Architecture & Build Stack

- **Toolchain:** Android Gradle Plugin `8.5.2` | Kotlin `1.9.24` | JDK `17` | Min SDK `26` | Target SDK `35`
- **`:core` Module:** Location foreground service, Haversine & speed-adaptive geofence math (`150m`–`450m`), Room SQLite cache (v2 with non-destructive `MIGRATION_1_2`), 3D gravity-projected IMU listener, 4-tier `VoiceAlertManager`, bilingual `HandsFreeVoiceTagEngine`, and 50Hz CSV ML logger.
- **`:app` Module:** Modular Jetpack Compose MVVM UI (`Stage1RoutePreviewScreen`, `Stage2DrivingCockpitScreen`, `Stage3AlertsAndModals`) + 60-FPS MapLibre Native renderer.
- **`:auto` Module:** Native Android Auto `CarAppService` (`NavigationTemplate`) with distraction-safe `+1 Confirm` and `Voice Tag` steering-wheel actions.
- **`backend/`:** FastAPI + SQLite (`WAL` mode) server with per-device confirmation deduplication (`hazard_confirmations`), 7-day unverified TTL pruning, and 60-second ephemeral V2V beacons.

---

## 2. Implementation Status (Live vs. Debug-Gated Simulators)

To support both real highway testing and indoor classroom evaluations, HearWay cleanly separates production runtime logic from debug-only simulation helpers (`BuildConfig.DEBUG`):

| Capability | Status | Implementation Details |
| :--- | :--- | :--- |
| **3D Gravity-Normalized IMU Bump Detection** | **Live (Hardware)** | Projects `TYPE_LINEAR_ACCELERATION` & `TYPE_GYROSCOPE` onto the live `TYPE_GRAVITY` unit vector ($\vec{a} \cdot \hat{g}$), working regardless of phone cradle tilt. |
| **1-Vote-Per-Device Crowd Consensus** | **Live (DB + API)** | Enforces unique `(hazard_id, voter_hash)` constraints locally and in FastAPI SQLite so a single device cannot spoof multiple confirmations. |
| **4-Tier Priority Audio & Bilingual Voice NLU** | **Live (Hardware)** | Uses Android `TextToSpeech` + `AudioFocusRequest` ducking + `SpeechRecognizer` (`en-IN`) with deterministic English/Hindi/Hinglish parsing (*"khadda"*, *"breaker"*, *"paani"*, *"confirm"*). |
| **OSRM Routing, Photon Search & Weather Risk** | **Live (Public APIs + Offline Fallback)** | Queries Photon OSM geocoder, OSRM road-snapped geometry, and Open-Meteo precipitation API with automatic offline corridor fallbacks. |
| **Battery Thermal Watchdog (42°C Cutoff)** | **Live (Hardware)** | Monitors `ACTION_BATTERY_CHANGED` temperature and throttles high-drain tasks above `42.0°C`. |
| **DMS EAR/MAR & Indoor Auto-Drive** | **Prototype / Debug-Gated** | EAR/MAR geometric equations and thermal fallback are implemented and unit-tested; live CameraX MediaPipe landmark binding is scheduled in the ML Upgrade Recipe. Simulator triggers (`▶ [Debug] Drive`, `🗣️ [Debug] Voice Sim`) are compiled only in `BuildConfig.DEBUG`. |

---

## 3. Local Setup & Security Configuration

1. **Configure Local API Key (Never Commit Secrets):**
   Add the following to your untracked `local.properties` file:
   ```properties
   HEARWAY_API_KEY=your_local_dev_key_here
   HEARWAY_BASE_URL=http://10.0.2.2:8000/
   ```

2. **Start the FastAPI Backend:**
   ```bash
   cd backend
   export HEARWAY_API_KEY="your_local_dev_key_here"
   uvicorn main:app --host 0.0.0.0 --port 8000
   ```

3. **Run the Unit Test Suite (17 JUnit Tests):**
   ```bash
   ./gradlew :core:testDebugUnitTest
   ```
