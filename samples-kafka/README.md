# Contratos Kafka — archivos de ejemplo (autoría del equipo)

| Tópico (3 particiones) | Key | Válido | Inválido | Regla que infringe el inválido |
|---|---|---|---|---|
| `mesatech.solicitud.creada` | `solicitudId` (501) | `topico1-solicitud-creada-VALIDO.json` → **ATENCION_PREFERENTE** (ALTA) | `topico1-solicitud-creada-INVALIDO.json` | `prioridadCodigo: "URGENTE"` → `@Pattern(ALTA\|MEDIA\|BAJA)` |
| `mesatech.solicitud.estado-cambiado` | `solicitudId` (501) | `topico2-estado-cambiado-VALIDO.json` → **SALIDA_ATENCION** (EN_PROCESO→RESUELTA) | `topico2-estado-cambiado-INVALIDO.json` | `estadoNuevo: "TERMINADA"` → `@Pattern` de estados del flujo |
| `mesatech.prioridad.nombre-cambiado` | `prioridadId` (1) | `topico3-prioridad-nombre-VALIDO.json` → **REQUIERE_REVISION** (Alta→Crítica) | `topico3-prioridad-nombre-INVALIDO.json` | `nombreNuevo: "Alt@ 2!"` → `@Pattern` solo letras y espacios |

Todos los inválidos son **JSON bien formado**: el listener los recibe como DTO tipado, la validación
`jakarta.validation` los rechaza (log `RECHAZADO` con `campo` y `motivo`, copia en `mesatech.eventos.rechazados`)
y **no** se escribe nada en RDS. El siguiente evento válido con **la misma key** se procesa normalmente.

## Prueba "inválido y luego válido con la misma key" (en la EC2 de Kafka)

```bash
cd infra/kafka
./publicar-sample.sh mesatech.solicitud.creada          501 ../../samples-kafka/topico1-solicitud-creada-INVALIDO.json
./publicar-sample.sh mesatech.solicitud.creada          501 ../../samples-kafka/topico1-solicitud-creada-VALIDO.json
./publicar-sample.sh mesatech.solicitud.estado-cambiado 501 ../../samples-kafka/topico2-estado-cambiado-INVALIDO.json
./publicar-sample.sh mesatech.solicitud.estado-cambiado 501 ../../samples-kafka/topico2-estado-cambiado-VALIDO.json
./publicar-sample.sh mesatech.prioridad.nombre-cambiado 1   ../../samples-kafka/topico3-prioridad-nombre-INVALIDO.json
./publicar-sample.sh mesatech.prioridad.nombre-cambiado 1   ../../samples-kafka/topico3-prioridad-nombre-VALIDO.json
```

Si repites la prueba, el válido aparecerá como `DUPLICADO_OMITIDO` (mismo `eventId`). Para una corrida nueva usa
`NUEVO_ID=1 ./publicar-sample.sh ...` (genera `eventId` y `fechaEvento` nuevos sin modificar el archivo).

Verificación:
```bash
# EC2 B: log operativo
grep -E '"key":"501"' /opt/mesatech/logs/operacion.jsonl | tail -n 6
# EC2 B: RDS Solicitudes
mysql ... -e "SELECT * FROM mesatech_solicitudes.evento_procesado WHERE clave='501';"
# EC2 C: tópico de rechazos con headers mesatech-campo / mesatech-motivo
../infra/kafka/ver-rechazos.sh
```

> Nota tópico 1/2: los eventos de ejemplo usan `solicitudId` 501, que no necesita existir en la tabla `solicitud`
> (el consumidor registra el resultado de atención/seguimiento por ID). Para la demostración principal usa el flujo
> real desde React, que origina el evento desde la operación de negocio.
