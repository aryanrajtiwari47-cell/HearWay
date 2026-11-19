# HearWay Bug-Fix Receipt

**Date:** 2026-11-19  
**Scope:** Multi-module audit & remediation across `:core`, `:app`, `:auto`, and `backend/`

| # | Severity | Component / File | Root Cause | Fix Applied |
| :--- | :--- | :--- | :--- | :--- |
| **1** | **CRITICAL** | `core/.../dms/LiveCameraDmsAnalyzer.kt` | `startFrontCameraDms`, `bindCameraUseCaseIfCool`, and `analyze` only checked `isThermalThrottled`, keeping CameraX and ML Kit Face Detection running at 8 FPS even when DMS was toggled OFF or in 2-Wheeler Rider Mode. | Added `shouldCameraBeBound(telemetry)` gating CameraX binding and frame analysis on `!isThermalThrottled`, `fatigueLevel != CAMERA_DISABLED`, and `fatigueLevel != RIDER_MODE_DMS_SUSPENDED`, unbinding hardware immediately when inactive. |
| **2** | **HIGH** | `core/.../data/CorridorCacheRepository.kt` | `recordPassiveImuSuspensionJolt` marked brand-new hazards `isVerified = true` with `imuJoltCount = 2` on a single bump (bypassing 3-device consensus), and both report/IMU inserts set `isSyncedToCloud = true` before the network call succeeded (preventing `OfflineOutboxSyncWorker` retries on API failures). | New passive IMU jolts now insert with `imuJoltCount = 1` and `isVerified = false` to match backend consensus rules. Both `flagRealLifeOrCommunityHazard` and `recordPassiveImuSuspensionJolt` now write `isSyncedToCloud = false` and call `hazardDao.markHazardSyncedToCloud(hazardId)` only after the API call succeeds. |
| **3** | **HIGH** | `auto/.../HearWayCarSessionAndScreen.kt` | `onStop()` called `screenScope.cancel()`, permanently cancelling the `SupervisorJob` so returning to HearWay on Android Auto (`onStart()`) silently failed to resume GPS/hazard collectors. | Changed `onStop()` to `screenScope.coroutineContext.cancelChildren()` and moved `screenScope.cancel()` to `onDestroy()`. |
| **4** | **HIGH** | `core/.../location/HearWayLocationForegroundService.kt`, `core/.../security/SecurityAndModeManager.kt`, `app/.../HearWayViewModel.kt` | Foreground service ignored the user's Audio Alerts mute toggle and looped `speakHazardAlert(...)` across every hazard in radius on each GPS tick. | Persisted `audioAlertsEnabled` in `SecurityAndModeManager`, synced it from `HearWayViewModel`, and updated the foreground service to honor mute state and announce only the single closest hazard within the dynamic radar radius. |
| **5** | **MEDIUM** | `backend/main.py` | `GET /api/v1/corridor/sync` executed a `DELETE` write transaction (causing SQLite write locks on reads) and a full-table `SELECT * FROM hazards` scan on every sync call. | Added `idx_hazards_lat_lon` composite index, applied a lat/lon bounding-box `WHERE` pre-filter before Haversine refinement, and throttled stale unverified TTL pruning to at most once every 5 minutes. |

## Verification Command (Run Locally in Android Studio / Terminal)

```bash
./gradlew :core:testDebugUnitTest :app:assembleDebug
```
