#!/usr/bin/env bash
# Prepara una VM Ubuntu (Oracle Cloud, ARM) para correr Bookflow.
# Uso: bash deploy/oracle/setup-vm.sh
set -euo pipefail

echo ">> Instalando Docker..."
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker "$USER"
fi

echo ">> Abriendo puertos 80 y 443 en el firewall de la VM (iptables)..."
# Las imágenes Ubuntu de Oracle traen una regla REJECT; insertamos antes de ella.
for port in 80 443; do
  if ! sudo iptables -C INPUT -p tcp --dport "$port" -m state --state NEW -j ACCEPT 2>/dev/null; then
    sudo iptables -I INPUT 6 -p tcp --dport "$port" -m state --state NEW -j ACCEPT
  fi
done
sudo apt-get install -y iptables-persistent >/dev/null 2>&1 || true
sudo netfilter-persistent save || true

echo ">> Listo. Cierra sesión SSH y vuelve a entrar para usar docker sin sudo."
