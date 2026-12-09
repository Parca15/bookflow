#!/usr/bin/env bash
# Prepara una VM (Oracle Cloud Always Free o Google Cloud e2-micro, Ubuntu/Debian) para correr
# Evolution API (WhatsApp) y, si quieres, n8n.
# Uso: bash deploy/n8n/setup-vm.sh
set -euo pipefail

echo ">> Instalando Docker..."
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker "$USER"
fi

# Con poca RAM (e2-micro de 1 GB, o la AMD micro de Oracle) 2 GB de swap evitan que
# Evolution o n8n se caigan por memoria. En la Ampere A1 de Oracle (6-24 GB) no hace falta.
MEM_MB=$(awk '/MemTotal/ {print int($2/1024)}' /proc/meminfo)
if [ "$MEM_MB" -lt 3000 ] && ! swapon --show | grep -q /swapfile; then
  echo ">> Creando 2 GB de swap..."
  sudo fallocate -l 2G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile >/dev/null
  sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

# Las imágenes Ubuntu de Oracle Cloud traen iptables que bloquea todo menos SSH.
# Se abren 80 y 443 para que Caddy saque el certificado HTTPS y sirva Evolution.
if [ -f /etc/iptables/rules.v4 ] && sudo iptables -S INPUT | grep -q -- "-j REJECT"; then
  echo ">> Abriendo puertos 80 y 443 en iptables (Oracle Cloud)..."
  for port in 80 443; do
    if ! sudo iptables -C INPUT -p tcp --dport "$port" -m state --state NEW -j ACCEPT 2>/dev/null; then
      sudo iptables -I INPUT 6 -p tcp --dport "$port" -m state --state NEW -j ACCEPT
    fi
  done
  sudo netfilter-persistent save >/dev/null 2>&1 || sudo sh -c 'iptables-save > /etc/iptables/rules.v4'
fi

IP=$(curl -fsS https://api.ipify.org || true)
if [ -n "$IP" ]; then
  echo ">> IP pública: $IP"
  echo "   Sin dominio propio puedes usar: EVOLUTION_DOMAIN=wa.${IP//./-}.sslip.io"
fi
echo ">> Listo. Cierra sesión SSH y vuelve a entrar para usar docker sin sudo."
