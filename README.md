# HearWay: Audio-First Highway Safety Co-Pilot & V2V Telemetry Mesh

> **"HEAR 1ST: Eyes on the Highway. Ears on the Horizon."**

HearWay is an audio-first highway safety co-pilot and real-time vehicle-to-vehicle (V2V) telemetry mesh engineered for high-speed Indian highway corridors (such as the NH-5 Chandigarh - Kharar - Gharuan - Ludhiana route). Built with a multi-module Android architecture (`:core`, `:app`, `:auto`) and a resilient FastAPI backend, HearWay delivers predictive hazard defense without driver eye distraction.

---

## Visual Showcase & Live System Previews

| Full App Walkthrough | Live Tactical Driving Cockpit |
| :---: | :---: |
| <img src="docs/assets/hearway_walkthrough.gif" width="340" alt="HearWay Onboarding and Cockpit Walkthrough" /> | <img src="docs/assets/screen_cockpit_live.png" width="340" alt="Live MapLibre Navigation Cockpit" /> |
| *Fluid 9-slide M3 onboarding and animated vector transitions* | *MapLibre 60 FPS dark tactical night mode with NH-5 routing* |

---

## Key Highlights & Innovations

1. **Aegis Spatial Highway Radar:** Projects a live 500-meter predictive hazard defense bubble around the vehicle, dynamically filtering road anomalies using speed-adaptive geofences and bearing vectors.
2. **Zero-Touch 50 Hz Gravity-Normalized IMU:** Detects crater potholes and lethal road dips automatically using linear acceleration projected onto the gravity vector ($\vec{a} \cdot \hat{g}$), remaining 100% orientation-independent regardless of phone cradle angle.
3. **V2V Emergency Braking Relay (AIS-230 Compatible):** Broadcasts sub-1.2-second peer warning beacons to trailing vehicles within 500 meters during sudden emergency braking events.
4. **4-Pillar Truth Consensus Engine:** Stops road report spam via a weighted anti-Sybil arbitration score ($C \ge 0.70$) combining community confirmations, OpenStreetMap metadata, passive IMU telemetry jolts, and ghost-braking logs.
5. **Bilingual Voice Co-Pilot (Hindi / English / Hinglish):** Enables hands-free hazard reporting and confirmation using natural voice triggers (*"khadda"*, *"breaker"*, *"paani"*, *"accident"*, *"confirm"*).
6. **Dual Cockpit Profiles (4W Car vs. 2W Motorcycle):** Dynamically adjusts lean-angle threshold physics, helmet Bluetooth audio routing, high-contrast touch targets, and Driver Monitoring System (DMS) camera parameters.
7. **Zero-Cellular Corridor Pre-Caching:** Automatically pre-caches highway corridors into an on-device SQLite Room database, ensuring alerts never drop in cellular dead zones.

---

## Core Engineering Pillars

### 1. Aegis Spatial Highway Radar (500m Predictive Bubble)

HearWay continuously monitors highway hazards ahead of your vehicle. The radar filters out hazards behind the vehicle or in oncoming lanes using a directional bearing threshold ($|\theta_{\text{bearing}} - \theta_{\text{target}}| \le 45^\circ$).

<p align="center">
  <img src="docs/assets/aegis_spatial_radar.gif" width="420" alt="Aegis Spatial Highway Radar Simulation" />
</p>

The spatial alert geofence radius scales dynamically based on cruising velocity:

$$R_{\text{alert}}(v) = R_{\text{base}} + v \cdot \Delta t_{\text{reaction}}$$

Where:
- $R_{\text{base}} = 150 \text{ m}$ (urban / heavy congestion baseline)
- $v = \text{Current vehicle velocity in m/s}$
- $\Delta t_{\text{reaction}} = 3.2 \text{ seconds (safe driver reaction window)}$
- Maximum geofence cap: $R_{\text{max}} = 450 \text{ m}$ to $500 \text{ m}$ at $100 \text{ km/h}$

---

### 2. Zero-Touch 50 Hz Gravity-Projected IMU Telemetry

Existing pothole detection tools fail when smartphones are placed in angled car mounts or motorcycle handlebar grips. HearWay solves this by calculating the dot product of the linear acceleration vector with the normalized gravity unit vector:

