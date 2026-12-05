#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -ne 2 ]; then printf 'Uso: %s archivo.pem carpeta-evidencias\n' "$0" >&2; exit 1; fi
KEY=$1
OUT=$2
mkdir -p "$OUT"
ssh -i "$KEY" ubuntu@184.193.105.51 'sudo docker logs mesatech-catalogo 2>&1 | grep "utc=.* nivel=.* servicio="' > "$OUT/catalogo.log"
ssh -i "$KEY" ubuntu@34.198.190.254 'sudo docker logs mesatech-solicitudes 2>&1 | grep "utc=.* nivel=.* servicio="' > "$OUT/solicitudes.log"
cat "$OUT/catalogo.log" "$OUT/solicitudes.log" | sed -E 's/^.*(utc=)/\1/' | sort > "$OUT/operacion.log"
printf '%s\n' "$OUT/operacion.log"
