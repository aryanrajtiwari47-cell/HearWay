import hashlib
import math
import os
import sqlite3
import time
from typing import Optional
from fastapi import Depends, FastAPI, Header, HTTPException, Query, status
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from phase2_v2v_and_imu_router import phase2_router, verify_api_key

DB_PATH = os.environ.get("HEARWAY_DB_PATH", "hearway_server.db")
ALLOWED_ORIGINS = os.environ.get("HEARWAY_CORS_ORIGINS", "http://localhost:3000,http://127.0.0.1:8000").split(",")
STALE_HAZARD_TTL_MS = 7 * 24 * 60 * 60 * 1000  # 7 days

app = FastAPI(
    title="HearWay Highway Safety & V2V Telemetry Backend",
    version="2.1.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=ALLOWED_ORIGINS,
    allow_credentials=False,
    allow_methods=["GET", "POST"],
    allow_headers=["Content-Type", "X-HearWay-Key"],
)

app.include_router(phase2_router)


def init_db() -> None:
    with sqlite3.connect(DB_PATH, timeout=10.0) as conn:
        conn.execute("PRAGMA journal_mode=WAL;")
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS hazards (
                hazard_id TEXT PRIMARY KEY,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                highway_code TEXT NOT NULL,
                hazard_type TEXT NOT NULL,
                severity TEXT NOT NULL,
                description TEXT NOT NULL,
                confirmations_count INTEGER NOT NULL DEFAULT 1,
                imu_jolt_count INTEGER NOT NULL DEFAULT 1,
                is_verified INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """
        )
        # Ensure imu_jolt_count column exists on older DB files
        try:
            conn.execute("ALTER TABLE hazards ADD COLUMN imu_jolt_count INTEGER NOT NULL DEFAULT 1")
        except sqlite3.OperationalError:
            pass

        # Per-device uniqueness table so one user cannot confirm a hazard 3 times
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS hazard_confirmations (
                hazard_id TEXT NOT NULL,
                voter_hash TEXT NOT NULL,
                confirmed_at INTEGER NOT NULL,
                PRIMARY KEY (hazard_id, voter_hash)
            )
            """
        )
        conn.commit()


@app.on_event("startup")
def on_startup() -> None:
    init_db()


class ReportHazardPayload(BaseModel):
    latitude: float = Field(..., ge=-90.0, le=90.0)
    longitude: float = Field(..., ge=-180.0, le=180.0)
    highway_code: str = Field(default="NH-5", max_length=24)
    hazard_type: str = Field(..., max_length=48)
    severity: str = Field(default="HIGH", max_length=24)
    description: str = Field(default="Driver Reported Anomaly", max_length=160)
    voter_hash: str = Field(default="anon_reporter", min_length=4, max_length=64)


class ConfirmHazardPayload(BaseModel):
    hazard_id: str = Field(..., min_length=4, max_length=48)
    voter_hash: str = Field(default="anon_driver", min_length=4, max_length=64)


def compute_spatial_hash(lat: float, lon: float) -> str:
    grid_lat = round(lat, 4)
    grid_lon = round(lon, 4)
    digest = hashlib.sha256(f"{grid_lat:.4f}:{grid_lon:.4f}".encode()).hexdigest()[:10].upper()
    return f"HW-{digest}"


