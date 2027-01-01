from __future__ import annotations

from datetime import datetime, timezone
from pathlib import Path

from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app


def make_client(tmp_path: Path, token: str = "secret-pifu-token") -> TestClient:
    cfg = Settings(
        data_dir=tmp_path,
        db_path=tmp_path / "test_pifu.db",
        api_token=token,
        host="127.0.0.1",
        port=8765,
    )
    return TestClient(create_app(cfg))


def test_health_and_auth_guard(tmp_path: Path) -> None:
    client = make_client(tmp_path)
    r = client.get("/health")
    assert r.status_code == 200
    assert r.json()["status"] == "ok"
    assert r.json()["server_seq"] == 0

    unauth = client.get("/api/v1/sync/pull?since=0")
    assert unauth.status_code == 401

    wrong = client.get("/api/v1/sync/pull?since=0", headers={"Authorization": "Bearer wrong"})
    assert wrong.status_code == 401


def test_push_pull_lww_and_soft_delete(tmp_path: Path) -> None:
    client = make_client(tmp_path)
    headers = {"Authorization": "Bearer secret-pifu-token"}

    t1 = int(datetime(2027, 1, 1, 10, 0, tzinfo=timezone.utc).timestamp() * 1000)
    push1 = client.post(
        "/api/v1/sync/push",
        headers=headers,
        json={
            "device_id": "oppo-1",
            "accounts": [
                {
                    "id": "acc-wx",
                    "name": "微信零钱",
                    "type": "WECHAT",
                    "initial_balance_cents": 0,
                    "updated_at": t1,
                }
            ],
            "categories": [
                {
                    "id": "cat-food",
                    "name": "餐饮",
                    "type": "EXPENSE",
                    "icon_key": "restaurant",
                    "color_hex": 4293548556,
                    "sort_order": 1,
                    "updated_at": t1,
                }
            ],
            "transactions": [
                {
                    "id": "tx-001",
                    "type": "EXPENSE",
                    "amount_cents": 2850,
                    "occurred_at": t1,
                    "merchant": "瑞幸咖啡",
                    "category_id": "cat-food",
                    "account_id": "acc-wx",
                    "source": "WECHAT_NOTIFICATION",
                    "review_status": "CONFIRMED",
                    "updated_at": t1,
                }
            ],
        },
    )
    assert push1.status_code == 200
    body1 = push1.json()
    assert body1["accepted"] == {"accounts": 1, "categories": 1, "rules": 0, "transactions": 1}
    seq1 = body1["server_seq"]
    assert seq1 == 3

    # Stale update (older updated_at) must be rejected by LWW
    stale = client.post(
        "/api/v1/sync/push",
        headers=headers,
        json={
            "device_id": "oppo-old",
            "transactions": [
                {
                    "id": "tx-001",
                    "type": "EXPENSE",
                    "amount_cents": 9999,
                    "occurred_at": t1,
                    "merchant": "旧数据不应覆盖",
                    "source": "MANUAL",
                    "review_status": "CONFIRMED",
                    "updated_at": t1 - 1000,
                }
            ],
        },
    )
    assert stale.status_code == 200
    assert stale.json()["accepted"]["transactions"] == 0

    # Soft delete with newer timestamp should replicate to incremental pull
    t2 = t1 + 5000
    del_push = client.post(
        "/api/v1/sync/push",
        headers=headers,
        json={
            "device_id": "oppo-1",
            "transactions": [
                {
                    "id": "tx-001",
                    "type": "EXPENSE",
                    "amount_cents": 2850,
                    "occurred_at": t1,
                    "merchant": "瑞幸咖啡",
                    "category_id": "cat-food",
                    "account_id": "acc-wx",
                    "source": "WECHAT_NOTIFICATION",
                    "review_status": "CONFIRMED",
                    "updated_at": t2,
                    "deleted_at": t2,
                }
            ],
        },
    )
    assert del_push.status_code == 200
    assert del_push.json()["accepted"]["transactions"] == 1

    pull_delta = client.get(f"/api/v1/sync/pull?since={seq1}", headers=headers)
    assert pull_delta.status_code == 200
    delta = pull_delta.json()
    assert len(delta["accounts"]) == 0
    assert len(delta["transactions"]) == 1
    assert delta["transactions"][0]["deleted_at"] == t2


def test_monthly_summary_and_hot_backup(tmp_path: Path) -> None:
    client = make_client(tmp_path)
    headers = {"Authorization": "Bearer secret-pifu-token"}
    ts = int(datetime(2027, 1, 15, 8, 0, tzinfo=timezone.utc).timestamp() * 1000)

    client.post(
        "/api/v1/sync/push",
        headers=headers,
        json={
            "device_id": "oppo-1",
            "categories": [
                {
                    "id": "cat-food",
                    "name": "餐饮",
                    "type": "EXPENSE",
                    "icon_key": "restaurant",
                    "color_hex": 4293548556,
                    "updated_at": ts,
                }
            ],
            "transactions": [
                {
                    "id": "tx-exp",
                    "type": "EXPENSE",
                    "amount_cents": 10000,
                    "occurred_at": ts,
                    "merchant": "聚餐",
                    "category_id": "cat-food",
                    "source": "WECHAT_NOTIFICATION",
                    "review_status": "CONFIRMED",
                    "updated_at": ts,
                },
                {
                    "id": "tx-refund",
                    "type": "INCOME",
                    "amount_cents": 2000,
                    "occurred_at": ts + 1000,
                    "merchant": "退款",
                    "source": "WECHAT_NOTIFICATION",
                    "review_status": "CONFIRMED",
                    "is_refund": True,
                    "updated_at": ts + 1000,
                },
                {
                    "id": "tx-reimb",
                    "type": "EXPENSE",
                    "amount_cents": 5000,
                    "occurred_at": ts + 2000,
                    "merchant": "差旅垫付",
                    "category_id": "cat-food",
                    "source": "ALIPAY_NOTIFICATION",
                    "review_status": "CONFIRMED",
                    "reimbursable": True,
                    "exclude_from_stats": True,
                    "updated_at": ts + 2000,
                },
                {
                    "id": "tx-transfer",
                    "type": "TRANSFER",
                    "amount_cents": 50000,
                    "occurred_at": ts + 3000,
                    "merchant": "零钱通转入",
                    "source": "WECHAT_NOTIFICATION",
                    "review_status": "CONFIRMED",
                    "exclude_from_stats": True,
                    "updated_at": ts + 3000,
                },
                {
                    "id": "tx-salary",
                    "type": "INCOME",
                    "amount_cents": 900000,
                    "occurred_at": ts + 4000,
                    "merchant": "工资入账",
                    "source": "BANK_SMS",
                    "review_status": "CONFIRMED",
                    "updated_at": ts + 4000,
                },
            ],
        },
    )

    summary = client.get("/api/v1/summary?month=2027-01", headers=headers)
    assert summary.status_code == 200
    s = summary.json()
    assert s["gross_expense_yuan"] == 100.0
    assert s["refunded_yuan"] == 20.0
    assert s["net_expense_yuan"] == 80.0
    assert s["income_yuan"] == 9000.0
    assert s["net_balance_yuan"] == 8920.0
    assert s["reimbursable_yuan"] == 50.0

    backup = client.get("/api/v1/backup", headers=headers)
    assert backup.status_code == 200
    assert backup.content.startswith(b"SQLite format 3\x00")
