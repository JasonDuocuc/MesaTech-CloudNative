#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
BROKER=${KAFKA_BOOTSTRAP_SERVERS:-172.31.19.98:9092}
for tipo in creadas estados prioridades; do
  case "$tipo" in
    prioridades) topic=mesatech.catalogo.prioridades ;;
    *) topic=mesatech.solicitudes.$tipo ;;
  esac
  python3 - "$tipo" <<'PY2' | sudo docker exec -i mesatech-kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server "$BROKER" --topic "$topic" --property parse.key=true --property key.separator='|' --producer-property acks=all
import json,sys,uuid
from datetime import datetime,timezone
from pathlib import Path
for estado in ['invalido','valido']:
    data=json.loads(Path(f'json/{sys.argv[1]}-{estado}.json').read_text())
    data['eventId']=str(uuid.uuid4())
    data['fechaEvento']=datetime.now(timezone.utc).isoformat()
    key=data.get('solicitudId',data.get('prioridadId'))
    print(f'{key}|'+json.dumps(data,separators=(',',':')))
    print(f'{sys.argv[1]} {estado} eventId={data["eventId"]} key={key}',file=sys.stderr)
PY2
done
