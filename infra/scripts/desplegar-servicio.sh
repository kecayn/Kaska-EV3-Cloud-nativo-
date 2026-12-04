#!/usr/bin/env bash
# Compila y despliega un servicio Spring Boot como unidad systemd en ESTA EC2.
# Uso (desde la raíz del repo): ./infra/scripts/desplegar-servicio.sh ms-catalogo|ms-solicitudes|bff
set -euo pipefail
SVC=${1:?servicio}
case "$SVC" in ms-catalogo) UNIT=catalogo;; ms-solicitudes) UNIT=solicitudes;; bff) UNIT=bff;; *) echo "servicio inválido"; exit 1;; esac
(cd "$SVC" && mvn -q -DskipTests package)
mkdir -p /opt/mesatech/$SVC /opt/mesatech/logs
cp "$SVC/target/$SVC.jar" /opt/mesatech/$SVC/
[ -f /opt/mesatech/$SVC/.env ] || { cp "$SVC/.env.example" /opt/mesatech/$SVC/.env; chmod 600 /opt/mesatech/$SVC/.env;
  echo ">> Edita /opt/mesatech/$SVC/.env con los valores reales y vuelve a ejecutar."; exit 0; }
sudo cp infra/systemd/mesatech-$UNIT.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable mesatech-$UNIT
sudo systemctl restart mesatech-$UNIT
sleep 3; systemctl --no-pager status mesatech-$UNIT | head -15
echo "Logs: tail -f /opt/mesatech/logs/$SVC.out.log   |  operativo: tail -f /opt/mesatech/logs/operacion.jsonl"
