import { useEffect, useState } from "react";
import { http } from "../api/http";
import { legible } from "../utils/formato";

type Resultado = {
    eventId: string;
    entidadId: number;
    topico: string;
    particion: number;
    offset: number;
    decision: string;
    valorAnterior: string | null;
    valorNuevo: string | null;
    fechaProcesado: string;
};

export default function SeguimientoKafka({ recurso }: { recurso: "solicitudes" | "prioridades" }) {
    const [filas, setFilas] = useState<Resultado[]>([]);
    const [eventId, setEventId] = useState("");
    const [error, setError] = useState("");
    const [cargando, setCargando] = useState(false);
    async function consultar(id: string) {
        setCargando(true);
        setError("");
        try {
            setFilas(await http<Resultado[]>(`/v1/seguimiento/${recurso}${id ? `?eventId=${encodeURIComponent(id)}` : ""}`));
        } catch (e) {
            setError(e instanceof Error ? e.message : "No se pudo obtener el seguimiento.");
        } finally { setCargando(false); }
    }
    useEffect(() => { void consultar(""); }, [recurso]);
    return <section className="panel">
        <div className="encabezado-seccion"><h3>Seguimiento Kafka: {recurso}</h3><span className="contador">{filas.length} registros</span></div>
        <form onSubmit={e => { e.preventDefault(); void consultar(eventId.trim()); }}>
            <label>Identificador del evento <input value={eventId} onChange={e => setEventId(e.target.value)} placeholder="UUID del evento (opcional)" /></label>
            <button className="btn-primario" disabled={cargando}>{cargando ? "Consultando..." : "Consultar / actualizar"}</button>
        </form>
        {error && <p className="mensaje-error">{error}</p>}
        {!error && !cargando && filas.length === 0 && <p className="vacio">Sin resultados registrados.</p>}
        {filas.length > 0 && <div className="tabla-scroll"><table className="tabla"><thead><tr><th>Entidad</th><th>Decisión</th><th>Anterior</th><th>Nuevo</th><th>Partición / offset</th><th>Evento</th><th>UTC</th></tr></thead><tbody>
            {filas.map(f => <tr key={f.eventId}><td>{f.entidadId}</td><td>{legible(f.decision)}</td><td>{f.valorAnterior ?? "—"}</td><td>{f.valorNuevo ?? "—"}</td><td>{f.particion} / {f.offset}</td><td><code>{f.eventId}</code></td><td>{f.fechaProcesado}</td></tr>)}
        </tbody></table></div>}
    </section>;
}
