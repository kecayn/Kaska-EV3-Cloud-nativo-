#!/usr/bin/env bash
# EC2-1 (React): swap + Docker + Kafka UI (127.0.0.1:8085).
# Requisito AWS: sg-mesatech-kafka debe permitir TCP 9092 desde sg-mesatech-react.
set -euo pipefail
cd "$(dirname "$0")"
if [ ! -f /swapfile ]; then
  sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
fi
free -h
if ! command -v docker >/dev/null; then
  sudo apt-get update
  sudo apt-get install -y ca-certificates curl
  sudo install -m 0755 -d /etc/apt/keyrings
  sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
  sudo chmod a+r /etc/apt/keyrings/docker.asc
  echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "${UBUNTU_CODENAME:-$VERSION_CODENAME}") stable" | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
  sudo apt-get update
  sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-compose-plugin
  sudo usermod -aG docker "$USER"
  sudo systemctl enable --now docker
fi
echo "== Probando conexión a Kafka 172.31.27.44:9092"
if timeout 5 bash -c '</dev/tcp/172.31.27.44/9092'; then echo "   OK"; else
  echo "   NO CONECTA: agrega en sg-mesatech-kafka la regla TCP 9092 con origen sg-mesatech-react"; exit 1; fi
sudo docker compose pull
sudo docker compose up -d
echo "== Esperando arranque (40 s)"; sleep 40
sudo docker compose ps
curl -s -o /dev/null -w "Kafka UI responde: HTTP %{http_code}\n" http://127.0.0.1:8085/
echo "En tu PC abre el túnel con 2 puertos:"
echo "  ssh -i ..\\EV3-Examen.pem -N -L 5173:localhost:80 -L 8085:localhost:8085 ubuntu@54.159.230.92"
echo "  React:    http://localhost:5173"
echo "  Kafka UI: http://localhost:8085"
