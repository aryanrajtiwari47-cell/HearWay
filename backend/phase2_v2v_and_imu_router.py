import hashlib
import hmac
import logging
import math
import os
import secrets
import sqlite3
import time
import uuid
from typing import List, Optional
from fastapi import APIRouter, Depends, Header, HTTPException, Request, status
from pydantic import BaseModel, Field

logger = logging.getLogger("hearway.security")
logging.basicConfig(level=logging.INFO)

phase2_router = APIRouter(prefix="/api/v1", tags=["Phase2-V2V-IMU"])

DB_PATH = os.environ.get("HEARWAY_DB_PATH", "hearway_server.db")
ACTIVE_V2V_BEACONS: dict[str, dict] = {}
V2V_TTL_SECONDS = 60.0

FORBIDDEN_DEFAULT_KEYS = {
    "",
    "hw_live_cu_dti_2026_secret_key_99x",
    "DEV_LOCAL_ONLY_KEY_DO_NOT_USE_IN_PROD",
    "REPLACE_WITH_OPENSSL_RAND_HEX_32",
}


def get_required_api_key() -> str:
    configured = os.environ.get("HEARWAY_API_KEY", "").strip()
    if configured in FORBIDDEN_DEFAULT_KEYS or len(configured) < 16:
        raise RuntimeError(
            "FATAL: HEARWAY_API_KEY environment variable is unset or insecure. "
            "Generate a strong key with `openssl rand -hex 32` before starting the server."
        )
    return configured


def verify_api_key(
    request: Request,
    x_hearway_key: str = Header(default="", alias="X-HearWay-Key"),
) -> str:
    expected = get_required_api_key()
    client_host = request.client.host if request.client else "unknown"
    if not x_hearway_key or not secrets.compare_digest(x_hearway_key, expected):
        logger.warning("Unauthorized API request rejected from IP=%s path=%s", client_host, request.url.path)
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid or missing X-HearWay-Key header",
        )
    return x_hearway_key


def compute_server_bound_identity(request: Request, client_token: str) -> str:
    """
    Computes a server-side HMAC voter/device key.
    For persistent app tokens (TOK-...), hashes the token alone so Indian 4G/5G CGNAT
    IP handoffs mid-drive do not break 1-vote-per-device deduplication. Falls back to
    binding client IP when the caller is anonymous.
    """
    secret = os.environ.get("HEARWAY_VOTER_HMAC_SECRET", get_required_api_key()).encode("utf-8")
    sanitized_token = client_token.strip()[:64]
    if sanitized_token and not sanitized_token.startswith("anon_"):
        raw = f"tok:{sanitized_token}".encode("utf-8")
    else:
        client_ip = request.client.host if request.client else "0.0.0.0"
        raw = f"ip:{client_ip}:{sanitized_token}".encode("utf-8")
    return hmac.new(secret, raw, hashlib.sha256).hexdigest()[:24]


def find_nearby_cluster_hazard_id(
    cur: sqlite3.Cursor,
    lat: float,
    lon: float,
    radius_meters: float = 20.0,
) -> Optional[str]:
    """Finds the closest existing hazard within radius_meters to prevent grid-boundary duplicates."""
    lat_delta = radius_meters / 111_320.0
    cos_lat = max(0.01, math.cos(math.radians(lat)))
    lon_delta = radius_meters / (111_320.0 * cos_lat)
    cur.execute(
        """
        SELECT hazard_id, latitude, longitude
        FROM hazards
        WHERE latitude BETWEEN ? AND ?
          AND longitude BETWEEN ? AND ?
        """,
        (lat - lat_delta, lat + lat_delta, lon - lon_delta, lon + lon_delta),
    )
    closest_id: Optional[str] = None
    closest_dist = radius_meters + 1.0
    for row in cur.fetchall():
        dist = _haversine_meters(lat, lon, row["latitude"], row["longitude"])
        if dist <= radius_meters and dist < closest_dist:
            closest_dist = dist
            closest_id = row["hazard_id"]
    return closest_id


