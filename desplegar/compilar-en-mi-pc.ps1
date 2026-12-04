# Ejecutar en tu PC (PowerShell) desde la carpeta mesatech-cloud:
#   powershell -ExecutionPolicy Bypass -File .\desplegar\compilar-en-mi-pc.ps1
# Compila los 3 .jar y React, y los deja dentro de la carpeta de cada EC2.
$ErrorActionPreference = "Stop"
$raiz = Split-Path -Parent $PSScriptRoot
foreach ($s in @("ms-catalogo","ms-solicitudes","bff")) {
  Write-Host "== Compilando $s" -ForegroundColor Cyan
  Push-Location "$raiz\$s"; mvn -q -DskipTests package; Pop-Location
  Copy-Item "$raiz\$s\target\$s.jar" "$raiz\desplegar\ec2-$s\" -Force
}
if ((Get-Content "$raiz\frontend\.env.production" -Raw) -match "PEGAR_") {
  Write-Host "React NO compilado: completa frontend\.env.production (PEGAR_...) y vuelve a ejecutar." -ForegroundColor Yellow
} else {
  Write-Host "== Compilando React" -ForegroundColor Cyan
  Push-Location "$raiz\frontend"; npm install; npm run build; Pop-Location
  Remove-Item "$raiz\desplegar\ec2-react\dist" -Recurse -Force -ErrorAction SilentlyContinue
  Copy-Item "$raiz\frontend\dist" "$raiz\desplegar\ec2-react\dist" -Recurse
}
Write-Host "Listo. Revisa las carpetas desplegar\ec2-*" -ForegroundColor Green
