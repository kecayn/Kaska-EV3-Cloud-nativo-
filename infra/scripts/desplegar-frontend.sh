#!/usr/bin/env bash
# EC2-1 (Ubuntu 24.04): instala nginx + Node, compila React y lo publica en /var/www/mesatech.
# Uso (desde la raíz del repo):  ./infra/scripts/desplegar-frontend.sh
# Requiere frontend/.env.production (copiar de frontend/.env.example y completar).
set -euo pipefail
if ! command -v nginx >/dev/null || ! command -v npm >/dev/null; then
  sudo apt-get update
  sudo apt-get install -y nginx nodejs npm
fi
node -v; npm -v
[ -f frontend/.env.production ] || { cp frontend/.env.example frontend/.env.production;
  echo ">> Completa frontend/.env.production y vuelve a ejecutar."; exit 0; }
(cd frontend && npm ci || npm install) && (cd frontend && npm run build)
sudo mkdir -p /var/www/mesatech
sudo rm -rf /var/www/mesatech/*
sudo cp -r frontend/dist/* /var/www/mesatech/
sudo cp infra/nginx/mesatech-frontend.conf /etc/nginx/sites-available/mesatech-frontend
sudo ln -sf /etc/nginx/sites-available/mesatech-frontend /etc/nginx/sites-enabled/mesatech-frontend
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl enable --now nginx && sudo systemctl reload nginx
curl -sI http://localhost | head -1
echo "Frontend publicado. Accede con túnel SSH: ssh -i labsuser.pem -L 5173:localhost:80 ubuntu@<IP-publica-EC2-1>  y abre http://localhost:5173"
