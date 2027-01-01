from __future__ import annotations

import sqlite3
import threading
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from .schemas import AccountDto, CategoryDto, RuleDto, SyncPushRequest, TransactionDto


class LedgerDatabase:
    def __init__(self, db_path: Path) -> None:
        self.db_path = db_path
        self._lock = threading.RLock()
        self._init_schema()

    def _connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(str(self.db_path), timeout=30.0, check_same_thread=False)
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA journal_mode=WAL;")
        conn.execute("PRAGMA synchronous=NORMAL;")
        return conn

    def _init_schema(self) -> None:
        with self._lock, self._connect() as conn:
            conn.executescript(
                """
                CREATE TABLE IF NOT EXISTS sync_meta (
                    key TEXT PRIMARY KEY,
                    int_value INTEGER NOT NULL DEFAULT 0
                );
                INSERT OR IGNORE INTO sync_meta(key, int_value) VALUES ('server_seq', 0);

                CREATE TABLE IF NOT EXISTS accounts (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    card_last4 TEXT,
                    bank_name TEXT,
                    initial_balance_cents INTEGER NOT NULL DEFAULT 0,
                    updated_at INTEGER NOT NULL,
                    deleted_at INTEGER,
                    sync_seq INTEGER NOT NULL
                );
                CREATE INDEX IF NOT EXISTS idx_accounts_seq ON accounts(sync_seq);

                CREATE TABLE IF NOT EXISTS categories (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    icon_key TEXT NOT NULL,
                    color_hex INTEGER NOT NULL,
                    sort_order INTEGER NOT NULL DEFAULT 0,
                    updated_at INTEGER NOT NULL,
                    deleted_at INTEGER,
                    sync_seq INTEGER NOT NULL
                );
                CREATE INDEX IF NOT EXISTS idx_categories_seq ON categories(sync_seq);

                CREATE TABLE IF NOT EXISTS rules (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    match_pattern TEXT NOT NULL,
                    is_regex INTEGER NOT NULL DEFAULT 0,
                    source_filter TEXT,
                    type_filter TEXT,
                    min_amount_cents INTEGER,
                    max_amount_cents INTEGER,
                    target_category_id TEXT NOT NULL,
                    target_account_id TEXT,
                    mark_reimbursable INTEGER NOT NULL DEFAULT 0,
                    priority INTEGER NOT NULL DEFAULT 10,
                    enabled INTEGER NOT NULL DEFAULT 1,
                    updated_at INTEGER NOT NULL,
                    deleted_at INTEGER,
                    sync_seq INTEGER NOT NULL
                );
                CREATE INDEX IF NOT EXISTS idx_rules_seq ON rules(sync_seq);

                CREATE TABLE IF NOT EXISTS transactions (
                    id TEXT PRIMARY KEY,
                    type TEXT NOT NULL,
                    amount_cents INTEGER NOT NULL,
                    occurred_at INTEGER NOT NULL,
                    merchant TEXT NOT NULL,
                    note TEXT NOT NULL DEFAULT '',
                    category_id TEXT,
                    account_id TEXT,
                    target_account_id TEXT,
                    source TEXT NOT NULL,
                    external_tx_id TEXT,
                    card_last4 TEXT,
                    bank_name TEXT,
                    review_status TEXT NOT NULL,
                    exclude_from_stats INTEGER NOT NULL DEFAULT 0,
                    reimbursable INTEGER NOT NULL DEFAULT 0,
                    is_refund INTEGER NOT NULL DEFAULT 0,
                    refund_of_transaction_id TEXT,
                    confidence REAL NOT NULL DEFAULT 1.0,
                    raw_event_id TEXT,
                    raw_snippet TEXT NOT NULL DEFAULT '',
                    updated_at INTEGER NOT NULL,
                    deleted_at INTEGER,
                    sync_seq INTEGER NOT NULL
                );
                CREATE INDEX IF NOT EXISTS idx_tx_seq ON transactions(sync_seq);
                CREATE INDEX IF NOT EXISTS idx_tx_occurred ON transactions(occurred_at);
                """
            )

    def current_seq(self) -> int:
        with self._lock, self._connect() as conn:
            row = conn.execute("SELECT int_value FROM sync_meta WHERE key = 'server_seq'").fetchone()
            return int(row["int_value"]) if row else 0

    def _next_seq(self, conn: sqlite3.Connection) -> int:
        conn.execute("UPDATE sync_meta SET int_value = int_value + 1 WHERE key = 'server_seq'")
        row = conn.execute("SELECT int_value FROM sync_meta WHERE key = 'server_seq'").fetchone()
        return int(row["int_value"])

    def apply_push(self, req: SyncPushRequest) -> tuple[int, dict[str, int]]:
        accepted = {"accounts": 0, "categories": 0, "rules": 0, "transactions": 0}
        with self._lock, self._connect() as conn:
            for item in req.accounts:
                if self._should_accept(conn, "accounts", item.id, item.updated_at):
                    seq = self._next_seq(conn)
                    conn.execute(
                        """
                        INSERT INTO accounts(id, name, type, card_last4, bank_name, initial_balance_cents, updated_at, deleted_at, sync_seq)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT(id) DO UPDATE SET
                            name=excluded.name, type=excluded.type, card_last4=excluded.card_last4,
                            bank_name=excluded.bank_name, initial_balance_cents=excluded.initial_balance_cents,
                            updated_at=excluded.updated_at, deleted_at=excluded.deleted_at, sync_seq=excluded.sync_seq
                        """,
                        (
                            item.id, item.name, item.type, item.card_last4, item.bank_name,
                            item.initial_balance_cents, item.updated_at, item.deleted_at, seq,
                        ),
                    )
                    accepted["accounts"] += 1

            for item in req.categories:
                if self._should_accept(conn, "categories", item.id, item.updated_at):
                    seq = self._next_seq(conn)
                    conn.execute(
                        """
                        INSERT INTO categories(id, name, type, icon_key, color_hex, sort_order, updated_at, deleted_at, sync_seq)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT(id) DO UPDATE SET
                            name=excluded.name, type=excluded.type, icon_key=excluded.icon_key,
                            color_hex=excluded.color_hex, sort_order=excluded.sort_order,
                            updated_at=excluded.updated_at, deleted_at=excluded.deleted_at, sync_seq=excluded.sync_seq
                        """,
                        (
                            item.id, item.name, item.type, item.icon_key, item.color_hex,
                            item.sort_order, item.updated_at, item.deleted_at, seq,
                        ),
                    )
                    accepted["categories"] += 1

            for item in req.rules:
                if self._should_accept(conn, "rules", item.id, item.updated_at):
                    seq = self._next_seq(conn)
                    conn.execute(
                        """
                        INSERT INTO rules(
                            id, name, match_pattern, is_regex, source_filter, type_filter,
                            min_amount_cents, max_amount_cents, target_category_id, target_account_id,
                            mark_reimbursable, priority, enabled, updated_at, deleted_at, sync_seq
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT(id) DO UPDATE SET
                            name=excluded.name, match_pattern=excluded.match_pattern, is_regex=excluded.is_regex,
                            source_filter=excluded.source_filter, type_filter=excluded.type_filter,
                            min_amount_cents=excluded.min_amount_cents, max_amount_cents=excluded.max_amount_cents,
                            target_category_id=excluded.target_category_id, target_account_id=excluded.target_account_id,
                            mark_reimbursable=excluded.mark_reimbursable, priority=excluded.priority,
                            enabled=excluded.enabled, updated_at=excluded.updated_at,
                            deleted_at=excluded.deleted_at, sync_seq=excluded.sync_seq
                        """,
                        (
                            item.id, item.name, item.match_pattern, int(item.is_regex),
                            item.source_filter, item.type_filter, item.min_amount_cents, item.max_amount_cents,
                            item.target_category_id, item.target_account_id, int(item.mark_reimbursable),
                            item.priority, int(item.enabled), item.updated_at, item.deleted_at, seq,
                        ),
                    )
                    accepted["rules"] += 1

            for item in req.transactions:
                if self._should_accept(conn, "transactions", item.id, item.updated_at):
                    seq = self._next_seq(conn)
                    conn.execute(
                        """
                        INSERT INTO transactions(
                            id, type, amount_cents, occurred_at, merchant, note, category_id,
                            account_id, target_account_id, source, external_tx_id, card_last4,
                            bank_name, review_status, exclude_from_stats, reimbursable,
                            is_refund, refund_of_transaction_id, confidence, raw_event_id,
                            raw_snippet, updated_at, deleted_at, sync_seq
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT(id) DO UPDATE SET
                            type=excluded.type, amount_cents=excluded.amount_cents, occurred_at=excluded.occurred_at,
                            merchant=excluded.merchant, note=excluded.note, category_id=excluded.category_id,
                            account_id=excluded.account_id, target_account_id=excluded.target_account_id,
                            source=excluded.source, external_tx_id=excluded.external_tx_id,
                            card_last4=excluded.card_last4, bank_name=excluded.bank_name,
                            review_status=excluded.review_status, exclude_from_stats=excluded.exclude_from_stats,
                            reimbursable=excluded.reimbursable, is_refund=excluded.is_refund,
                            refund_of_transaction_id=excluded.refund_of_transaction_id,
                            confidence=excluded.confidence, raw_event_id=excluded.raw_event_id,
                            raw_snippet=excluded.raw_snippet, updated_at=excluded.updated_at,
                            deleted_at=excluded.deleted_at, sync_seq=excluded.sync_seq
                        """,
                        (
                            item.id, item.type, item.amount_cents, item.occurred_at, item.merchant, item.note,
                            item.category_id, item.account_id, item.target_account_id, item.source,
                            item.external_tx_id, item.card_last4, item.bank_name, item.review_status,
                            int(item.exclude_from_stats), int(item.reimbursable), int(item.is_refund),
                            item.refund_of_transaction_id, item.confidence, item.raw_event_id,
                            item.raw_snippet, item.updated_at, item.deleted_at, seq,
                        ),
                    )
                    accepted["transactions"] += 1

            conn.commit()
            final_seq = self.current_seq()
        return final_seq, accepted

    def pull_since(self, since_seq: int) -> dict[str, Any]:
        with self._lock, self._connect() as conn:
            seq = self.current_seq()
            accounts = [
                AccountDto(
                    id=r["id"], name=r["name"], type=r["type"], card_last4=r["card_last4"],
                    bank_name=r["bank_name"], initial_balance_cents=r["initial_balance_cents"],
                    updated_at=r["updated_at"], deleted_at=r["deleted_at"],
                )
                for r in conn.execute("SELECT * FROM accounts WHERE sync_seq > ? ORDER BY sync_seq ASC", (since_seq,))
            ]
            categories = [
                CategoryDto(
                    id=r["id"], name=r["name"], type=r["type"], icon_key=r["icon_key"],
                    color_hex=r["color_hex"], sort_order=r["sort_order"],
                    updated_at=r["updated_at"], deleted_at=r["deleted_at"],
                )
                for r in conn.execute("SELECT * FROM categories WHERE sync_seq > ? ORDER BY sync_seq ASC", (since_seq,))
            ]
            rules = [
                RuleDto(
                    id=r["id"], name=r["name"], match_pattern=r["match_pattern"],
                    is_regex=bool(r["is_regex"]), source_filter=r["source_filter"],
                    type_filter=r["type_filter"], min_amount_cents=r["min_amount_cents"],
                    max_amount_cents=r["max_amount_cents"], target_category_id=r["target_category_id"],
                    target_account_id=r["target_account_id"], mark_reimbursable=bool(r["mark_reimbursable"]),
                    priority=r["priority"], enabled=bool(r["enabled"]),
                    updated_at=r["updated_at"], deleted_at=r["deleted_at"],
                )
                for r in conn.execute("SELECT * FROM rules WHERE sync_seq > ? ORDER BY sync_seq ASC", (since_seq,))
            ]
            transactions = [
                TransactionDto(
                    id=r["id"], type=r["type"], amount_cents=r["amount_cents"], occurred_at=r["occurred_at"],
                    merchant=r["merchant"], note=r["note"], category_id=r["category_id"],
                    account_id=r["account_id"], target_account_id=r["target_account_id"],
                    source=r["source"], external_tx_id=r["external_tx_id"], card_last4=r["card_last4"],
                    bank_name=r["bank_name"], review_status=r["review_status"],
                    exclude_from_stats=bool(r["exclude_from_stats"]), reimbursable=bool(r["reimbursable"]),
                    is_refund=bool(r["is_refund"]), refund_of_transaction_id=r["refund_of_transaction_id"],
                    confidence=float(r["confidence"]), raw_event_id=r["raw_event_id"],
                    raw_snippet=r["raw_snippet"], updated_at=r["updated_at"], deleted_at=r["deleted_at"],
                )
                for r in conn.execute("SELECT * FROM transactions WHERE sync_seq > ? ORDER BY sync_seq ASC", (since_seq,))
            ]
            return {
                "server_seq": seq,
                "server_time": int(time.time() * 1000),
                "accounts": accounts,
                "categories": categories,
                "rules": rules,
                "transactions": transactions,
            }

    def monthly_summary(self, year_month: str) -> dict[str, Any]:
        """Compute monthly net expense / income / category breakdown for CLI queries."""
        year, month = map(int, year_month.split("-"))
        start = datetime(year, month, 1, tzinfo=timezone.utc)
        next_month = datetime(year + (1 if month == 12 else 0), 1 if month == 12 else month + 1, 1, tzinfo=timezone.utc)
        start_ms = int(start.timestamp() * 1000)
        end_ms = int(next_month.timestamp() * 1000)

        with self._lock, self._connect() as conn:
            cat_names = {
                r["id"]: r["name"]
                for r in conn.execute("SELECT id, name FROM categories WHERE deleted_at IS NULL")
            }
            rows = conn.execute(
                """
                SELECT * FROM transactions
                WHERE deleted_at IS NULL
                  AND review_status = 'CONFIRMED'
                  AND occurred_at >= ? AND occurred_at < ?
                """,
                (start_ms, end_ms),
            ).fetchall()

        gross_expense = 0
        refunded = 0
        income = 0
        reimbursable = 0
        by_cat: dict[str, int] = {}

        for r in rows:
            t = r["type"]
            amt = int(r["amount_cents"])
            excl = bool(r["exclude_from_stats"])
            is_ref = bool(r["is_refund"])
            reimb = bool(r["reimbursable"])
            if reimb:
                reimbursable += amt
            if excl:
                continue
            if t == "EXPENSE":
                gross_expense += amt
                cname = cat_names.get(r["category_id"] or "", "未分类")
                by_cat[cname] = by_cat.get(cname, 0) + amt
            elif t == "INCOME":
                if is_ref:
                    refunded += amt
                else:
                    income += amt

        net_expense = max(0, gross_expense - refunded)
        return {
            "month": year_month,
            "net_expense_yuan": round(net_expense / 100.0, 2),
            "gross_expense_yuan": round(gross_expense / 100.0, 2),
            "refunded_yuan": round(refunded / 100.0, 2),
            "income_yuan": round(income / 100.0, 2),
            "net_balance_yuan": round((income - net_expense) / 100.0, 2),
            "reimbursable_yuan": round(reimbursable / 100.0, 2),
            "expense_by_category_yuan": {
                k: round(v / 100.0, 2)
                for k, v in sorted(by_cat.items(), key=lambda kv: kv[1], reverse=True)
            },
            "transaction_count": len(rows),
        }

    def backup_to(self, dest_path: Path) -> None:
        with self._lock, self._connect() as src:
            dst = sqlite3.connect(str(dest_path))
            try:
                src.backup(dst)
            finally:
                dst.close()

    def _should_accept(self, conn: sqlite3.Connection, table: str, item_id: str, incoming_updated_at: int) -> bool:
        row = conn.execute(f"SELECT updated_at FROM {table} WHERE id = ?", (item_id,)).fetchone()
        if row is None:
            return True
        return incoming_updated_at >= int(row["updated_at"])
