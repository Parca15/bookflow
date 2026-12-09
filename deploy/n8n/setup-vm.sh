#!/usr/bin/env bash
# Prepara una VM e2-micro de Google Cloud (Ubuntu o Debian) para correr Evolution API (WhatsApp) y, si quieres, n8n.
# Uso: bash deploy/n8n/setup-vm.sh
set -euo pipefail

echo ">> Instalando Docker..."
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker "$USER"
fi

# La e2-micro solo tiene 1 GB de RAM: 2 GB de swap evitan que Evolution o n8n se caigan por memoria.
if ! swapon --show | grep -q /swapfile; then
  echo ">> Creando 2 GB de swap..."
  sudo fallocate -l 2G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile >/dev/null
  sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

echo ">> Listo. Cierra sesión SSH y vuelve a entrar para usar docker sin sudo."