class V2vBeaconPublishRequest(BaseModel):
    ephemeral_v2v_id: Optional[str] = Field(default=None, max_length=64)
    vehicle_hash: Optional[str] = Field(default=None, max_length=64)
    latitude: float = Field(..., ge=-90.0, le=90.0)
    longitude: float = Field(..., ge=-180.0, le=180.0)
    bearing_degrees: float = Field(..., ge=0.0, le=360.0)
    speed_kmh: float = Field(..., ge=0.0, le=240.0)
    behavior_type: str = Field(..., min_length=3, max_length=32)
    is_visible: bool = Field(default=False)


class SilentImuPingRequest(BaseModel):
    device_token: Optional[str] = Field(default=None, max_length=64)
    device_hash: Optional[str] = Field(default=None, max_length=64)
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


def _initial_bearing_degrees(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    dlon = math.radians(lon2 - lon1)
    x = math.sin(dlon) * math.cos(phi2)
    y = math.cos(phi1) * math.sin(phi2) - math.sin(phi1) * math.cos(phi2) * math.cos(dlon)
    return (math.degrees(math.atan2(x, y)) + 360.0) % 360.0


def _relative_position(listener_bearing: float, bearing_to_peer: float) -> str:
    angle_diff = abs((listener_bearing - bearing_to_peer + 180.0) % 360.0 - 180.0)
    if angle_diff <= 75.0:
        return "AHEAD"
    if angle_diff >= 105.0:
        return "BEHIND"
    return "ADJACENT"


def _prune_expired_v2v_beacons() -> None:
    now = time.time()
    expired = [
        k for k, v in ACTIVE_V2V_BEACONS.items() if (now - v["updated_at"]) > V2V_TTL_SECONDS
    ]
    for k in expired:
        del ACTIVE_V2V_BEACONS[k]


@phase2_router.post("/v2v/beacon", dependencies=[Depends(verify_api_key)])
def publish_v2v_beacon(payload: V2vBeaconPublishRequest):
    """Publishes or removes an ephemeral V2V beacon using a rotating session ID (decoupled from voting ID)."""
    _prune_expired_v2v_beacons()
    v_id = payload.ephemeral_v2v_id or payload.vehicle_hash or f"V2V-{uuid.uuid4().hex[:8].upper()}"
    if not payload.is_visible or payload.behavior_type.upper() == "HIDDEN":
        ACTIVE_V2V_BEACONS.pop(v_id, None)
        return {"status": "visibility_off_removed", "ttl_seconds": 0}

    behavior_upper = payload.behavior_type.upper()
    ACTIVE_V2V_BEACONS[v_id] = {
        "beacon_id": f"V2V-{uuid.uuid4().hex[:8].upper()}",
        "vehicle_hash": v_id,
        "latitude": payload.latitude,
        "longitude": payload.longitude,
        "bearing_degrees": payload.bearing_degrees,
        "speed_kmh": payload.speed_kmh,
        "behavior_type": behavior_upper,
        "braking": behavior_upper == "HARD_BRAKE",
        "bsm_schema": "AIS-230-D2",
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
    exclude_v2v_id: Optional[str] = None,
    exclude_vehicle_hash: Optional[str] = None,
):
    _prune_expired_v2v_beacons()
    nearby: List[dict] = []
    excluded = exclude_v2v_id or exclude_vehicle_hash

    for v_id, beacon in ACTIVE_V2V_BEACONS.items():
        if excluded and v_id == excluded:
            continue

        dist = _haversine_meters(lat, lon, beacon["latitude"], beacon["longitude"])
        if dist > radius_meters:
            continue

        heading_diff = abs((bearing - beacon["bearing_degrees"] + 180.0) % 360.0 - 180.0)
        # Allow same-direction traffic (<= 45 deg), or stationary test devices (< 5 km/h)
        if heading_diff > 45.0 and beacon["speed_kmh"] >= 5.0:
            continue

        bearing_to_peer = _initial_bearing_degrees(lat, lon, beacon["latitude"], beacon["longitude"])
        rel_pos = "AHEAD" if dist < 8.0 else _relative_position(bearing, bearing_to_peer)
        behavior = beacon["behavior_type"]

        # Only alert on vehicles behind you if they are RECKLESS approaching rapidly
        if rel_pos == "BEHIND" and behavior != "RECKLESS":
            continue

        nearby.append(
            {
                **beacon,
                "distance_meters": round(dist, 1),
                "relative_position": rel_pos,
            }
        )

    priority_rank = {
        "HARD_BRAKE": 0,
        "RECKLESS": 1,
        "ABNORMAL_SWERVING": 2,
        "LEARNER": 3,
        "VISIBLE_VEHICLE": 4,
    }
    nearby.sort(key=lambda x: (priority_rank.get(x["behavior_type"], 5), x["distance_meters"]))
    return {"count": len(nearby), "beacons": nearby}


@phase2_router.post("/telemetry/imu-ping", dependencies=[Depends(verify_api_key)])
def ingest_silent_imu_jolt(ping: SilentImuPingRequest, request: Request):
    """
    Enforces 1 IMU ping per unique device per hazard. Requires >= 3 distinct devices
    (either IMU pings or confirmations) before marking a hazard as verified.
    """
    raw_token = ping.device_token or ping.device_hash or "anon_device"
    device_key = compute_server_bound_identity(request, raw_token)
    now_ms = int(time.time() * 1000)
    severity = "CRITICAL" if ping.peak_g_force >= 2.1 else "HIGH"

    with sqlite3.connect(DB_PATH, timeout=10.0) as conn:
        conn.row_factory = sqlite3.Row
        cur = conn.cursor()
        hazard_id = (
            find_nearby_cluster_hazard_id(cur, ping.latitude, ping.longitude, radius_meters=20.0)
            or _spatial_hash(ping.latitude, ping.longitude)
        )

        cur.execute(
            "INSERT OR IGNORE INTO hazard_imu_pings (hazard_id, device_key, pinged_at) VALUES (?, ?, ?)",
            (hazard_id, device_key, now_ms),
        )
        cur.execute("SELECT COUNT(*) AS cnt FROM hazard_imu_pings WHERE hazard_id = ?", (hazard_id,))
        unique_imu_devices = int(cur.fetchone()["cnt"])

        cur.execute("SELECT confirmations_count FROM hazards WHERE hazard_id = ?", (hazard_id,))
        row = cur.fetchone()

        if row is None:
            is_verified = 0  # Brand-new hazard is NEVER verified after a single jolt
            desc = f"Passive IMU {ping.peak_g_force:.2f}g Jolt at {int(ping.speed_kmh)} km/h"
            cur.execute(
                """
                INSERT INTO hazards (
                    hazard_id, latitude, longitude, highway_code, hazard_type,
                    severity, description, confirmations_count, imu_jolt_count,
                    is_verified, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?, 0, ?)
                """,
                (
                    hazard_id,
                    ping.latitude,
                    ping.longitude,
                    ping.highway_code,
                    ping.inferred_type,
                    severity,
                    desc,
                    unique_imu_devices,
                    now_ms,
                ),
            )
        else:
            conf_count = int(row["confirmations_count"])
            is_verified = 1 if (unique_imu_devices >= 3 or conf_count >= 3) else 0
            cur.execute(
                """
                UPDATE hazards
                SET imu_jolt_count = ?, is_verified = ?, updated_at = ?
                WHERE hazard_id = ?
                """,
                (unique_imu_devices, is_verified, now_ms, hazard_id),
            )
        conn.commit()

    return {
        "status": "persisted",
        "hazard_id": hazard_id,
        "imu_jolt_count": unique_imu_devices,
        "is_verified": bool(is_verified),
    }
