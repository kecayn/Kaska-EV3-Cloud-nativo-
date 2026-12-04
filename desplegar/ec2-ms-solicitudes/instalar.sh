#!/usr/bin/env bash
# Instala Java 21 y deja ms-solicitudes como servicio systemd (arranca solo al reiniciar la EC2).
# Requiere en esta carpeta: ms-solicitudes.jar (compilado en tu PC) y .env (con las claves ya puestas).
set -euo pipefail
cd "$(dirname "$0")"
sed -i 's/\r$//' .env *.sql 2>/dev/null || true   # por si se editaron en Windows
[ -f ms-solicitudes.jar ] || { echo "Falta ms-solicitudes.jar en esta carpeta"; exit 1; }
grep -q CAMBIAR_ .env rds-solicitudes.sql && { echo ".env o rds-solicitudes.sql todavía tienen CAMBIAR_... Edita con: nano .env  y  nano rds-solicitudes.sql"; exit 1; }

if [ ! -f /swapfile ]; then
  echo "== Creando swap de 2 GB (t3.micro tiene 1 GB de RAM)"
  sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
fi
free -h

command -v java >/dev/null || { sudo apt-get update && sudo apt-get install -y openjdk-21-jre-headless mysql-client; }
java -version
# Crear BD, usuario y tablas en RDS (solo la primera vez). Pide la clave MAESTRA del RDS (usuario admin).
if [ ! -f .sql_aplicado ]; then
  HOST=$(grep ^SOLICITUDES_DB_HOST= .env | cut -d= -f2)
  echo "== Ejecutando rds-solicitudes.sql en $HOST (escribe la clave maestra de admin)"
  mysql -h "$HOST" -u admin -p < rds-solicitudes.sql && touch .sql_aplicado
  mysql -h "$HOST" -u admin -p -e "SELECT @@hostname; SHOW DATABASES;"
fi
sudo mkdir -p /opt/mesatech/ms-solicitudes /opt/mesatech/logs
sudo cp ms-solicitudes.jar .env /opt/mesatech/ms-solicitudes/
sudo chmod 600 /opt/mesatech/ms-solicitudes/.env
sudo chown -R ubuntu:ubuntu /opt/mesatech
sudo cp mesatech-solicitudes.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable mesatech-solicitudes
sudo systemctl restart mesatech-solicitudes
echo "== Esperando arranque (60 s)..."; sleep 60
systemctl --no-pager status mesatech-solicitudes | head -12
curl -s localhost:$(grep ^SERVER_PORT .env | cut -d= -f2)/actuator/health; echo
echo "Log:  tail -f /opt/mesatech/logs/ms-solicitudes.out.log"
