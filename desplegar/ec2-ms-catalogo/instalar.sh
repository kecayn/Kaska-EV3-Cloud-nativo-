#!/usr/bin/env bash
# Instala Java 21 y deja ms-catalogo como servicio systemd (arranca solo al reiniciar la EC2).
# Requiere en esta carpeta: ms-catalogo.jar (compilado en tu PC) y .env (con las claves ya puestas).
set -euo pipefail
cd "$(dirname "$0")"
sed -i 's/\r$//' .env *.sql 2>/dev/null || true   # por si se editaron en Windows
[ -f ms-catalogo.jar ] || { echo "Falta ms-catalogo.jar en esta carpeta"; exit 1; }
grep -q CAMBIAR_ .env rds-catalogo.sql && { echo ".env o rds-catalogo.sql todavía tienen CAMBIAR_... Edita con: nano .env  y  nano rds-catalogo.sql"; exit 1; }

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
  HOST=$(grep ^CATALOGO_DB_HOST= .env | cut -d= -f2)
  echo "== Ejecutando rds-catalogo.sql en $HOST (escribe la clave maestra de admin)"
  mysql -h "$HOST" -u admin -p < rds-catalogo.sql && touch .sql_aplicado
  mysql -h "$HOST" -u admin -p -e "SELECT @@hostname; SHOW DATABASES;"
fi
sudo mkdir -p /opt/mesatech/ms-catalogo /opt/mesatech/logs
sudo cp ms-catalogo.jar .env /opt/mesatech/ms-catalogo/
sudo chmod 600 /opt/mesatech/ms-catalogo/.env
sudo chown -R ubuntu:ubuntu /opt/mesatech
sudo cp mesatech-catalogo.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable mesatech-catalogo
sudo systemctl restart mesatech-catalogo
echo "== Esperando arranque (60 s)..."; sleep 60
systemctl --no-pager status mesatech-catalogo | head -12
curl -s localhost:$(grep ^SERVER_PORT .env | cut -d= -f2)/actuator/health; echo
echo "Log:  tail -f /opt/mesatech/logs/ms-catalogo.out.log"
