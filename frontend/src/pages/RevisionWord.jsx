import { useEffect, useRef, useState } from 'react';
import { ArrowLeft, Download, FileCheck2, RefreshCw } from 'lucide-react';
import { useLocation, useNavigate } from 'react-router-dom';
import { api, mensajeError } from '../api/client';

function cargarApiOffice() {
  if (window.DocsAPI) return Promise.resolve();
  return new Promise((resolve, reject) => {
    let script = document.querySelector('script[data-onlyoffice-api]');
    if (script) { script.addEventListener('load', resolve, { once: true }); script.addEventListener('error', reject, { once: true }); return; }
    script = document.createElement('script'); script.src = '/office/web-apps/apps/api/documents/api.js';
    script.dataset.onlyofficeApi = 'true'; script.onload = resolve; script.onerror = reject; document.body.appendChild(script);
  });
}

export default function RevisionWord({ tareaId, modo }) {
  const location = useLocation();
  const navigate = useNavigate();
  const editorRef = useRef(null);
  const hostRef = useRef(null);
  const [config, setConfig] = useState(null);
  const [pdfUrl, setPdfUrl] = useState('');
  const [dirty, setDirty] = useState(false);
  const [error, setError] = useState('');
  const [cargando, setCargando] = useState(true);
  const [actualizando, setActualizando] = useState(false);
  const esEdicion = modo === 'word';
  const cerrar = () => navigate(location.pathname.startsWith('/admin/') ? '/admin/documentos' : '/documentos', { replace: true });

  const cargarPdf = async () => {
    const { data } = await api.get(`/documentos/tareas/${tareaId}/revision/vista-previa.pdf`, { responseType: 'blob' });
    setPdfUrl((old) => { if (old) URL.revokeObjectURL(old); return URL.createObjectURL(data); });
  };
  const cargarConfig = async () => {
    setCargando(true); setError('');
    try { const { data } = await api.get(`/documentos/tareas/${tareaId}/revision/word/editor-config`); setConfig(data); }
    catch (e) { setError(mensajeError(e)); }
    finally { setCargando(false); }
  };

  useEffect(() => {
    if (esEdicion) cargarConfig().catch((e) => setError(mensajeError(e)));
    else cargarPdf().catch((e) => setError(mensajeError(e))).finally(() => setCargando(false));
    return () => { editorRef.current?.destroyEditor?.(); };
  // This page intentionally loads once per selected task/mode.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tareaId, modo]);

  useEffect(() => () => { if (pdfUrl) URL.revokeObjectURL(pdfUrl); }, [pdfUrl]);

  useEffect(() => {
    if (!esEdicion || !config || config.wordDesactualizado) return undefined;
    let activo = true;
    cargarApiOffice().then(() => {
      if (!activo || !hostRef.current) return;
      editorRef.current = new window.DocsAPI.DocEditor(hostRef.current, {
        ...config,
        events: {
          onDocumentStateChange: (event) => setDirty(Boolean(event.data)),
          onError: (event) => setError(`El editor Word informó un error (${event.data?.errorCode ?? 'desconocido'}).`),
          onRequestClose: () => window.close(),
        },
      });
    }).catch(() => setError('No se pudo conectar con el editor Word. Comprueba que el servicio de documentos esté activo.'));
    return () => { activo = false; editorRef.current?.destroyEditor?.(); editorRef.current = null; };
  }, [esEdicion, config]);

  useEffect(() => {
    const warn = (event) => { if (dirty) { event.preventDefault(); event.returnValue = ''; } };
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);

  const regenerar = async () => {
    if (!window.confirm('Esto reemplazará el borrador Word con la valorización guardada. Se perderán las ediciones Word actuales. ¿Continuar?')) return;
    setActualizando(true); setError('');
    try { await api.post(`/documentos/tareas/${tareaId}/revision/word/actualizar`); editorRef.current?.destroyEditor?.(); editorRef.current = null; await cargarConfig(); setDirty(false); }
    catch (e) { setError(mensajeError(e)); } finally { setActualizando(false); }
  };

  const descargarBorrador = async () => {
    if (dirty) { setError('Espera a que ONLYOFFICE termine de guardar antes de descargar el borrador.'); return; }
    try {
      const { data } = await api.get(`/documentos/tareas/${tareaId}/revision/word/descargar`, { responseType: 'blob' });
      const url = URL.createObjectURL(data); const link = document.createElement('a');
      link.href = url; link.download = `informe-${tareaId}-borrador.docx`; link.click(); URL.revokeObjectURL(url);
    } catch (e) { setError(mensajeError(e)); }
  };

  return <div className="revision-pestana revision-word-pestana">
    <header className="revision-barra"><button className="btn btn-secundario" onClick={() => { if (!dirty || window.confirm('Hay cambios Word sin sincronizar. ¿Cerrar esta pantalla?')) cerrar(); }}><ArrowLeft size={17}/> Volver</button><div><strong>{esEdicion ? 'Editar Word' : 'Vista previa del informe Word'}</strong><span>Tarea {tareaId} · Guardado independiente</span></div><span className={`revision-estado${dirty?' revision-sin-guardar':''}`}>{dirty?'Cambios pendientes de sincronizar':'Borrador Word'}</span></header>
    {error && <div className="error-banner">{error}</div>}
    {cargando ? <p className="revision-cargando">Cargando documento…</p> : esEdicion ? (
      config?.wordDesactualizado ? <section className="tarjeta-documento revision-alerta-stale"><h2>El Word requiere actualización</h2><p>La valorización se modificó después de crear este borrador. Actualiza el Word para incluir los últimos datos. Esta acción reemplazará las ediciones previas del Word.</p><button className="btn btn-primario" disabled={actualizando} onClick={regenerar}><RefreshCw size={17}/>{actualizando?'Actualizando…':'Actualizar Word desde valorización'}</button></section>
        : <><div className="revision-editor-word" ref={hostRef}/><p className="descripcion revision-word-ayuda">Edita el informe directamente aquí. Usa Guardar en la barra de ONLYOFFICE; los cambios se sincronizan con el servidor. Antes de cerrar, espera la confirmación de guardado. Después vuelve a la pestaña de valorización para generar el informe definitivo. <button className="btn btn-secundario" disabled={dirty} onClick={descargarBorrador}><Download size={16}/> Descargar borrador Word</button></p></>
    ) : <main className="revision-vista revision-pdf-vista">{pdfUrl && <iframe title="Vista previa del informe" src={pdfUrl}/>}</main>}
    {!esEdicion && <footer className="revision-acciones"><button className="btn btn-secundario" onClick={() => { const base=window.location.pathname.includes('/admin/')?'/admin/documentos':'/documentos'; window.open(`${base}/${tareaId}/word`,'_blank','noopener'); }}><FileCheck2 size={17}/> Editar Word</button></footer>}
  </div>;
}