def haversine_meters(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    r = 6371000.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.atan2(math.sqrt(a), math.sqrt(1 - a))


@app.get("/api/v1/corridor/sync", dependencies=[Depends(verify_api_key)])
def sync_route_corridor(
    lat: float = Query(..., ge=-90.0, le=90.0),
    lon: float = Query(..., ge=-180.0, le=180.0),
    radius_meters: float = Query(default=15000.0, ge=100.0, le=50000.0),
):
    now_ms = int(time.time() * 1000)
    cutoff_ms = now_ms - STALE_HAZARD_TTL_MS

    with sqlite3.connect(DB_PATH, timeout=10.0) as conn:
        conn.row_factory = sqlite3.Row
        cur = conn.cursor()
        # Automatically expire unverified hazards older than 7 days
        cur.execute("DELETE FROM hazards WHERE is_verified = 0 AND updated_at < ?", (cutoff_ms,))
        conn.commit()

        cur.execute("SELECT * FROM hazards")
        rows = cur.fetchall()

    results = []
    for r in rows:
        dist = haversine_meters(lat, lon, r["latitude"], r["longitude"])
        if dist <= radius_meters:
            results.append(
                {
                    "hazardId": r["hazard_id"],
                    "latitude": r["latitude"],
                    "longitude": r["longitude"],
                    "highwayCode": r["highway_code"],
                    "hazardType": r["hazard_type"],
                    "severity": r["severity"],
                    "description": r["description"],
                    "confirmationsCount": r["confirmations_count"],
                    "imuJoltCount": r["imu_jolt_count"],
                    "isVerified": bool(r["is_verified"]),
                    "updatedAt": r["updated_at"],
                }
            )
    return {"count": len(results), "hazards": results}


@app.post("/api/v1/report-hazard", dependencies=[Depends(verify_api_key)])
def report_hazard(payload: ReportHazardPayload):
    """Creates or merges a hazard report without allowing client-side developer verification bypass."""
    hazard_id = compute_spatial_hash(payload.latitude, payload.longitude)
    now_ms = int(time.time() * 1000)

    with sqlite3.connect(DB_PATH, timeout=10.0) as conn:
        conn.row_factory = sqlite3.Row
        cur = conn.cursor()
        cur.execute("SELECT confirmations_count FROM hazards WHERE hazard_id = ?", (hazard_id,))
        existing = cur.fetchone()

        if existing is None:
            cur.execute(
                """
                INSERT INTO hazards (
                    hazard_id, latitude, longitude, highway_code, hazard_type,
                    severity, description, confirmations_count, imu_jolt_count,
                    is_verified, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 1, 1, 0, ?)
                """,
                (
                    hazard_id,
                    payload.latitude,
                    payload.longitude,
                    payload.highway_code,
                    payload.hazard_type,
                    payload.severity,
                    payload.description,
                    now_ms,
                ),
            )
            cur.execute(
                "INSERT OR IGNORE INTO hazard_confirmations VALUES (?, ?, ?)",
                (hazard_id, payload.voter_hash, now_ms),
            )
            new_count = 1
            is_verified = False
        else:
            cur.execute(
                "INSERT OR IGNORE INTO hazard_confirmations VALUES (?, ?, ?)",
                (hazard_id, payload.voter_hash, now_ms),
            )
            cur.execute(
                "SELECT COUNT(*) AS cnt FROM hazard_confirmations WHERE hazard_id = ?",
                (hazard_id,),
            )
            new_count = max(int(existing["confirmations_count"]), int(cur.fetchone()["cnt"]))
            is_verified = new_count >= 3
            cur.execute(
                """
                UPDATE hazards
                SET confirmations_count = ?, is_verified = ?, updated_at = ?
                WHERE hazard_id = ?
                """,
                (new_count, 1 if is_verified else 0, now_ms, hazard_id),
            )
        conn.commit()

    return {
        "status": "recorded",
        "hazardId": hazard_id,
        "confirmationsCount": new_count,
        "isVerified": is_verified,
    }


@app.post("/api/v1/confirm-hazard", dependencies=[Depends(verify_api_key)])
def confirm_hazard(
    payload: ConfirmHazardPayload,
    x_device_hash: Optional[str] = Header(default=None),
):
    """Enforces 1 vote per unique voter_hash so a single user cannot spam 3 confirmations."""
    voter = (x_device_hash or payload.voter_hash).strip()
    now_ms = int(time.time() * 1000)

    with sqlite3.connect(DB_PATH, timeout=10.0) as conn:
        conn.row_factory = sqlite3.Row
        cur = conn.cursor()
        cur.execute("SELECT confirmations_count, is_verified FROM hazards WHERE hazard_id = ?", (payload.hazard_id,))
        row = cur.fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Hazard ID not found")

        cur.execute(
            "INSERT OR IGNORE INTO hazard_confirmations (hazard_id, voter_hash, confirmed_at) VALUES (?, ?, ?)",
            (payload.hazard_id, voter, now_ms),
        )
        was_new_vote = cur.rowcount > 0

        cur.execute(
            "SELECT COUNT(*) AS unique_voters FROM hazard_confirmations WHERE hazard_id = ?",
            (payload.hazard_id,),
        )
        unique_voters = int(cur.fetchone()["unique_voters"])
        updated_count = max(int(row["confirmations_count"]) + (1 if was_new_vote else 0), unique_voters)
        is_verified = updated_count >= 3 or bool(row["is_verified"])

        cur.execute(
            """
            UPDATE hazards
            SET confirmations_count = ?, is_verified = ?, updated_at = ?
            WHERE hazard_id = ?
            """,
            (updated_count, 1 if is_verified else 0, now_ms, payload.hazard_id),
        )
        conn.commit()

    return {
        "status": "confirmed" if was_new_vote else "already_confirmed_by_device",
        "hazardId": payload.hazard_id,
        "confirmationsCount": updated_count,
        "isVerified": is_verified,
    }