$$a_{\text{vertical}} = \vec{a}_{\text{linear}} \cdot \hat{g} = \vec{a}_{\text{linear}} \cdot \frac{\vec{g}}{\|\vec{g}\|}$$

<p align="center">
  <img src="docs/assets/imu_telemetry_wave.gif" width="560" alt="IMU Seismic Telemetry Waveform" />
</p>

| Metric | Threshold | Classification |
| :--- | :--- | :--- |
| **Normal Pavement Noise** | $|a_{\text{vertical}}| < 0.8\text{g}$ | Baseline highway surface |
| **Expansion Joint / Minor Bump** | $0.8\text{g} \le |a_{\text{vertical}}| < 2.0\text{g}$ | Low-priority surface vibration |
| **P1 Crater Pothole Impact** | $|a_{\text{vertical}}| \ge 2.0\text{g}$ | Severe hazard: Triggers 1D-CNN temporal verification |
| **Speed Breaker Compression** | Multi-phase $\pm 1.4\text{g}$ | Verified Speed Breaker signature |

---

### 3. V2V Emergency Braking Relay (AIS-230 Compatible)

When lead vehicle Car A experiences severe deceleration ($\Delta v \ge -20 \text{ km/h/s}$), HearWay generates an instant encrypted peer beacon relayed to trailing Car B in under 1.2 seconds, well before the driver can visually register brake lights through fog or heavy traffic.

<p align="center">
  <img src="docs/assets/v2v_emergency_braking.gif" width="340" alt="V2V Emergency Braking Relay" />
</p>

#### Technical Specifications of V2V Relay:
- **Relay Latency:** $< 1200 \text{ ms}$ end-to-end.
- **Relay Range:** Up to $500 \text{ m}$ omnidirectional mesh radius.
- **Ephemeral TTL:** 60-second self-clearing window to prevent stale warnings.
- **Alert Protocol:** Priority 1 (P1) immediate audio chime accompanied by dual-stage haptic vibration.

---

### 4. 4-Pillar Truth Consensus Engine

To eliminate fake reports, spam, and vandalism, HearWay requires all road anomalies to achieve a 70% consensus confidence score before promoting an alert to high-priority audio:

$$C_{\text{hazard}} = 0.35 \cdot V_{\text{votes}} + 0.30 \cdot P_{\text{OSM}} + 0.20 \cdot I_{\text{IMU}} + 0.15 \cdot B_{\text{V2V}}$$

| Pillar | Weight | Verification Vector |
| :--- | :--- | :--- |
| **Pillar 1: Community Confirmations** | **35%** | $\ge 3$ distinct authenticated drivers confirm anomaly (+1 vote) |
| **Pillar 2: OpenStreetMap Verification** | **30%** | Cross-matched against OSM road surface tags and highway nodes |
| **Pillar 3: Passive IMU Suspension Jolts** | **20%** | Corroborating $>2.0\text{g}$ vertical accelerometer spike detected |
| **Pillar 4: Ghost-Braking Telemetry** | **15%** | Historical deceleration patterns logged at the identical coordinate |

#### Anti-Sybil Defense:
Every confirmation is bound to a one-way cryptographic device hash $\text{SHA-256}(\text{HardwareID} + \text{Salt})$. The SQLite backend enforces a strict `UNIQUE(hazard_id, voter_hash)` constraint, making it impossible for a single device to manipulate trust scores.

---

### 5. 4-Tier Audio Priority & Bilingual Voice NLU

HearWay strictly implements audio ducking via Android `AudioFocusRequest`. Visual alerts are supplementary; sound and spoken voice take precedence:

| Priority Tier | Trigger Condition | Audio Delivery | Visual Action |
| :--- | :--- | :--- | :--- |
| **P1 Critical** | Sudden V2V Hard Brake / Unlit P1 Crater ($<150\text{m}$) | High-urgency alert tone + spoken hazard warning | Full-screen Zero-Glare red banner |
| **P2 Warning** | Speed Breaker / Surface Anomaly ($300\text{m}$) | Directional prompt with chime | Floating caution card |
| **P3 Advisory** | Toll Plaza / Heavy Fog / Congestion ($800\text{m}$) | Calm bilingual speech alert | Subtitle prompt in HUD bar |
| **P4 Passive** | Corridor Pre-Cache Sync / Offline DB update | Silent / subtle audio tick | Status pill notification |

