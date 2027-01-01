from __future__ import annotations

import os
from dataclasses import dataclass
from pathlib import Path


@dataclass(frozen=True)
class Settings:
    data_dir: Path
    db_path: Path
    api_token: str
    host: str
    port: int


def load_settings() -> Settings:
    base_dir = Path(os.environ.get("PIFU_DATA_DIR", Path(__file__).resolve().parent.parent / "data"))
    base_dir.mkdir(parents=True, exist_ok=True)
    db_path = Path(os.environ.get("PIFU_DB_PATH", base_dir / "pifu_server.db"))
    db_path.parent.mkdir(parents=True, exist_ok=True)
    return Settings(
        data_dir=base_dir,
        db_path=db_path,
        api_token=os.environ.get("PIFU_API_TOKEN", "dev-change-me-token"),
        host=os.environ.get("PIFU_HOST", "0.0.0.0"),
        port=int(os.environ.get("PIFU_PORT", "8765")),
    )
