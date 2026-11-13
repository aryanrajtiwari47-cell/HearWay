import hashlib
import math
import os
import sqlite3
import time
import uuid
from typing import List, Optional
from fastapi import APIRouter, Depends, Header, HTTPException, status
from pydantic import BaseModel, Field

phase2_router = APIRouter(prefix="/api/v1", tags=["Phase2-V2V-IMU"])

DB_PATH = os.environ.get("HEARWAY_DB_PATH", "hearway_server.db")
ACTIVE_V2V_BEACONS: dict[str, dict] = {}
V2V_TTL_SECONDS = 60.0


def verify_api_key(x_hearway_key: str = Header(default="")) -> str:
    expected = os.environ.get("HEARWAY_API_KEY", "DEV_LOCAL_ONLY_KEY_DO_NOT_USE_IN_PROD")
    if not x_hearway_key or x_hearway_key != expected:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid or missing X-HearWay-Key header",
        )
    return x_hearway_key


class V2vBeaconPublishRequest(BaseModel):
    vehicle_hash: str = Field(..., min_length=4, max_length=64)
    latitude: float = Field(..., ge=-90.0, le=90.0)
    longitude: float = Field(..., ge=-180.0, le=180.0)
    bearing_degrees: float = Field(..., ge=0.0, le=360.0)
    speed_kmh: float = Field(..., ge=0.0, le=240.0)
    behavior_type: str = Field(..., min_length=3, max_length=32)
    is_visible: bool = Field(default=True)


class SilentImuPingRequest(BaseModel):
    device_hash: str = Field(default="anon_device", min_length=4, max_length=64)
    latitude: float = Field(..., ge=-90.0, le=90.0)
    longitude: float = Field(..., ge=-180.0, le=180.0)
    peak_g_force: float = Field(..., ge=1.2, le=8.0)
    speed_kmh: float = Field(..., ge=15.0, le=220.0)
    inferred_type: str = "SEVERE_POTHOLE"
    highway_code: str = "NH-5"


def _spatial_hash(lat: float, lon: float) -> str:
    grid_lat = round(lat, 4)
    grid_lon = round(lon, 4)
    digest = hashlib.sha256(f"{grid_lat:.4f}:{grid_lon:.4f}".encode()).hexdigest()[:10].upper()
    return f"HW-{digest}"


def _haversine_meters(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    r = 6371000.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.atan2(math.sqrt(a), math.sqrt(1 - a))


def _prune_expired_v2v_beacons() -> None:
    now = time.time()
    expired = [
        k for k, v in ACTIVE_V2V_BEACONS.items() if (now - v["updated_at"]) > V2V_TTL_SECONDS
    ]
    for k in expired:
        del ACTIVE_V2V_BEACONS[k]


@phase2_router.post("/v2v/beacon", dependencies=[Depends(verify_api_key)])
def publish_v2v_beacon(payload: V2vBeaconPublishRequest):
    """
    Publishes or removes a live V2V vehicle beacon based on the driver's Settings visibility toggle.
    """
    _prune_expired_v2v_beacons()
    if not payload.is_visible or payload.behavior_type.upper() == "HIDDEN":
        ACTIVE_V2V_BEACONS.pop(payload.vehicle_hash, None)
        return {"status": "visibility_off_removed", "ttl_seconds": 0}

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


@phase2_router.delete("/v2v/beacon/{vehicle_hash}", dependencies=[Depends(verify_api_key)])
def delete_v2v_beacon(vehicle_hash: str):
    """Explicitly removes a vehicle from the live mesh."""
    ACTIVE_V2V_BEACONS.pop(vehicle_hash, None)
    return {"status": "removed", "vehicle_hash": vehicle_hash}


@phase2_router.get("/v2v/nearby", dependencies=[Depends(verify_api_key)])
def get_nearby_v2v_beacons(
    lat: float,
    lon: float,
    bearing: float,
    radius_meters: float = 500.0,
    exclude_vehicle_hash: Optional[str] = None,
):
    """Returns all visible peer vehicles within radius traveling along the same highway direction."""
    _prune_expired_v2v_beacons()
    nearby: List[dict] = []

    for v_hash, beacon in ACTIVE_V2V_BEACONS.items():
        if exclude_vehicle_hash and v_hash == exclude_vehicle_hash:
            continue

        dist = _haversine_meters(lat, lon, beacon["latitude"], beacon["longitude"])
        if dist > radius_meters:
            continue

        heading_diff = abs((bearing - beacon["bearing_degrees"] + 180) % 360 - 180)
        if heading_diff <= 45.0:
            nearby.append({**beacon, "distance_meters": round(dist, 1)})

    nearby.sort(key=lambda x: x["distance_meters"])
    return {"count": len(nearby), "beacons": nearby}


@phase2_router.post("/telemetry/imu-ping", dependencies=[Depends(verify_api_key)])
def ingest_silent_imu_jolt(ping: SilentImuPingRequest):
    """
    Permanent road surface hazard ingestion: ALWAYS active regardless of V2V vehicle visibility toggle.
    """
    hazard_id = _spatial_hash(ping.latitude, ping.longitude)
    now_ms = int(time.time() * 1000)
    severity = "CRITICAL" if ping.peak_g_force >= 2.1 else "HIGH"

    with sqlite3.connect(DB_PATH, timeout=10.0) as conn:
        conn.row_factory = sqlite3.Row
        cur = conn.cursor()
        cur.execute("SELECT imu_jolt_count, confirmations_count FROM hazards WHERE hazard_id = ?", (hazard_id,))
        row = cur.fetchone()

        if row is None:
            imu_count = 1
            conf_count = 1
            is_verified = 1 if imu_count >= 3 else 0
            desc = f"Passive IMU {ping.peak_g_force:.2f}g Jolt at {int(ping.speed_kmh)} km/h"
            cur.execute(
                """
                INSERT INTO hazards (
                    hazard_id, latitude, longitude, highway_code, hazard_type,
                    severity, description, confirmations_count, imu_jolt_count,
                    is_verified, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    hazard_id,
                    ping.latitude,
                    ping.longitude,
                    ping.highway_code,
                    ping.inferred_type,
                    severity,
                    desc,
                    conf_count,
                    imu_count,
                    is_verified,
                    now_ms,
                ),
            )
        else:
            imu_count = int(row["imu_jolt_count"]) + 1
            conf_count = int(row["confirmations_count"])
            is_verified = 1 if (imu_count >= 2 or conf_count >= 3) else 0
            cur.execute(
                """
                UPDATE hazards
                SET imu_jolt_count = ?, is_verified = ?, updated_at = ?
                WHERE hazard_id = ?
                """,
                (imu_count, is_verified, now_ms, hazard_id),
            )
        conn.commit()

    return {
        "status": "persisted",
        "hazard_id": hazard_id,
        "imu_jolt_count": imu_count,
        "is_verified": bool(is_verified),
    }
