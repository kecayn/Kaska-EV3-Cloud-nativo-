#!/usr/bin/env bash
# Instala Java 21 y deja bff como servicio systemd (arranca solo al reiniciar la EC2).
# Requiere en esta carpeta: bff.jar (compilado en tu PC) y .env (con las claves ya puestas).
set -euo pipefail
cd "$(dirname "$0")"
sed -i 's/\r$//' .env 2>/dev/null || true
[ -f bff.jar ] || { echo "Falta bff.jar en esta carpeta"; exit 1; }

if [ ! -f /swapfile ]; then
  echo "== Creando swap de 2 GB (t3.micro tiene 1 GB de RAM)"
  sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
fi
free -h

command -v java >/dev/null || { sudo apt-get update && sudo apt-get install -y openjdk-21-jre-headless; }
java -version
sudo mkdir -p /opt/mesatech/bff /opt/mesatech/logs
sudo cp bff.jar .env /opt/mesatech/bff/
sudo chmod 600 /opt/mesatech/bff/.env
sudo chown -R ubuntu:ubuntu /opt/mesatech
sudo cp mesatech-bff.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable mesatech-bff
sudo systemctl restart mesatech-bff
echo "== Esperando arranque (60 s)..."; sleep 60
systemctl --no-pager status mesatech-bff | head -12
curl -s localhost:$(grep ^SERVER_PORT .env | cut -d= -f2)/actuator/health; echo
echo "Log:  tail -f /opt/mesatech/logs/bff.out.log"
