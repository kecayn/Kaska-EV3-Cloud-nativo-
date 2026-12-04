#!/usr/bin/env bash
# EC2-5 (RabbitMQ) y EC2-6 (Kafka), Ubuntu 24.04 LTS: instala Docker Engine + plugin Compose desde el repositorio oficial de Docker.
# Ref: https://docs.docker.com/engine/install/ubuntu/
set -euo pipefail
sudo apt-get update
sudo apt-get install -y ca-certificates curl
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "${UBUNTU_CODENAME:-$VERSION_CODENAME}") stable" \
  | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo usermod -aG docker "$USER"
sudo systemctl enable --now docker
docker --version || sudo docker --version
docker compose version || sudo docker compose version
echo "Cierra la sesión SSH y vuelve a entrar para usar docker sin sudo."