#### Bilingual NLU Lexicon (SpeechRecognizer `en-IN`):
- **Hindi / Hinglish Triggers:** *"Khadda"* (Pothole), *"Breaker"* (Speed Breaker), *"Paani"* (Waterlogging), *"Gaadi kharab"* (Broken-down vehicle).
- **Confirmation Triggers:** *"Confirm"*, *"Haan hai"*, *"Plus one"*, *"Clear"* (Report cleared).

---

### 6. Dual Cockpit Profiles: 4W Car vs. 2W Motorcycle

The driving cockpit adapts dynamically to the selected vehicle profile:

| Characteristic | 4W Passenger Car Profile | 2W Motorcycle Rider Profile |
| :--- | :--- | :--- |
| **Lean-Angle Gyro Filter** | Flat chassis assumption | Real-time roll compensation up to $45^\circ$ |
| **UI Touch Targets** | Standard 48 dp interactive pills | High-contrast 64 dp glove-safe touch zones |
| **Audio Channel** | Car speakers / Android Auto | Single-earbud helmet Bluetooth mono profile |
| **Camera DMS** | Active face landmark drowsiness analysis | Auto-disabled to conserve battery on handlebars |

---

## 9-Slide Material 3 Fluid Onboarding Walkthrough

The onboarding sequence guides new drivers through HearWay's architecture with edge-to-edge fluid backdrops, animated vector scenes, and interactive sandbox demos:

| Slide 1: Aegis Radar | Slide 2: 4-Pillar Consensus | Slide 3: IMU Telemetry |
| :---: | :---: | :---: |
| <img src="docs/assets/screen_slide1_radar.png" width="240" /> | <img src="docs/assets/screen_slide2_consensus.png" width="240" /> | <img src="docs/assets/screen_slide3_imu.png" width="240" /> |
| *Cobalt Glow: 500m bubble* | *Emerald Glow: Anti-Sybil check* | *Amber Glow: 50 Hz sensors* |

| Slide 4: V2V Relay | Slide 9: Privacy & Ignition | Settings & Controls |
| :---: | :---: | :---: |
| <img src="docs/assets/screen_slide4_v2v.png" width="240" /> | <img src="docs/assets/screen_slide9_privacy.png" width="240" /> | <img src="docs/assets/screen_settings.png" width="240" /> |
| *Crimson Glow: 1.2s peer mesh* | *Obsidian Glow: Volatile RAM only* | *Vehicle profiles & tour replay* |

---

## Software Architecture & Multi-Module Breakdown

```
HearWay/
├── app/                              # Presentation & Cockpit Module
│   ├── src/main/java/.../ui/
│   │   ├── screens/
│   │   │   ├── Stage0OnboardingScreen.kt      # 9-Slide full-bleed fluid walkthrough
│   │   │   ├── Stage1RoutePreviewScreen.kt    # OSRM route preview & corridor pre-caching
│   │   │   ├── Stage2DrivingCockpitScreen.kt  # 60 FPS MapLibre cockpit & HUD
│   │   │   ├── Stage3AlertsAndModals.kt       # Zero-glare critical alert sheets
│   │   │   └── DemoSimulationLabScreen.kt     # Indoor testing & scenario triggers
│   │   ├── viewmodel/HearWayViewModel.kt      # Central StateFlow reactive engine
│   │   └── MainActivity.kt                    # SingleTop activity & PathMeasure splash
│   └── proguard-rules.pro                     # R8 shrinking & native JNI keep rules
├── core/                             # Core Business Logic & Algorithms
│   ├── src/main/java/.../core/
│   │   ├── data/local/                        # Room SQLite DB & DAOs (v2 schema)
│   │   ├── location/                          # Foreground service & geofencing
│   │   ├── sensor/                            # 50 Hz gravity-projected IMU listener
│   │   ├── voice/                             # Bilingual TTS & voice tag recognizer
│   │   └── network/                           # Retrofit API clients & security interceptor
├── auto/                             # Android Auto Head-Unit Integration
│   └── src/main/java/.../auto/                # CarAppService & NavigationTemplate
└── backend/                          # Production REST & WebSocket Backend
    ├── main.py                                # FastAPI application & WAL SQLite engine
    ├── database.py                            # Auto-migration & cleanup routines
    └── test_backend.py                        # Comprehensive test suite
```

