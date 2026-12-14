import { useCallback, useEffect, useRef, useState } from 'react';
import { Check, Download, Pencil, RefreshCw, X } from 'lucide-react';
import { useLocation, useNavigate } from 'react-router-dom';
import { api, mensajeError, mensajeErrorBlob } from '../api/client';

function cargarApiOffice() {
  if (window.DocsAPI) return Promise.resolve();
  return new Promise((resolve, reject) => {
    let script = document.querySelector('script[data-onlyoffice-api]');
    if (script) {
      script.addEventListener('load', resolve, { once: true });
      script.addEventListener('error', reject, { once: true });
      return;
    }
    script = document.createElement('script');
    script.src = '/office/web-apps/apps/api/documents/api.js';
    script.dataset.onlyofficeApi = 'true';
    script.onload = resolve;
    script.onerror = reject;
    document.body.appendChild(script);
  });
}

const pausa = (ms) => new Promise((resolve) => window.setTimeout(resolve, ms));

export default function RevisionWord({ tareaId, modo = 'informe' }) {
  const location = useLocation();
  const navigate = useNavigate();
  const editorRef = useRef(null);
  const hostRef = useRef(null);
  const [config, setConfig] = useState(null);
  const [pdfUrl, setPdfUrl] = useState('');
  const [revision, setRevision] = useState(null);
  const [editando, setEditando] = useState(false);
  const [editorListo, setEditorListo] = useState(false);
  const [editorError, setEditorError] = useState('');
  const [dirty, setDirty] = useState(false);
  const [error, setError] = useState('');
  const [cargando, setCargando] = useState(true);
  const [guardando, setGuardando] = useState(false);
  const [actualizando, setActualizando] = useState(false);
  const soloLectura = modo === 'vista';

  const rutaApi = `/documentos/tareas/${tareaId}/revision/word`;
  const baseDocumentos = location.pathname.startsWith('/admin/') ? '/admin/documentos' : '/documentos';

  const cerrarPestana = async () => {
    if (dirty || guardando || actualizando) return;
    setError('');
    try {
      if (editando && config?.editSessionId) {
        if (editorListo) {
          await api.post(`${rutaApi}/edicion/cerrar`, null, { params: { sesion: config.editSessionId } });
        } else {
          await api.delete(`${rutaApi}/edicion`, { params: { sesion: config.editSessionId } });
        }
      }
      editorRef.current?.destroyEditor?.();
      editorRef.current = null;
      window.close();
      window.setTimeout(() => {
        if (!window.closed) navigate(baseDocumentos, { replace: true });
      }, 150);
    } catch (e) {
      setError(mensajeError(e));
    }
  };

  const cargarPdf = useCallback(async () => {
    const { data } = await api.get(`/documentos/tareas/${tareaId}/revision/vista-previa.pdf`, {
      responseType: 'blob',
    });
    setPdfUrl((anterior) => {
      if (anterior) URL.revokeObjectURL(anterior);
      return URL.createObjectURL(data);
    });
  }, [tareaId]);

  const prepararEdicion = useCallback(async () => {
    const { data } = await api.get(`${rutaApi}/editor-config`);
    if (data.wordDesactualizado) return data;
    setConfig(data);
    setDirty(false);
    setEditorListo(false);
    setEditorError('');
    setEditando(true);
    return data;
  }, [rutaApi]);

  const cargarDocumento = useCallback(async () => {
    setCargando(true);
    setError('');
    try {
      const { data: estado } = await api.get(`/documentos/tareas/${tareaId}/revision`);
      setRevision(estado);
      if (soloLectura) {
        await cargarPdf();
        return;
      }
      if (estado.informeFinalizado || estado.wordDesactualizado) {
        await cargarPdf();
        return;
      }
      const configuracion = await prepararEdicion();
      if (configuracion.wordDesactualizado) {
        setRevision((actual) => ({ ...actual, wordDesactualizado: true }));
        await cargarPdf();
      }
    } catch (e) {
      setError(await mensajeErrorBlob(e));
      try {
        await cargarPdf();
      } catch (errorPdf) {
        setError(await mensajeErrorBlob(errorPdf));
      }
    } finally {
      setCargando(false);
    }
  }, [cargarPdf, prepararEdicion, soloLectura, tareaId]);

  useEffect(() => {
    cargarDocumento();
    return () => {
      editorRef.current?.destroyEditor?.();
    };
  }, [cargarDocumento]);

  useEffect(() => {
    const sesion = config?.editSessionId;
    if (!editando || !sesion || soloLectura) return undefined;
    const renovar = () => api.post(`${rutaApi}/edicion/actividad`, null, { params: { sesion } }).catch(() => {});
    const renovarAlVolver = () => {
      if (document.visibilityState === 'visible') renovar();
    };
    renovar();
    const intervalo = window.setInterval(renovar, 20_000);
    document.addEventListener('visibilitychange', renovarAlVolver);
    window.addEventListener('focus', renovarAlVolver);
    return () => {
      window.clearInterval(intervalo);
      document.removeEventListener('visibilitychange', renovarAlVolver);
      window.removeEventListener('focus', renovarAlVolver);
    };
  }, [config?.editSessionId, editando, rutaApi, soloLectura]);

  useEffect(() => () => { if (pdfUrl) URL.revokeObjectURL(pdfUrl); }, [pdfUrl]);

  useEffect(() => {
    if (!editando || !config || config.wordDesactualizado || !hostRef.current) return undefined;
    let activo = true;
    const temporizadorCarga = window.setTimeout(() => {
      if (!activo) return;
      const detalle = 'ONLYOFFICE no confirmó la carga del documento después de 45 segundos. Revisa la conexión del editor y los registros del servidor documental.';
      setEditorError(detalle);
      setError(detalle);
    }, 45000);
    cargarApiOffice().then(() => {
      if (!activo || !hostRef.current) return;
      editorRef.current = new window.DocsAPI.DocEditor(hostRef.current.id, {
        ...config,
        events: {
          onDocumentStateChange: (event) => setDirty(Boolean(event.data)),
          onDocumentReady: () => {
            window.clearTimeout(temporizadorCarga);
            setEditorError('');
            setError('');
            setEditorListo(true);
          },
          onError: (event) => {
            window.clearTimeout(temporizadorCarga);
            const codigo = event.data?.errorCode ?? 'desconocido';
            const detalle = event.data?.errorDescription;
            setEditorError(`ONLYOFFICE no pudo abrir el documento (código ${codigo})${detalle ? `: ${detalle}` : '.'}`);
            setError(`El editor Word informó un error (${codigo})${detalle ? `: ${detalle}` : '.'}`);
          },
        },
      });
    }).catch(() => {
      window.clearTimeout(temporizadorCarga);
      setEditorError('No se pudo cargar la API de ONLYOFFICE. Comprueba que el servidor documental esté activo y accesible.');
      setError('No se pudo conectar con el editor Word. Comprueba que ONLYOFFICE esté activo.');
      if (config.editSessionId) {
        api.delete(`${rutaApi}/edicion`, { params: { sesion: config.editSessionId } }).catch(() => {});
      }
      setEditando(false);
      setConfig(null);
      cargarPdf().catch(() => {});
    });
    return () => {
      activo = false;
      window.clearTimeout(temporizadorCarga);
      editorRef.current?.destroyEditor?.();
      editorRef.current = null;
    };
  }, [editando, config, cargarPdf, rutaApi]);

  useEffect(() => {
    const warn = (event) => {
      if (editando && dirty) {
        event.preventDefault();
        event.returnValue = '';
      }
    };
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [editando, dirty]);

  const iniciarEdicion = async () => {
    if (editando && editorRef.current) {
      hostRef.current?.querySelector('iframe')?.focus();
      hostRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
      return;
    }
    setError('');
    setCargando(true);
    try {
      const data = await prepararEdicion();
      if (data.wordDesactualizado) {
        setRevision((actual) => ({ ...actual, wordDesactualizado: true }));
        await cargarPdf();
        return;
      }
    } catch (e) {
      setError(mensajeError(e));
    } finally {
      setCargando(false);
    }
  };

  const guardarCambios = async () => {
    if (!config?.editSessionId || !dirty) return;
    setGuardando(true);
    setError('');
    try {
      const { data: solicitud } = await api.post(`${rutaApi}/edicion/guardar`, null, {
        params: { sesion: config.editSessionId },
      });
      let versionGuardada = null;
      // Consulta rápido al comienzo y luego con menor frecuencia para no cargar
      // el backend mientras ONLYOFFICE confirma la escritura del documento.
      for (let intento = 0; intento < 20; intento += 1) {
        await pausa(intento < 4 ? 500 : 1000);
        const { data } = await api.get(`${rutaApi}/edicion/estado`, {
          params: { sesion: config.editSessionId, versionAnterior: solicitud.versionAnterior },
        });
        if (data.guardado) {
          versionGuardada = data.version;
          break;
        }
      }
      if (versionGuardada === null) {
        throw new Error('El editor todavía no confirmó el guardado. Espera unos segundos y vuelve a intentarlo.');
      }
      await api.post(`${rutaApi}/edicion/confirmar`, null, {
        params: { sesion: config.editSessionId, version: versionGuardada },
      });
      setDirty(false);
      setRevision((actual) => ({ ...actual, wordDesactualizado: false }));
    } catch (e) {
      setError(mensajeError(e));
    } finally {
      setGuardando(false);
    }
  };

  const actualizarDesdeValorizacion = async () => {
    if (!window.confirm('Esto reemplazará el borrador Word guardado por una versión nueva generada desde la plantilla y la valorización actuales. Los cambios editados previamente en el borrador no se conservarán. ¿Continuar?')) return;
    setActualizando(true);
    setError('');
    try {
      try {
        await api.post(`${rutaApi}/actualizar`);
      } catch (e) {
        const mensaje = e?.response?.data?.mensaje || '';
        if (e?.response?.status !== 409 || !mensaje.includes('edición Word abierta')) throw e;
        const descartar = window.confirm(
          'Quedó una sesión de Word abierta. Para regenerar el informe hay que cerrar esa sesión y descartar cualquier cambio sin guardar que tenga. ¿Continuar?'
        );
        if (!descartar) {
          setError('Cierra o guarda la sesión Word abierta y vuelve a actualizar el informe.');
          return;
        }
        await api.post(`${rutaApi}/actualizar`, null, { params: { descartarEdicionActiva: true } });
      }
      await cargarDocumento();
    } catch (e) {
      setError(mensajeError(e));
    } finally {
      setActualizando(false);
    }
  };

  const descargarDefinitivo = async () => {
    try {
      const { data } = await api.get(`/documentos/tareas/${tareaId}/informe-final.docx`, { responseType: 'blob' });
      const url = URL.createObjectURL(data);
      const link = document.createElement('a');
      link.href = url;
      link.download = `informe-${tareaId}.docx`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      setError(mensajeError(e));
    }
  };

  return <div className={`revision-pestana revision-word-pestana${soloLectura ? ' revision-vista-completa' : ''}`}>
    {!soloLectura && <header className="revision-barra">
      <span aria-hidden="true"/>
      <div><strong>{soloLectura ? 'Vista del informe' : editando ? 'Informe Word' : 'Vista previa del informe Word'}</strong><span>Tarea {tareaId}</span></div>
      <span className={`revision-estado${dirty ? ' revision-sin-guardar' : ''}`}>
        {editando ? dirty ? 'Cambios sin guardar' : editorError ? 'Error al cargar Word' : editorListo ? 'Listo para editar' : 'Cargando Word…' : revision?.informeFinalizado ? 'Informe definitivo' : 'Borrador Word'}
      </span>
    </header>}
    {error && <div className="error-banner" role="alert">{error}</div>}
    {!soloLectura && !editando && revision?.wordDesactualizado && <div className="revision-alerta-stale" role="status">
      El borrador guardado fue creado con una versión anterior del informe o de la valorización. Pulsa <strong>Actualizar Word</strong> para regenerarlo.
    </div>}
    {cargando ? <p className="revision-cargando">Cargando documento…</p> : editando && !soloLectura ? (
      <>
        {config?.wordDesactualizado
          ? <section className="tarjeta-documento revision-alerta-stale"><h2>El Word requiere actualización</h2>
            <p>La valorización se modificó después de guardar esta versión. Actualiza el borrador para incluir los últimos datos antes de editarlo.</p>
            <button className="btn btn-primario" disabled={actualizando} onClick={actualizarDesdeValorizacion}><RefreshCw size={17}/>{actualizando ? 'Actualizando…' : 'Actualizar Word desde valorización'}</button>
          </section>
          : <div id="revision-editor-word" className="revision-editor-word" ref={hostRef}>
            {!editorListo && !editorError && <div className="revision-editor-cargando">Cargando Word…</div>}
          </div>}
      </>
    ) : (
      <main className="revision-vista revision-pdf-vista">{pdfUrl && <iframe title="Vista previa del informe Word" src={soloLectura ? `${pdfUrl}#zoom=page-width` : pdfUrl} />}</main>
    )}
    {soloLectura ? (
        <button className="btn btn-accion-cerrar revision-vista-cerrar" disabled={cargando} onClick={cerrarPestana}><X size={17}/> Cerrar</button>
    ) : (
      <footer className="revision-acciones revision-word-acciones">
        {revision?.informeFinalizado ? (
          <button className="btn btn-accion-guardar" disabled><Check size={17}/> Edición cerrada</button>
        ) : (
          <button className="btn btn-accion-guardar" disabled={!editando || guardando || !dirty || Boolean(config?.wordDesactualizado)} onClick={guardarCambios}>
            <Check size={17}/>{guardando ? 'Guardando…' : 'Guardar'}
          </button>
        )}
        {revision?.informeFinalizado ? (
          <button className="btn btn-primario" onClick={descargarDefinitivo}><Download size={17}/> Descargar Word definitivo</button>
        ) : revision?.wordDesactualizado ? (
          <button className="btn btn-accion-editar" disabled={actualizando || guardando} onClick={actualizarDesdeValorizacion}><RefreshCw size={17}/>{actualizando ? 'Actualizando…' : 'Actualizar Word'}</button>
        ) : editorError ? (
          <button className="btn btn-accion-editar" disabled={dirty || guardando} onClick={() => window.location.reload()}><RefreshCw size={17}/> Reintentar carga</button>
        ) : (
          <button className="btn btn-accion-editar" disabled={!editorListo || guardando} onClick={iniciarEdicion} title="El Word ya está abierto; este botón te lleva al documento."><Pencil size={17}/> Editar</button>
        )}
        <button className="btn btn-accion-cerrar" disabled={dirty || guardando || actualizando} onClick={cerrarPestana}
          title={dirty ? 'Guarda o cancela los cambios antes de cerrar.' : undefined}><X size={17}/> Cerrar</button>
      </footer>
    )}
  </div>;
}
