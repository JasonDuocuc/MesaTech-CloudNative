import csv
import datetime as dt
import json
import os
from pathlib import Path
import subprocess
import time
import urllib.parse
import urllib.request
import uuid

BROKER=os.environ.get("KAFKA_BOOTSTRAP_SERVERS","172.31.19.98:9092")
CONTROL=os.environ.get("LAG_CONTROL_URL","http://172.31.31.77:8081/internal/ep3/lag")
GROUP="mesatech-creadas-ep3"
TOPIC="mesatech.solicitudes.creadas"
IMAGE="apache/kafka:4.1.1"
OUT=Path("evidencias")/dt.datetime.now(dt.timezone.utc).strftime("lag-%Y%m%d-%H%M%S")
OUT.mkdir(parents=True)

def utc(): return dt.datetime.now(dt.timezone.utc).isoformat()

def cli(tool,*args,data=None):
    command=["sudo","docker","run","--rm","-i","--network","host","--entrypoint","/opt/kafka/bin/"+tool+".sh",IMAGE,"--bootstrap-server",BROKER,*args]
    return subprocess.run(command,input=data,text=True,check=True,capture_output=True).stdout

def control(path="",params=None,post=False):
    url=CONTROL+path+("?"+urllib.parse.urlencode(params) if params else "")
    with urllib.request.urlopen(urllib.request.Request(url,method="POST" if post else "GET"),timeout=60) as r: return json.load(r)

def wait_for(predicate,timeout=90):
    start=time.monotonic()
    while time.monotonic()-start<timeout:
        value=predicate()
        if value: return value
        time.sleep(1)
    raise RuntimeError("Tiempo de espera agotado")

def murmur2(data):
    m=0x5bd1e995; h=(0x9747b28c^len(data))&0xffffffff
    n=len(data)//4
    for i in range(n):
        k=int.from_bytes(data[i*4:i*4+4],"little"); k=(k*m)&0xffffffff; k^=k>>24; k=(k*m)&0xffffffff
        h=((h*m)&0xffffffff)^k
    rem=data[n*4:]
    if rem: h^=int.from_bytes(rem,"little"); h=(h*m)&0xffffffff
    h^=h>>13; h=(h*m)&0xffffffff; h^=h>>15
    return h&0xffffffff

keys={}
for k in range(910000,911000):
    p=(murmur2(str(k).encode())&0x7fffffff)%3
    keys.setdefault(p,str(k))
    if len(keys)==3: break

def snapshot(writer,c,phase):
    text=cli("kafka-consumer-groups","--group",GROUP,"--describe")
    rows=[]
    for line in text.splitlines():
        v=line.split()
        if len(v)>=6 and v[0]==GROUP and v[1]==TOPIC and v[2].isdigit():
            if not all(x.isdigit() for x in v[3:6]): continue
            p,cur,end,lag=map(int,v[2:6]); assert end-cur==lag
            rows.append((p,cur,end,lag))
    for p,cur,end,lag in rows: writer.writerow([utc(),c,phase,GROUP,TOPIC,p,cur,end,lag])
    if len(rows)==3:
        writer.writerow([utc(),c,phase,GROUP,TOPIC,"TOTAL","","",sum(x[3] for x in rows)])
        return sum(x[3] for x in rows)
    return None

def batch(n):
    events=[]
    for i in range(n):
        key=keys[i%3]
        obj={"eventId":str(uuid.uuid4()),"tipoEvento":"SOLICITUD_CREADA","fechaEvento":utc(),"solicitudId":int(key),"prioridadNombre":"Alta" if i%2==0 else "Media"}
        events.append((key,obj))
    return events

def publish(events,topic=TOPIC):
    cli("kafka-console-producer","--topic",topic,"--property","parse.key=true","--property","key.separator=|","--producer-property","acks=all",data="".join(k+"|"+json.dumps(e,separators=(",",":"))+"\n" for k,e in events))

with (OUT/"lag.csv").open("w",newline="") as f,(OUT/"resumen.csv").open("w",newline="") as sf:
    writer=csv.writer(f); writer.writerow(["utc","concurrencia","fase","grupo","topico","particion","current_offset","log_end_offset","lag"])
    summary=csv.writer(sf); summary.writerow(["concurrencia","volumen","lag_inicial","recuperacion_s_observada","eventos_s_observados"])
    try:
        for c in (1,3):
            control("/config",{"concurrencia":c,"demoraMs":200},True)
            def asignacion():
                txt=cli("kafka-consumer-groups","--group",GROUP,"--describe","--members","--verbose")
                lines=[x.split() for x in txt.splitlines() if x.split() and x.split()[0]==GROUP]
                return txt if len(lines)==c else None
            (OUT/f"asignacion-{c}.txt").write_text(wait_for(asignacion))
            control("/reanudar",post=True)
            publish(batch(3))
            wait_for(lambda: snapshot(writer,c,"ANTES")==0)
            control("/pausar",post=True)
            wait_for(lambda: control()["pausado"])
            events=batch(90)
            (OUT/f"lote-{c}.jsonl").write_text("".join(json.dumps({"key":k,**e})+"\n" for k,e in events))
            publish(events)
            pending=snapshot(writer,c,"ACUMULACION")
            if pending!=len(events): raise RuntimeError(f"Lag esperado {len(events)}, obtenido {pending}; no enviar otras creaciones durante la medición")
            otros=[("mesatech.solicitudes.estados", {"tipoEvento":"SOLICITUD_ESTADO_CAMBIADO","solicitudId":910000,"estadoAnterior":"EN_PROCESO","estadoNuevo":"RESUELTA"}), ("mesatech.catalogo.prioridades", {"tipoEvento":"PRIORIDAD_MODIFICADA","prioridadId":910000,"nombreAnterior":"Alta","nombreNuevo":"Urgente"})]
            with (OUT/f"otros-topicos-{c}.jsonl").open("w") as other:
                for topic,body in otros:
                    e={"eventId":str(uuid.uuid4()),"fechaEvento":utc(),**body}
                    publish([("910000",e)],topic)
                    other.write(json.dumps({"topico":topic,"key":"910000",**e})+"\n")
            start=time.monotonic(); control("/reanudar",post=True)
            wait_for(lambda: snapshot(writer,c,"RECUPERACION")==0,180)
            elapsed=time.monotonic()-start
            summary.writerow([c,len(events),pending,round(elapsed,3),round(len(events)/elapsed,3)]); f.flush(); sf.flush()
    finally:
        control("/reanudar",post=True)
        control("/config",{"concurrencia":3,"demoraMs":0},True)
print(OUT)
