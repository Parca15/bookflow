#!/bin/bash
# Script de arranque (cloud-init / "user data") para crear la VM del servidor de WhatsApp
# sin entrar por SSH. Pégalo en Oracle Cloud: Create instance → Show advanced options →
# Management → "Paste cloud-init script" (en Google Cloud: Metadata → startup-script).
#
# Antes de pegarlo, rellena las 3 variables de abajo. EVOLUTION_API_KEY y
# WHATSAPP_WEBHOOK_TOKEN deben ser LOS MISMOS valores que pongas en Render.
#   openssl rand -hex 32   → EVOLUTION_API_KEY
#   openssl rand -hex 24   → WHATSAPP_WEBHOOK_TOKEN
BOOKFLOW_API_URL="https://bookflow-api-ohio.onrender.com"
EVOLUTION_API_KEY=""
WHATSAPP_WEBHOOK_TOKEN=""
REPO_URL="https://github.com/Parca15/bookflow.git"

set -euo pipefail
exec > >(tee -a /var/log/bookflow-setup.log) 2>&1
echo ">> bookflow setup $(date -Is)"

USER_HOME=/home/ubuntu
[ -d "$USER_HOME" ] || USER_HOME=$(getent passwd 1000 | cut -d: -f6)
APP_USER=$(stat -c %U "$USER_HOME")

apt-get update -y && apt-get install -y git curl openssl
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sh
fi
usermod -aG docker "$APP_USER" || true

if [ ! -d "$USER_HOME/bookflow" ]; then
  sudo -u "$APP_USER" git clone --depth 1 "$REPO_URL" "$USER_HOME/bookflow"
fi

# Docker, swap si hace falta y puertos 80/443 (iptables de Oracle).
sudo -u "$APP_USER" HOME="$USER_HOME" bash "$USER_HOME/bookflow/deploy/n8n/setup-vm.sh"

IP=$(curl -fsS https://api.ipify.org)
ENV_FILE="$USER_HOME/bookflow/deploy/n8n/.env"
if [ ! -f "$ENV_FILE" ]; then
  cat > "$ENV_FILE" <<ENV
EVOLUTION_DOMAIN=wa.${IP//./-}.sslip.io
EVOLUTION_API_KEY=${EVOLUTION_API_KEY}
EVOLUTION_DB_PASSWORD=$(openssl rand -hex 16)
BOOKFLOW_API_URL=${BOOKFLOW_API_URL}
WHATSAPP_WEBHOOK_TOKEN=${WHATSAPP_WEBHOOK_TOKEN}
AUTOMATION_TIMEZONE=America/Bogota
N8N_DOMAIN=
N8N_ENCRYPTION_KEY=
ENV
  chown "$APP_USER": "$ENV_FILE"
  chmod 600 "$ENV_FILE"
fi

cd "$USER_HOME/bookflow/deploy/n8n"
docker compose up -d
echo ">> Listo: https://wa.${IP//./-}.sslip.io  (EVOLUTION_API_URL para Render)"