---

## Data Flow Architecture

```mermaid
sequenceDiagram
    autonumber
    actor Driver as Highway Driver
    participant App as Android Client (:core / :app)
    participant Sensors as 50Hz IMU / GPS
    participant Room as Local Room SQLite DB
    participant API as FastAPI Backend (Render)
    participant Peers as Nearby V2V Vehicles

    Sensors->>App: Stream (Lat, Lon, Heading, a_vert)
    App->>Room: Query cached hazards in 500m geofence
    alt Hazard in critical path
        Room-->>App: Hazard entity (Confidence >= 70%)
        App->>Driver: Trigger P1/P2 Audio Alert + Haptic Pulse
    end

    alt Pothole Impact (a_vert >= 2.0g)
        Sensors->>App: 2.8g vertical shock detected
        App->>Room: Record local candidate pin
        App->>API: POST /hazards (Pothole, G-Force, Hash)
        API->>API: Deduplicate & update 4-Pillar consensus
    end

    alt Emergency Hard Brake (v_decel >= 20 km/h/s)
        Sensors->>App: Hard deceleration event
        App->>API: POST /v2v/beacon (Emergency Brake, 60s TTL)
        API->>Peers: Fan-out 1.2s ephemeral beacon to trailing cars
        Peers->>Driver: Immediate audio chime: "Hard braking 45m ahead"
    end
```

---

## Live Backend API Specifications

The production backend is deployed on Render at:
**`https://hearway.onrender.com/`**

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/health` | Healthcheck and server timestamp (Returns `200 OK`) |
| `GET` | `/hazards?min_lat=...&max_lon=...` | Bounding-box query for corridor pre-caching |
| `POST` | `/hazards` | Submit new hazard with cryptographic device hash |
| `POST` | `/hazards/confirm` | Record +1 community vote (enforces 1 vote per device) |
| `POST` | `/v2v/beacon` | Broadcast 60-second ephemeral V2V safety mesh beacon |
| `GET` | `/v2v/active?lat=...&lon=...` | Fetch active V2V peer warnings within 500 m |

---

## Getting Started & Development Setup

### Prerequisites
- **JDK:** Version 17 (Adoptium / Eclipse Temurin recommended)
- **Android SDK:** Compile SDK `35`, Min SDK `26`, Target SDK `35`
- **Gradle:** Version `8.5.2` (AGP `8.5.2`)

### 1. Clone Repository & Setup Secrets
```bash
git clone https://github.com/aryanrajtiwari47-cell/HearWay.git
cd HearWay
```

Configure your `local.properties` file in the project root:
```properties
HEARWAY_API_KEY="83334bc55da687cc1801d9fbb701a1433a6d2d089c72c87d6c5ff66ae60e8568"
HEARWAY_BASE_URL="https://hearway.onrender.com/"
HEARWAY_BACKEND_URL="https://hearway.onrender.com/"
```

### 2. Run Comprehensive Unit Tests
```bash
export JAVA_HOME="/path/to/jdk-17"
./gradlew :core:testDebugUnitTest :app:testDebugUnitTest
```

### 3. Build & Install Release APK
```bash
./gradlew :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

---

## Verification & Safety Compliance

- **Battery Thermal Watchdog:** Automatically suspends high-drain background camera analysis if the device battery temperature exceeds $42.0^\circ\text{C}$ (`Intent.ACTION_BATTERY_CHANGED`).
- **RAM-Only DMS Face Analysis:** Facial landmarks and drowsiness metrics are processed entirely in volatile RAM using on-device ML Kit pipelines. No image buffers are ever saved to disk or transmitted over the network.
- **16 KB Page Size Alignment:** Certified compatible with Android 15 and 16 page-size standards.

---

## License & Ownership

HearWay is an engineering prototype designed and maintained by the HearWay engineering team. All rights reserved.
