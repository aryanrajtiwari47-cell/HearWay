import hashlib
import os
import sqlite3
import time
from typing import List, Optional

from fastapi import Depends, FastAPI, Header, HTTPException, Query, status
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from phase2_v2v_and_imu_router import phase2_router

API_KEY_EXPECTED = os.getenv("HEARWAY_API_KEY", "hw_live_cu_dti_2026_secret_key_99x")
DB_FILE_PATH = os.path.join(os.path.dirname(__file__), "hearway_server.db")

app = FastAPI(
    title="HearWay Sentinel Production API",
    description="Real-time highway anomaly & 3-driver crowd-consensus backend for HearWay Android & Android Auto",
    version="2.0.0"
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.include_router(phase2_router)


# =====================================================================
# SQLITE PERSISTENCE LAYER
# =====================================================================
def get_db_connection() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_FILE_PATH, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    return conn


def init_production_db() -> None:
    conn = get_db_connection()
    cursor = conn.cursor()
    cursor.execute(
        """
        CREATE TABLE IF NOT EXISTS highway_hazards (
            hazard_id TEXT PRIMARY KEY,
            highway_code TEXT NOT NULL,
            latitude REAL NOT NULL,
            longitude REAL NOT NULL,
            hazard_type TEXT NOT NULL,
            severity TEXT NOT NULL,
            description TEXT NOT NULL,
            is_verified INTEGER NOT NULL DEFAULT 0,
            verified_by TEXT NOT NULL DEFAULT 'PENDING_CONSENSUS',
            confirmations_count INTEGER NOT NULL DEFAULT 1,
            last_updated_epoch INTEGER NOT NULL
        )
        """
    )

    # Seed verified NH-5 baseline highway hazards if table is empty on first production boot
    cursor.execute("SELECT COUNT(*) as cnt FROM highway_hazards")
    row_count = cursor.fetchone()["cnt"]
    if row_count == 0:
        now_ms = int(time.time() * 1000)
        initial_baseline = [
            (
                "HW-NH5-GHARUAN-01",
                "NH-5",
                30.6738,
                76.8122,
                "UNMARKED_SPEED_BREAKER",
                "CRITICAL",
                "Unmarked high-crest speed breaker near Gharuan bus stand on NH-5",
                1,
                "COMMUNITY_CONSENSUS",
                4,
                now_ms,
            ),
            (
                "HW-NH5-GHARUAN-02",
                "NH-5",
                30.6752,
                76.8118,
                "LANE_DIVERSION",
                "HIGH",
                "Flyover pillar construction & sudden right-lane narrowing",
                1,
                "COMMUNITY_CONSENSUS",
                3,
                now_ms,
            ),
            (
                "HW-NH5-KHARAR-03",
                "NH-5",
                30.6768,
                76.8112,
                "ROAD_DEBRIS",
                "MODERATE",
                "Post-monsoon surface pothole cluster in left cruising lane",
                0,
                "PENDING_CONSENSUS",
                2,
                now_ms,
            ),
        ]
        cursor.executemany(
            """
            INSERT INTO highway_hazards (
                hazard_id, highway_code, latitude, longitude,
                hazard_type, severity, description,
                is_verified, verified_by, confirmations_count, last_updated_epoch
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            initial_baseline,
        )
        conn.commit()
    conn.close()


init_production_db()


def compute_spatial_hazard_id(lat: float, lon: float, hazard_type: str) -> str:
    lat_grid = f"{lat:.4f}"
    lon_grid = f"{lon:.4f}"
    raw_key = f"{lat_grid}:{lon_grid}:{hazard_type.strip().upper()}"
    digest = hashlib.sha256(raw_key.encode("utf-8")).hexdigest()[:10].upper()
    return f"HW-{digest}"


# =====================================================================
# SECURITY DEPENDENCY
# =====================================================================
def verify_hearway_api_key(
    x_hearway_api_key: Optional[str] = Header(default=None, alias="X-HearWay-Api-Key")
) -> str:
    if not x_hearway_api_key or x_hearway_api_key != API_KEY_EXPECTED:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid or missing X-HearWay-Api-Key header",
        )
    return x_hearway_api_key


# =====================================================================
# PYDANTIC SCHEMAS
# =====================================================================
class HazardResponseDto(BaseModel):
    hazard_id: str
    highway_code: str
    latitude: float
    longitude: float
    hazard_type: str
    severity: str
    description: str
    is_verified: bool
    verified_by: str
    confirmations_count: int
    last_updated_epoch: int


class AnomalyReportRequestDto(BaseModel):
    hazard_id: Optional[str] = None
    highway_code: str = Field(default="NH-5")
    latitude: float = Field(..., ge=-90.0, le=90.0)
    longitude: float = Field(..., ge=-180.0, le=180.0)
    hazard_type: str
    severity: str
    description: str = Field(default="Driver reported road anomaly")
    is_developer_flag: bool = Field(default=False)


class ConfirmHazardResponseDto(BaseModel):
    status: str
    hazard_id: str
    confirmations_count: int
    is_verified: bool
    verified_by: str


# =====================================================================
# API ENDPOINTS
# =====================================================================
@app.get("/health")
def health_check():
    return {
        "status": "ONLINE",
        "service": "HearWay Production Backend",
        "timestamp_ms": int(time.time() * 1000),
    }


@app.get(
    "/api/v1/corridor-hazards",
    response_model=List[HazardResponseDto],
    dependencies=[Depends(verify_hearway_api_key)],
)
def get_corridor_hazards(
    min_lat: Optional[float] = Query(default=None),
    max_lat: Optional[float] = Query(default=None),
    min_lon: Optional[float] = Query(default=None),
    max_lon: Optional[float] = Query(default=None),
):
    conn = get_db_connection()
    cursor = conn.cursor()

    if None not in (min_lat, max_lat, min_lon, max_lon):
        cursor.execute(
            """
            SELECT * FROM highway_hazards
            WHERE latitude BETWEEN ? AND ?
              AND longitude BETWEEN ? AND ?
            ORDER BY confirmations_count DESC, last_updated_epoch DESC
            """,
            (min_lat, max_lat, min_lon, max_lon),
        )
    else:
        cursor.execute(
            """
            SELECT * FROM highway_hazards
            ORDER BY confirmations_count DESC, last_updated_epoch DESC
            """
        )

    rows = cursor.fetchall()
    conn.close()

    return [
        HazardResponseDto(
            hazard_id=row["hazard_id"],
            highway_code=row["highway_code"],
            latitude=row["latitude"],
            longitude=row["longitude"],
            hazard_type=row["hazard_type"],
            severity=row["severity"],
            description=row["description"],
            is_verified=bool(row["is_verified"]),
            verified_by=row["verified_by"],
            confirmations_count=row["confirmations_count"],
            last_updated_epoch=row["last_updated_epoch"],
        )
        for row in rows
    ]


@app.post(
    "/api/v1/report-anomaly",
    response_model=HazardResponseDto,
    dependencies=[Depends(verify_hearway_api_key)],
)
def report_road_anomaly(payload: AnomalyReportRequestDto):
    conn = get_db_connection()
    cursor = conn.cursor()

    now_ms = int(time.time() * 1000)
    spatial_id = payload.hazard_id or compute_spatial_hazard_id(
        payload.latitude, payload.longitude, payload.hazard_type
    )

    # Check if an anomaly already exists within this ~11m spatial hash cell
    cursor.execute(
        "SELECT * FROM highway_hazards WHERE hazard_id = ?",
        (spatial_id,),
    )
    existing = cursor.fetchone()

    if existing:
        new_count = existing["confirmations_count"] + 1
        verified = 1 if (new_count >= 3 or payload.is_developer_flag) else existing["is_verified"]
        verified_by = (
            "DEV_FLAG"
            if payload.is_developer_flag
            else ("COMMUNITY_CONSENSUS" if verified else "PENDING_CONSENSUS")
        )
        cursor.execute(
            """
            UPDATE highway_hazards
            SET confirmations_count = ?,
                is_verified = ?,
                verified_by = ?,
                last_updated_epoch = ?
            WHERE hazard_id = ?
            """,
            (new_count, verified, verified_by, now_ms, spatial_id),
        )
        conn.commit()
    else:
        init_count = 4 if payload.is_developer_flag else 1
        verified = 1 if payload.is_developer_flag else 0
        verified_by = "DEV_FLAG" if payload.is_developer_flag else "PENDING_CONSENSUS"
        cursor.execute(
            """
            INSERT INTO highway_hazards (
                hazard_id, highway_code, latitude, longitude,
                hazard_type, severity, description,
                is_verified, verified_by, confirmations_count, last_updated_epoch
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                spatial_id,
                payload.highway_code,
                payload.latitude,
                payload.longitude,
                payload.hazard_type.upper(),
                payload.severity.upper(),
                payload.description,
                verified,
                verified_by,
                init_count,
                now_ms,
            ),
        )
        conn.commit()

    cursor.execute("SELECT * FROM highway_hazards WHERE hazard_id = ?", (spatial_id,))
    saved = cursor.fetchone()
    conn.close()

    return HazardResponseDto(
        hazard_id=saved["hazard_id"],
        highway_code=saved["highway_code"],
        latitude=saved["latitude"],
        longitude=saved["longitude"],
        hazard_type=saved["hazard_type"],
        severity=saved["severity"],
        description=saved["description"],
        is_verified=bool(saved["is_verified"]),
        verified_by=saved["verified_by"],
        confirmations_count=saved["confirmations_count"],
        last_updated_epoch=saved["last_updated_epoch"],
    )


@app.post(
    "/api/v1/confirm-hazard/{hazard_id}",
    response_model=ConfirmHazardResponseDto,
    dependencies=[Depends(verify_hearway_api_key)],
)
def confirm_existing_hazard(hazard_id: str):
    conn = get_db_connection()
    cursor = conn.cursor()

    cursor.execute(
        "SELECT * FROM highway_hazards WHERE hazard_id = ?",
        (hazard_id,),
    )
    row = cursor.fetchone()
    if not row:
        conn.close()
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Hazard {hazard_id} not found",
        )

    new_count = row["confirmations_count"] + 1
    is_verified = 1 if new_count >= 3 else row["is_verified"]
    verified_by = (
        row["verified_by"]
        if row["verified_by"] == "DEV_FLAG"
        else ("COMMUNITY_CONSENSUS" if is_verified else "PENDING_CONSENSUS")
    )
    now_ms = int(time.time() * 1000)

    cursor.execute(
        """
        UPDATE highway_hazards
        SET confirmations_count = ?,
            is_verified = ?,
            verified_by = ?,
            last_updated_epoch = ?
        WHERE hazard_id = ?
        """,
        (new_count, is_verified, verified_by, now_ms, hazard_id),
    )
    conn.commit()
    conn.close()

    return ConfirmHazardResponseDto(
        status="CONFIRMED",
        hazard_id=hazard_id,
        confirmations_count=new_count,
        is_verified=bool(is_verified),
        verified_by=verified_by,
    )
