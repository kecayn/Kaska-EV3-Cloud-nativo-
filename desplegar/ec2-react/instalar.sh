#!/usr/bin/env bash
# EC2-1 React: nginx sirviendo el build de React (carpeta dist/ compilada en tu PC).
set -euo pipefail
cd "$(dirname "$0")"
[ -f dist/index.html ] || { echo "Falta dist/index.html (compila React en tu PC y copia la carpeta dist aquí)"; exit 1; }
command -v nginx >/dev/null || { sudo apt-get update && sudo apt-get install -y nginx; }
sudo mkdir -p /var/www/mesatech && sudo rm -rf /var/www/mesatech/*
sudo cp -r dist/* /var/www/mesatech/
sudo chmod -R a+rX /var/www/mesatech   # nginx debe poder leer (archivos copiados desde Windows)
sudo cp mesatech-frontend.conf /etc/nginx/sites-available/mesatech-frontend
sudo ln -sf /etc/nginx/sites-available/mesatech-frontend /etc/nginx/sites-enabled/mesatech-frontend
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl enable --now nginx && sudo systemctl reload nginx
curl -sI http://localhost | head -1
echo "Listo. En tu PC: ssh -i .\\EV3-Examen.pem -N -L 5173:localhost:80 ubuntu@54.159.230.92  y abre http://localhost:5173"
