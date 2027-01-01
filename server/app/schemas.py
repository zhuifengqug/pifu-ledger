from __future__ import annotations

from typing import Optional
from pydantic import BaseModel, Field


class AccountDto(BaseModel):
    id: str
    name: str
    type: str
    card_last4: Optional[str] = None
    bank_name: Optional[str] = None
    initial_balance_cents: int = 0
    updated_at: int
    deleted_at: Optional[int] = None


class CategoryDto(BaseModel):
    id: str
    name: str
    type: str
    icon_key: str
    color_hex: int
    sort_order: int = 0
    updated_at: int
    deleted_at: Optional[int] = None


class RuleDto(BaseModel):
    id: str
    name: str
    match_pattern: str
    is_regex: bool = False
    source_filter: Optional[str] = None
    type_filter: Optional[str] = None
    min_amount_cents: Optional[int] = None
    max_amount_cents: Optional[int] = None
    target_category_id: str
    target_account_id: Optional[str] = None
    mark_reimbursable: bool = False
    priority: int = 10
    enabled: bool = True
    updated_at: int
    deleted_at: Optional[int] = None


class TransactionDto(BaseModel):
    id: str
    type: str
    amount_cents: int
    occurred_at: int
    merchant: str
    note: str = ""
    category_id: Optional[str] = None
    account_id: Optional[str] = None
    target_account_id: Optional[str] = None
    source: str
    external_tx_id: Optional[str] = None
    card_last4: Optional[str] = None
    bank_name: Optional[str] = None
    review_status: str
    exclude_from_stats: bool = False
    reimbursable: bool = False
    is_refund: bool = False
    refund_of_transaction_id: Optional[str] = None
    confidence: float = 1.0
    raw_event_id: Optional[str] = None
    raw_snippet: str = ""
    updated_at: int
    deleted_at: Optional[int] = None


class SyncPushRequest(BaseModel):
    device_id: str
    accounts: list[AccountDto] = Field(default_factory=list)
    categories: list[CategoryDto] = Field(default_factory=list)
    rules: list[RuleDto] = Field(default_factory=list)
    transactions: list[TransactionDto] = Field(default_factory=list)


class SyncPushResponse(BaseModel):
    server_seq: int
    server_time: int
    accepted: dict[str, int]


class SyncPullResponse(BaseModel):
    server_seq: int
    server_time: int
    accounts: list[AccountDto]
    categories: list[CategoryDto]
    rules: list[RuleDto]
    transactions: list[TransactionDto]


class HealthResponse(BaseModel):
    status: str
    app: str
    server_seq: int
