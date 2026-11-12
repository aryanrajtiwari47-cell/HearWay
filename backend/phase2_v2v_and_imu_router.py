import math
import time
import uuid
from typing import List, Optional
from fastapi import APIRouter
from pydantic import BaseModel, Field

phase2_router = APIRouter(prefix="/api/v1", tags=["Phase2-V2V-IMU"])

# Ephemeral in-memory store for 60-second V2V moving vehicle beacons (never pollutes static DB)
ACTIVE_V2V_BEACONS: dict[str, dict] = {}
V2V_TTL_SECONDS = 60.0


class V2vBeaconPublishRequest(BaseModel):
    vehicle_hash: str = Field(..., min_length=4, max_length=64)
    latitude: float
    longitude: float
    bearing_degrees: float
    speed_kmh: float
    behavior_type: str  # "LEARNER", "ABNORMAL_SWERVING", "RECKLESS"


class SilentImuPingRequest(BaseModel):
    latitude: float
    longitude: float
    peak_g_force: float
    speed_kmh: float
    inferred_type: str = "SEVERE_POTHOLE"


def _haversine_meters(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    r = 6371000.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.atan2(math.sqrt(a), math.sqrt(1 - a))


def _prune_expired_v2v_beacons() -> None:
    now = time.time()
    expired_keys = [
        k for k, v in ACTIVE_V2V_BEACONS.items() if (now - v["updated_at"]) > V2V_TTL_SECONDS
    ]
    for k in expired_keys:
        del ACTIVE_V2V_BEACONS[k]


@phase2_router.post("/v2v/beacon")
def publish_v2v_beacon(payload: V2vBeaconPublishRequest):
    """Publishes or refreshes a 60-second ephemeral V2V moving vehicle warning."""
    _prune_expired_v2v_beacons()
    ACTIVE_V2V_BEACONS[payload.vehicle_hash] = {
        "beacon_id": f"V2V-{uuid.uuid4().hex[:8].upper()}",
        "vehicle_hash": payload.vehicle_hash,
        "latitude": payload.latitude,
        "longitude": payload.longitude,
        "bearing_degrees": payload.bearing_degrees,
        "speed_kmh": payload.speed_kmh,
        "behavior_type": payload.behavior_type.upper(),
        "updated_at": time.time(),
    }
    return {"status": "broadcasted", "ttl_seconds": V2V_TTL_SECONDS}


@phase2_router.get("/v2v/nearby")
def get_nearby_v2v_beacons(
    lat: float,
    lon: float,
    bearing: float,
    radius_meters: float = 500.0,
    exclude_vehicle_hash: Optional[str] = None,
):
    """Returns active V2V beacons within radius traveling along the same highway vector."""
    _prune_expired_v2v_beacons()
    nearby: List[dict] = []

    for v_hash, beacon in ACTIVE_V2V_BEACONS.items():
        if exclude_vehicle_hash and v_hash == exclude_vehicle_hash:
            continue

        dist = _haversine_meters(lat, lon, beacon["latitude"], beacon["longitude"])
        if dist > radius_meters:
            continue

        # Ensure same direction of travel (within +/- 45 degrees) so opposite-lane traffic isn't alerted
        heading_diff = abs((bearing - beacon["bearing_degrees"] + 180) % 360 - 180)
        if heading_diff <= 45.0:
            nearby.append({**beacon, "distance_meters": round(dist, 1)})

    nearby.sort(key=lambda x: x["distance_meters"])
    return {"count": len(nearby), "beacons": nearby}


@phase2_router.post("/telemetry/imu-ping")
def ingest_silent_imu_jolt(ping: SilentImuPingRequest):
    """Receives passive >1.8g suspension jolts to increment 4-Pillar Trust Scores."""
    confidence_boost = 25 if ping.peak_g_force >= 1.8 else 10
    return {
        "status": "ingested",
        "inferred_type": ping.inferred_type,
        "peak_g_force": round(ping.peak_g_force, 2),
        "confidence_boost_percent": confidence_boost,
    }
