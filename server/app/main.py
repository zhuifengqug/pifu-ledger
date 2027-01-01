from __future__ import annotations

import hmac
import tempfile
import time
from datetime import datetime
from pathlib import Path
from typing import Optional

from fastapi import Depends, FastAPI, Header, HTTPException, Query
from fastapi.responses import Response

from .config import Settings, load_settings
from .db import LedgerDatabase
from .schemas import HealthResponse, SyncPullResponse, SyncPushRequest, SyncPushResponse


def create_app(settings: Optional[Settings] = None) -> FastAPI:
    cfg = settings or load_settings()
    db = LedgerDatabase(cfg.db_path)

    app = FastAPI(title="蚍蜉记账 Sync Server", version="0.1.0")
    app.state.settings = cfg
    app.state.db = db

    def verify_token(authorization: Optional[str] = Header(default=None)) -> None:
        if not authorization or not authorization.startswith("Bearer "):
            raise HTTPException(status_code=401, detail="Missing Bearer token")
        provided = authorization[7:].strip()
        if not hmac.compare_digest(provided, cfg.api_token):
            raise HTTPException(status_code=401, detail="Invalid API token")

    @app.get("/health", response_model=HealthResponse)
    def health() -> HealthResponse:
        return HealthResponse(status="ok", app="pifu-ledger", server_seq=db.current_seq())

    @app.post("/api/v1/sync/push", response_model=SyncPushResponse, dependencies=[Depends(verify_token)])
    def sync_push(payload: SyncPushRequest) -> SyncPushResponse:
        seq, accepted = db.apply_push(payload)
        return SyncPushResponse(
            server_seq=seq,
            server_time=int(time.time() * 1000),
            accepted=accepted,
        )

    @app.get("/api/v1/sync/pull", response_model=SyncPullResponse, dependencies=[Depends(verify_token)])
    def sync_pull(since: int = Query(default=0, ge=0)) -> SyncPullResponse:
        data = db.pull_since(since)
        return SyncPullResponse(**data)

    @app.get("/api/v1/summary", dependencies=[Depends(verify_token)])
    def get_summary(
        month: str = Query(
            default_factory=lambda: datetime.now().strftime("%Y-%m"),
            pattern=r"^\d{4}-\d{2}$",
        )
    ) -> dict:
        return db.monthly_summary(month)

    @app.get("/api/v1/backup", dependencies=[Depends(verify_token)])
    def download_backup() -> Response:
        with tempfile.TemporaryDirectory() as tmp:
            dst = Path(tmp) / "pifu_backup.db"
            db.backup_to(dst)
            raw = dst.read_bytes()
        filename = f"pifu_ledger_{datetime.now().strftime('%Y%m%d_%H%M%S')}.db"
        return Response(
            content=raw,
            media_type="application/x-sqlite3",
            headers={"Content-Disposition": f'attachment; filename="{filename}"'},
        )

    return app


app = create_app()
