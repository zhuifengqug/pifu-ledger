#!/usr/bin/env bash
set -euo pipefail

# 每日 SQLite 安全热备份脚本（可加入 crontab：0 4 * * * /opt/pifu-ledger/deploy/backup_cron.sh）
APP_DIR="/opt/pifu-ledger"
DB_FILE="${APP_DIR}/data/pifu_server.db"
BACKUP_DIR="${APP_DIR}/backups"
mkdir -p "${BACKUP_DIR}"

STAMP="$(date +%Y%m%d_%H%M%S)"
OUT="${BACKUP_DIR}/pifu_${STAMP}.db"

python3 -c "
import sqlite3
src = sqlite3.connect('${DB_FILE}')
dst = sqlite3.connect('${OUT}')
src.backup(dst)
dst.close()
src.close()
"

# 仅保留近 30 天备份
find "${BACKUP_DIR}" -name 'pifu_*.db' -mtime +30 -delete
echo "Backup saved: ${OUT}"
