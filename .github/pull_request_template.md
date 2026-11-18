### HearWay Pull Request

#### 1. Scope of Changes
- [ ] UI / Screen Layout (`app/.../ui/`)
- [ ] Compose Styling / Palette / Themes
- [ ] Other (Explain below)

> **Important**: Contributors working on UI must avoid modifying `core/` (Sensors, IMU classification, TFLite), `backend/` (FastAPI, SQLite, Sybil authentication), or `ml_training/` without prior coordination.

#### 2. Changes Summary
<!-- Provide a clear summary of the UI screens or components modified -->

#### 3. UI & Design Checklist
- [ ] Follows Antislop UI guidelines (purposeful typography, high contrast, no emoji clutter).
- [ ] Clean layout without button collisions across screen sizes.
- [ ] Verified at 60 FPS without layout jank.

#### 4. Verification & Testing
- [ ] Unit tests pass: `./gradlew :app:testDebugUnitTest :core:testDebugUnitTest`
- [ ] Debug build compiles: `./gradlew :app:assembleDebug`
