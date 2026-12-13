import { useCallback, useEffect, useMemo, useState } from 'react';
import { Check, FileCheck2, X, Trash2 } from 'lucide-react';
import { useLocation, useNavigate } from 'react-router-dom';
import { api, mensajeError } from '../api/client';

const clp = new Intl.NumberFormat('es-CL', { maximumFractionDigits: 0 });
const parseMonto = (value) => BigInt(String(value || '').replace(/\D/g, '') || '0');
const criticidadClase = (value) => ({ GRAVE: 'grave', MEDIA: 'media', LEVE: 'leve' }[String(value || '').toUpperCase()] || 'sin-asignar');

export default function RevisionValorizacion({ tareaId }) {
  const location = useLocation();
  const navigate = useNavigate();
  const [revision, setRevision] = useState(null);
  const [filas, setFilas] = useState([]);
  const [comentarios, setComentarios] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const [dirty, setDirty] = useState(false);
  const [finalizando, setFinalizando] = useState(false);

  const cargarRevision = useCallback(async () => {
    try {
      const { data } = await api.get(`/documentos/tareas/${tareaId}/revision`);
      setRevision(data);
      if (!dirty) {
        setFilas(data.filas || []);
        setComentarios(data.informacionAdicional || '');
      }
    } catch (e) { setError(mensajeError(e)); }
  }, [tareaId, dirty]);

  useEffect(() => {
    cargarRevision();
    const intervalo = window.setInterval(cargarRevision, 5000);
    return () => window.clearInterval(intervalo);
  }, [cargarRevision]);
  useEffect(() => {
    const warn = (event) => { if (dirty) { event.preventDefault(); event.returnValue = ''; } };
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);

  const subtotal = useMemo(() => filas.reduce((sum, row) => sum + parseMonto(row.valorReparacion), 0n), [filas]);
  const iva = (subtotal * 19n + 50n) / 100n;
  const change = (id, key, value) => { setDirty(true); setFilas((xs) => xs.map((x) => x.id === id ? { ...x, [key]: value } : x)); };
  const save = async () => {
    setSaving(true); setError('');
    try {
      const { data } = await api.put(`/documentos/tareas/${tareaId}/revision`, { filas, informacionAdicional: comentarios });
      setRevision(data); setFilas(data.filas || []); setComentarios(data.informacionAdicional || ''); setDirty(false);
      window.alert('Valorización guardada. Si Word aparece desactualizado, actualízalo antes de editarlo o generar el informe definitivo.');
    } catch (e) { setError(mensajeError(e)); } finally { setSaving(false); }
  };
  const finalize = async () => {
    if (dirty) { setError('Guarda primero los cambios de valorización.'); return; }
    if (revision?.estado !== 'VALORIZACION_GUARDADA') {
      setError('Guarda la valorización antes de generar el informe definitivo.'); return;
    }
    if (revision?.wordEdicionAbierta) {
      setError('Guarda la edición y pulsa Cerrar en la pestaña Word antes de continuar.'); return;
    }
    if (revision?.wordDesactualizado) {
      setError('Actualiza el Word con la valorización guardada, guarda la edición y cierra la pestaña Word antes de continuar.'); return;
    }
    if (!window.confirm('¿Generar ahora el informe definitivo? Una vez generado, la valorización y el Word quedarán bloqueados para edición.')) return;
    setFinalizando(true); setError('');
    try {
      await api.post(`/documentos/tareas/${tareaId}/revision/finalizar`);
      setRevision((current) => ({ ...current, informeFinalizado: true, estado: 'FINALIZADO' }));
    } catch (e) { setError(mensajeError(e)); } finally { setFinalizando(false); }
  };

  const volverADocumentos = () => navigate(location.pathname.startsWith('/admin/') ? '/admin/documentos' : '/documentos', { replace: true });
  const cerrar = () => {
    if (dirty || saving || finalizando) return;
    window.close();
    window.setTimeout(() => {
      if (!window.closed) volverADocumentos();
    }, 150);
  };

  const avisoFlujo = dirty
    ? revision?.wordEdicionAbierta
      ? 'Word sigue abierto. Cierra esa pestaña antes de guardar cambios en la valorización.'
      : 'Guarda los cambios de valorización para continuar.'
    : revision?.wordEdicionAbierta
      ? 'Word sigue abierto. Guarda la edición y pulsa Cerrar en esa pestaña.'
    : revision?.estado !== 'VALORIZACION_GUARDADA'
      ? 'Primero completa y guarda la valorización.'
      : revision?.wordDesactualizado
        ? 'Word no incluye la última valorización. Actualízalo, guarda la edición y cierra esa pestaña.'
        : 'Listo para generar el informe definitivo.';
  const puedeFinalizar = Boolean(revision)
    && !saving && !dirty && !finalizando
    && revision.estado === 'VALORIZACION_GUARDADA'
    && !revision.wordEdicionAbierta && !revision.wordDesactualizado;

  if (revision?.informeFinalizado) return <div className="revision-pestana">
    <header className="revision-barra"><span aria-hidden="true"/><div><strong>Valorización de servicios</strong><span>Tarea {tareaId}</span></div><span className="revision-estado definitivo">Informe definitivo</span></header>
    <main className="revision-editor"><div className="tarjeta-documento"><h2>Informe definitivo generado</h2><p>La valorización quedó cerrada y ya no admite cambios.</p><button className="btn btn-primario" onClick={async () => { try { const { data } = await api.get(`/documentos/tareas/${tareaId}/informe-final.docx`, { responseType: 'blob' }); const url=URL.createObjectURL(data); const link=document.createElement('a'); link.href=url; link.download=`informe-${tareaId}.docx`; link.click(); URL.revokeObjectURL(url); } catch (e) { setError(mensajeError(e)); } }}><FileCheck2 size={17}/> Descargar Word definitivo</button>{error && <div className="error-banner">{error}</div>}</div></main>
    <footer className="revision-acciones"><button className="btn btn-secundario" onClick={cerrar}><X size={17}/> Cerrar</button></footer>
  </div>;
  return <div className="revision-pestana">
    <header className="revision-barra"><span aria-hidden="true"/><div><strong>Valorización de servicios</strong><span>Tarea {tareaId}</span></div><span className="revision-estado">Borrador independiente</span></header>
    {error && <div className="error-banner">{error}</div>}
    {revision && <div className={`revision-flujo-aviso${puedeFinalizar ? ' listo' : ''}`} role="status">{avisoFlujo}</div>}
    {!revision ? <p>Cargando valorización…</p> : <main className="revision-editor"><div className="valorizacion-hoja">
      <h2>Rendición de servicios</h2><div className="valorizacion-scroll"><table className="tabla-valorizacion"><thead><tr><th>Piso</th><th>Ubicación</th><th>Descripción</th><th>Tipo tablero</th><th>Tamaño</th><th>Observaciones</th><th>Criticidad</th><th>Valor reparación</th><th/></tr></thead><tbody>
        {filas.map((f) => <tr key={f.id}><td>{f.piso}</td><td>{f.ubicacion}</td><td>{f.descripcion}</td><td>{f.tipoTablero}</td><td>{f.tamanioTablero}</td><td><textarea value={f.observacion} onChange={(e) => change(f.id,'observacion',e.target.value)}/></td><td><select className={`criticidad-select criticidad-${criticidadClase(f.criticidad)}`} value={f.criticidad || ''} onChange={(e) => change(f.id,'criticidad',e.target.value)}><option value="">Seleccionar</option><option value="GRAVE">Grave</option><option value="MEDIA">Media</option><option value="LEVE">Leve</option></select></td><td><label className="valor-reparacion-celda"><span>$</span><input inputMode="numeric" value={f.valorReparacion ? clp.format(parseMonto(f.valorReparacion)) : ''} placeholder="Escribir valor" onChange={(e) => change(f.id,'valorReparacion',e.target.value.replace(/\D/g,''))}/></label></td><td><button className="icono-btn" title="Eliminar fila" onClick={() => {setDirty(true);setFilas((xs)=>xs.filter((x)=>x.id!==f.id));}}><Trash2 size={16}/></button></td></tr>)}
      </tbody></table></div><div className="valorizacion-totales"><div><span>Subtotal neto</span><strong>$ {clp.format(subtotal)}</strong></div><div><span>IVA (19 %)</span><strong>$ {clp.format(iva)}</strong></div><div><span>Total</span><strong>$ {clp.format(subtotal+iva)}</strong></div></div><label className="valorizacion-informacion-adicional"><strong>Comentarios finales</strong><textarea rows={4} maxLength={5000} value={comentarios} placeholder="Escriba aquí sus comentarios u observaciones finales..." onChange={(e)=>{setDirty(true);setComentarios(e.target.value);}}/></label></div></main>}
    <footer className="revision-acciones">
      <button className="btn btn-accion-guardar" disabled={!revision || saving || revision?.informeFinalizado || revision?.wordEdicionAbierta} title={revision?.wordEdicionAbierta ? 'Cierra la pestaña Word antes de guardar la valorización.' : undefined} onClick={save}><Check size={17}/>{saving?'Guardando…':'Guardar valorización'}</button>
      {!revision?.informeFinalizado && <button className="btn btn-accion-finalizar" disabled={!puedeFinalizar} title={!puedeFinalizar ? avisoFlujo : undefined} onClick={finalize}><FileCheck2 size={17}/>{finalizando?'Generando…':'Generar informe definitivo'}</button>}
      <button className="btn btn-accion-cerrar" disabled={!revision || dirty || saving || finalizando} onClick={cerrar} title={dirty ? 'Guarda los cambios antes de cerrar.' : undefined}><X size={17}/> Cerrar</button>
    </footer>
  </div>;
}
