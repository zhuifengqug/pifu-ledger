#!/usr/bin/env bash
set -euo pipefail

# 蚍蜉记账 · 腾讯云 Linux 服务器一键 CLI 部署脚本
# 用法：将 server/ 目录上传到腾讯云服务器后，在 server/ 目录执行：
#   sudo bash deploy/deploy_tencent_cli.sh

APP_DIR="/opt/pifu-ledger"
PORT="${PIFU_PORT:-8765}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

echo "==> [1/5] 安装代码到 ${APP_DIR}"
mkdir -p "${APP_DIR}/data" "${APP_DIR}/backups"
cp -r "${SCRIPT_DIR}/app" "${SCRIPT_DIR}/requirements.txt" "${SCRIPT_DIR}/deploy" "${APP_DIR}/"

echo "==> [2/5] 创建 Python 虚拟环境并安装依赖"
python3 -m venv "${APP_DIR}/.venv"
"${APP_DIR}/.venv/bin/pip" install --upgrade pip
"${APP_DIR}/.venv/bin/pip" install -r "${APP_DIR}/requirements.txt"

echo "==> [3/5] 生成独立环境配置 (${APP_DIR}/.env)"
if [ ! -f "${APP_DIR}/.env" ]; then
  TOKEN="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
  cat > "${APP_DIR}/.env" <<EOF
PIFU_DATA_DIR=${APP_DIR}/data
PIFU_DB_PATH=${APP_DIR}/data/pifu_server.db
PIFU_API_TOKEN=${TOKEN}
PIFU_HOST=0.0.0.0
PIFU_PORT=${PORT}
EOF
  chmod 600 "${APP_DIR}/.env"
else
  echo "保留已有 ${APP_DIR}/.env"
fi

echo "==> [4/5] 安装并启动 systemd 服务"
cp "${APP_DIR}/deploy/pifu-ledger.service" /etc/systemd/system/pifu-ledger.service
systemctl daemon-reload
systemctl enable --now pifu-ledger
sleep 2

echo "==> [5/5] 健康检查"
curl -fsS "http://127.0.0.1:${PORT}/health" && echo ""

TOKEN_LINE="$(grep '^PIFU_API_TOKEN=' "${APP_DIR}/.env" | cut -d'=' -f2-)"
PUBLIC_IP="$(curl -fsS --max-time 3 https://ifconfig.me 2>/dev/null || echo '<你的腾讯云公网IP>')"

echo "================================================================"
echo "蚍蜉记账同步服务部署完成！"
echo "1) 请确保腾讯云控制台「防火墙 / 安全组」已放行 TCP ${PORT}（建议仅绑定域名走 Nginx HTTPS 443）"
echo "2) 手机端「设置 → 腾讯云个人服务器同步」填写："
echo "   服务器地址: http://${PUBLIC_IP}:${PORT}"
echo "   API Token : ${TOKEN_LINE}"
echo "3) 命令行查月度汇总示例："
echo "   curl -H 'Authorization: Bearer ${TOKEN_LINE}' http://127.0.0.1:${PORT}/api/v1/summary"
echo "================================================================"
