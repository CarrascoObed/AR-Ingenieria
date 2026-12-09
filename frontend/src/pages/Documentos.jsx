import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { ArrowLeft, Check, Download, FileCheck2, FileSpreadsheet, FileText, History, Pencil, Search, Trash2, X } from 'lucide-react';
import { api, mensajeError, mensajeErrorBlob } from '../api/client';

function FiltrosFechas({ filtro, setFiltro }) {
  const actualizar = (campo) => (e) => setFiltro((f) => ({ ...f, [campo]: e.target.value }));
  return (
    <div className="fila">
      <div className="campo">
        <label>Fecha desde</label>
        <input
          type="date"
          value={filtro.fechaDesde}
          onChange={actualizar('fechaDesde')}
        />
      </div>
      <div className="campo">
        <label>Fecha hasta</label>
        <input
          type="date"
          value={filtro.fechaHasta}
          onChange={actualizar('fechaHasta')}
        />
      </div>
    </div>
  );
}

function nombreDesdeRespuesta(contentDisposition, nombreAlternativo) {
  if (!contentDisposition) return nombreAlternativo;

  const utf8 = contentDisposition.match(/filename\*\s*=\s*UTF-8''([^;]+)/i);
  if (utf8) {
    try {
      return decodeURIComponent(utf8[1].trim().replace(/^"|"$/g, ''));
    } catch {
      // Si el nombre codificado no se puede leer, intenta el filename simple.
    }
  }

  const simple = contentDisposition.match(/filename\s*=\s*"?([^";]+)"?/i);
  return simple?.[1]?.trim() || nombreAlternativo;
}

function IndicadorDescarga({ progreso }) {
  if (!progreso) return null;
  const porcentaje = progreso.porcentaje;
  return (
    <div className="progreso-descarga" role="status" aria-live="polite">
      <progress max="100" value={porcentaje ?? undefined} />
      <span>
        {porcentaje == null
          ? (progreso.iniciado ? 'Descargando archivo…' : 'Preparando archivo…')
          : `Descargando: ${porcentaje}% · queda ${100 - porcentaje}%`}
      </span>
    </div>
  );
}

export default function Documentos() {
  const location = useLocation();
  const navigate = useNavigate();
  const baseDocumentos = location.pathname.startsWith('/admin/') ? '/admin/documentos' : '/documentos';
  const [filtroHistorial, setFiltroHistorial] = useState({
    fechaDesde: '',
    fechaHasta: '',
  });
  const [busquedaEdificio, setBusquedaEdificio] = useState('');
  const [edificioSeleccionado, setEdificioSeleccionado] = useState('');
  const [filtrosInformes, setFiltrosInformes] = useState({
    nombreTecnico: '', direccion: '', fechaDesde: '', fechaHasta: '',
  });
  const [sugerencias, setSugerencias] = useState([]);
  const [cargandoSugerencias, setCargandoSugerencias] = useState(false);
  const [tareasEdificio, setTareasEdificio] = useState([]);
  const [tareaSeleccionada, setTareaSeleccionada] = useState(null);
  const [cargandoTareas, setCargandoTareas] = useState(false);
  const [busquedaRealizada, setBusquedaRealizada] = useState(false);
  const [error, setError] = useState('');
  const [descargando, setDescargando] = useState('');
  const [progresoDescarga, setProgresoDescarga] = useState(null);
  const [pantallaRevision, setPantallaRevision] = useState('');
  const [revision, setRevision] = useState(null);
  const [filasEditadas, setFilasEditadas] = useState([]);
  const [informacionAdicional, setInformacionAdicional] = useState('');
  const [correccionesEditadas, setCorreccionesEditadas] = useState([]);
  const [vistaPreviaUrl, setVistaPreviaUrl] = useState('');
  const [cargandoRevision, setCargandoRevision] = useState(false);
  const [guardandoRevision, setGuardandoRevision] = useState(false);
  const [generandoInforme, setGenerandoInforme] = useState(false);

  const rutaInforme = (tareaId, paso) => `${baseDocumentos}/tareas/${tareaId}/${paso}`;
  const claveBorradorLocal = (tareaId) => `aring-valorizacion-${tareaId}`;

  useEffect(() => {
    const coincidencia = location.pathname.match(/\/documentos\/tareas\/(\d+)\/(valorizacion|correcciones|informe)$/);
    if (!coincidencia) {
      setPantallaRevision('');
      return;
    }

    const tareaId = Number(coincidencia[1]);
    const paso = coincidencia[2];
    const tareaEnRuta = location.state?.tarea;
    let tareaGuardada = tareaEnRuta;
    if (!tareaGuardada) {
      try { tareaGuardada = JSON.parse(sessionStorage.getItem(`aring-documento-tarea-${tareaId}`) || 'null'); }
      catch { tareaGuardada = null; }
    }
    const tarea = tareaGuardada || { id: tareaId, codigo: '' };
    setTareaSeleccionada(tarea);

    if (revision?.tareaId === tareaId) {
      if (revision.informeFinalizado && paso !== 'informe') {
        navigate(rutaInforme(tareaId, 'informe'), { replace: true, state: { tarea } });
        setPantallaRevision('definitivo');
        return;
      }
      setPantallaRevision(paso === 'valorizacion' ? 'editor' : paso === 'correcciones' ? 'correcciones'
        : (revision.informeFinalizado ? 'definitivo' : 'previa'));
      if (paso === 'informe' && !vistaPreviaUrl) cargarVistaPrevia(tareaId).catch((err) => setError(mensajeError(err)));
      return;
    }

    let cancelada = false;
    setPantallaRevision(paso === 'valorizacion' ? 'editor' : paso === 'correcciones' ? 'correcciones' : 'cargando');
    setCargandoRevision(true);
    setError('');
    (async () => {
      try {
        const { data } = await api.get(`/documentos/tareas/${tareaId}/revision`);
        if (cancelada) return;
        setRevision(data);
        if (data.informeFinalizado && paso !== 'informe') {
          sessionStorage.removeItem(claveBorradorLocal(tareaId));
          navigate(rutaInforme(tareaId, 'informe'), { replace: true, state: { tarea } });
          setPantallaRevision('definitivo');
          return;
        }
        const borradorLocal = sessionStorage.getItem(claveBorradorLocal(tareaId));
        let filas = data.filas || [];
        let nota = data.informacionAdicional || '';
        let correcciones = data.correcciones || [];
        if (borradorLocal && !data.informeFinalizado) {
          try {
            const borrador = JSON.parse(borradorLocal);
            filas = Array.isArray(borrador.filas) ? borrador.filas : filas;
            nota = typeof borrador.informacionAdicional === 'string' ? borrador.informacionAdicional : nota;
            correcciones = Array.isArray(borrador.correcciones) ? borrador.correcciones : correcciones;
          } catch {
            sessionStorage.removeItem(claveBorradorLocal(tareaId));
          }
        }
        setFilasEditadas(filas);
        setInformacionAdicional(nota);
        setCorreccionesEditadas(correcciones);
        if (paso === 'informe') await cargarVistaPrevia(tareaId);
        if (!cancelada) setPantallaRevision(paso === 'valorizacion' ? 'editor' : paso === 'correcciones' ? 'correcciones'
          : (data.informeFinalizado ? 'definitivo' : 'previa'));
      } catch (err) {
        if (!cancelada) {
          setPantallaRevision('');
          setError(mensajeError(err));
          navigate(baseDocumentos, { replace: true });
        }
      } finally {
        if (!cancelada) setCargandoRevision(false);
      }
    })();
    return () => { cancelada = true; setCargandoRevision(false); };
  }, [location.pathname]);

  useEffect(() => {
    const tareaId = tareaSeleccionada?.id;
    if (pantallaRevision !== 'editor' || !tareaId || revision?.tareaId !== tareaId || revision?.informeFinalizado) return;
    sessionStorage.setItem(claveBorradorLocal(tareaId), JSON.stringify({ filas: filasEditadas, informacionAdicional, correcciones: correccionesEditadas }));
  }, [pantallaRevision, tareaSeleccionada?.id, revision, filasEditadas, informacionAdicional, correccionesEditadas]);

  useEffect(() => () => {
    if (vistaPreviaUrl) URL.revokeObjectURL(vistaPreviaUrl);
  }, [vistaPreviaUrl]);

  useEffect(() => {
    const consulta = busquedaEdificio.trim();
    if (consulta.length < 2 || edificioSeleccionado === consulta) {
      setSugerencias([]);
      setCargandoSugerencias(false);
      return undefined;
    }

    let cancelada = false;
    const temporizador = window.setTimeout(async () => {
      setCargandoSugerencias(true);
      try {
        const res = await api.get('/documentos/edificios/sugerencias', { params: { q: consulta } });
        if (!cancelada) setSugerencias(res.data);
      } catch (err) {
        if (!cancelada) setError(err?.response?.data?.mensaje || 'No se pudieron buscar edificios.');
      } finally {
        if (!cancelada) setCargandoSugerencias(false);
      }
    }, 250);

    return () => {
      cancelada = true;
      window.clearTimeout(temporizador);
    };
  }, [busquedaEdificio, edificioSeleccionado]);

  const seleccionarEdificio = (nombre) => {
    const seleccionado = nombre.trim();
    if (!seleccionado) return;
    setBusquedaEdificio(seleccionado);
    setEdificioSeleccionado(seleccionado);
    setSugerencias([]);
  };

  const buscarInformes = async (e) => {
    e?.preventDefault();
    const filtros = {
      nombreRecinto: busquedaEdificio.trim(),
      direccion: filtrosInformes.direccion.trim(),
      nombreTecnico: filtrosInformes.nombreTecnico.trim(),
      fechaDesde: filtrosInformes.fechaDesde,
      fechaHasta: filtrosInformes.fechaHasta,
    };
    if (!Object.values(filtros).some(Boolean)) {
      setError('Ingresa al menos un filtro para buscar informes.');
      return;
    }
    if (filtros.fechaDesde && filtros.fechaHasta && filtros.fechaDesde > filtros.fechaHasta) {
      setError('La fecha desde no puede ser posterior a la fecha hasta.');
      return;
    }
    setTareasEdificio([]);
    setTareaSeleccionada(null);
    setError('');
    setBusquedaRealizada(true);
    setCargandoTareas(true);
    try {
      const res = await api.get('/documentos/edificios/tareas', {
        params: filtros,
      });
      setTareasEdificio(res.data);
      if (res.data.length === 1) {
        setTareaSeleccionada(res.data[0]);
        await abrirRevision(res.data[0]);
      }
    } catch (err) {
      setError(err?.response?.data?.mensaje || 'No se pudieron buscar los informes.');
    } finally {
      setCargandoTareas(false);
    }
  };

  const limpiarFiltrosInformes = () => {
    setBusquedaEdificio('');
    setEdificioSeleccionado('');
    setFiltrosInformes({ nombreTecnico: '', direccion: '', fechaDesde: '', fechaHasta: '' });
    setTareasEdificio([]);
    setTareaSeleccionada(null);
    setBusquedaRealizada(false);
    setSugerencias([]);
    setError('');
  };

  const descargar = async (ruta, nombreArchivo, params = {}) => {
    setError('');
    setDescargando(ruta);
    setProgresoDescarga({ ruta, porcentaje: null });
    try {
      const res = await api.get(ruta, {
        params,
        responseType: 'blob',
        onDownloadProgress: (evento) => {
          setProgresoDescarga({ ruta, porcentaje: null, iniciado: true });
          if (evento.total) {
            setProgresoDescarga({ ruta, porcentaje: Math.min(100, Math.round((evento.loaded / evento.total) * 100)) });
          }
        },
      });
      const blobUrl = URL.createObjectURL(new Blob([res.data]));
      const link = document.createElement('a');
      link.href = blobUrl;
      link.download = nombreDesdeRespuesta(res.headers['content-disposition'], nombreArchivo);
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(blobUrl);
    } catch (err) {
      setError(await mensajeErrorBlob(err));
    } finally {
      setDescargando('');
      setProgresoDescarga(null);
    }
  };

  const nombreHistorial = () => {
    const partes = [];
    if (filtroHistorial.fechaDesde.trim()) {
      partes.push(`desde-${filtroHistorial.fechaDesde.trim()}`);
    }
    if (filtroHistorial.fechaHasta.trim()) {
      partes.push(`hasta-${filtroHistorial.fechaHasta.trim()}`);
    }
    return `historial-tareas${partes.length ? `-${partes.join('-')}` : ''}.xlsx`;
  };

  const fechaTarea = (fecha) => {
    if (!fecha) return 'Fecha no disponible';
    return new Intl.DateTimeFormat('es-CL', {
      dateStyle: 'long',
      timeZone: 'America/Santiago',
    }).format(new Date(fecha));
  };

  const nombreAlternativo = (tarea, extension) => {
    const fecha = tarea.fecha ? new Date(tarea.fecha) : null;
    const mesAnio = fecha
      ? new Intl.DateTimeFormat('es-CL', {
          month: 'long',
          year: 'numeric',
          timeZone: 'America/Santiago',
        }).format(fecha)
      : '';
    return `${tarea.nombreRecinto}${mesAnio ? `-${mesAnio}` : ''}-${tarea.codigo}${extension}`;
  };

  const cargarVistaPrevia = async (tareaId) => {
    const res = await api.get(`/documentos/tareas/${tareaId}/revision/vista-previa.pdf`, {
      responseType: 'blob',
    });
    const url = URL.createObjectURL(new Blob([res.data], { type: 'application/pdf' }));
    setVistaPreviaUrl((anterior) => {
      if (anterior) URL.revokeObjectURL(anterior);
      return url;
    });
  };

  const abrirRevision = (tarea = tareaSeleccionada) => {
    if (!tarea) return;
    setTareaSeleccionada(tarea);
    sessionStorage.setItem(`aring-documento-tarea-${tarea.id}`, JSON.stringify(tarea));
    navigate(rutaInforme(tarea.id, 'informe'), { state: { tarea } });
  };

  const cerrarRevision = () => {
    navigate(baseDocumentos);
  };

  const abrirEditor = () => {
    if (!tareaSeleccionada) return;
    sessionStorage.setItem(`aring-documento-tarea-${tareaSeleccionada.id}`, JSON.stringify(tareaSeleccionada));
    navigate(rutaInforme(tareaSeleccionada.id, 'valorizacion'), { state: { tarea: tareaSeleccionada } });
  };

  const abrirEditorCorrecciones = () => {
    if (!tareaSeleccionada) return;
    sessionStorage.setItem(`aring-documento-tarea-${tareaSeleccionada.id}`, JSON.stringify(tareaSeleccionada));
    navigate(rutaInforme(tareaSeleccionada.id, 'correcciones'), { state: { tarea: tareaSeleccionada } });
  };

  const cancelarEditor = () => {
    if (!window.confirm('¿Descartar los cambios no guardados de esta valorización?')) return;
    setFilasEditadas(revision?.filas || []);
    setInformacionAdicional(revision?.informacionAdicional || '');
    if (tareaSeleccionada) sessionStorage.removeItem(claveBorradorLocal(tareaSeleccionada.id));
    navigate(rutaInforme(tareaSeleccionada.id, 'informe'), { state: { tarea: tareaSeleccionada } });
  };

  const guardarValorizacion = async () => {
    if (!window.confirm('¿Confirmas estos cambios en la valorización? Se guardarán como borrador para incorporarlos al informe.')) return;
    setGuardandoRevision(true);
    setError('');
    try {
      const { data } = await api.put(`/documentos/tareas/${tareaSeleccionada.id}/revision`, {
        filas: filasEditadas,
        informacionAdicional,
        correcciones: correccionesEditadas,
      });
      setRevision(data);
      setFilasEditadas(data.filas || []);
      setInformacionAdicional(data.informacionAdicional || '');
      setCorreccionesEditadas(data.correcciones || []);
      sessionStorage.removeItem(claveBorradorLocal(tareaSeleccionada.id));
      await cargarVistaPrevia(tareaSeleccionada.id);
      navigate(rutaInforme(tareaSeleccionada.id, 'informe'), { state: { tarea: tareaSeleccionada } });
    } catch (err) {
      setError(mensajeError(err));
    } finally {
      setGuardandoRevision(false);
    }
  };

  const cambiarCorreccion = (indice, campo, valor) => {
    setCorreccionesEditadas((actuales) => actuales.map((correccion, i) => i === indice
      ? { ...correccion, [campo]: valor } : correccion));
  };

  const agregarCorreccion = () => {
    if (correccionesEditadas.length >= 50) return;
    setCorreccionesEditadas((actuales) => [...actuales, { textoBuscar: '', textoCorregido: '' }]);
  };

  const guardarCorrecciones = async () => {
    if (correccionesEditadas.some((correccion) => !correccion.textoBuscar?.trim()
      || !correccion.textoCorregido?.trim() || correccion.textoBuscar.trim() === correccion.textoCorregido.trim())) {
      setError('Completa cada corrección con el texto actual y su versión corregida.');
      return;
    }
    if (!window.confirm('¿Guardar las correcciones y actualizar la vista previa del informe?')) return;
    setGuardandoRevision(true);
    setError('');
    try {
      const { data } = await api.put(`/documentos/tareas/${tareaSeleccionada.id}/revision`, {
        filas: filasEditadas,
        informacionAdicional,
        correcciones: correccionesEditadas,
      });
      setRevision(data);
      setFilasEditadas(data.filas || []);
      setInformacionAdicional(data.informacionAdicional || '');
      setCorreccionesEditadas(data.correcciones || []);
      sessionStorage.removeItem(claveBorradorLocal(tareaSeleccionada.id));
      await cargarVistaPrevia(tareaSeleccionada.id);
      navigate(rutaInforme(tareaSeleccionada.id, 'informe'), { state: { tarea: tareaSeleccionada } });
    } catch (err) {
      setError(mensajeError(err));
    } finally {
      setGuardandoRevision(false);
    }
  };

  const generarInformeDefinitivo = async () => {
    if (!window.confirm('¿Generar y guardar el informe definitivo con esta valorización? Después de generarlo, ya no se podrá editar.')) return;
    setGenerandoInforme(true);
    setError('');
    try {
      const { data } = await api.post(`/documentos/tareas/${tareaSeleccionada.id}/revision/finalizar`);
      setRevision(data);
      sessionStorage.removeItem(claveBorradorLocal(tareaSeleccionada.id));
      await cargarVistaPrevia(tareaSeleccionada.id);
      setPantallaRevision('definitivo');
    } catch (err) {
      setError(mensajeError(err));
    } finally {
      setGenerandoInforme(false);
    }
  };

  const descargarInformeFinal = async () => {
    if (!tareaSeleccionada) return;
    await descargar(`/documentos/tareas/${tareaSeleccionada.id}/informe-final.docx`,
      nombreAlternativo(tareaSeleccionada, '.docx'));
  };

  const cambiarFila = (id, campo, valor) => {
    setFilasEditadas((actuales) => actuales.map((fila) => fila.id === id ? { ...fila, [campo]: valor } : fila));
  };

  const colorCriticidad = (criticidad) => ({
    GRAVE: '#fce4e4', MEDIA: '#fff0db', LEVE: '#e6f4ea',
  }[criticidad] || '');

  const subtotalNeto = filasEditadas.reduce((suma, fila) => {
    const valor = Number(String(fila.valorReparacion || '').replace(',', '.'));
    return suma + (Number.isFinite(valor) && valor > 0 ? valor : 0);
  }, 0);
  const iva = Math.round(subtotalNeto * 0.19);
  const total = subtotalNeto + iva;
  const formatoPesos = (monto) => new Intl.NumberFormat('es-CL', {
    maximumFractionDigits: 0,
  }).format(Math.round(monto));

  return (
    <div>
      <h1 className="titulo-pagina">Documentos</h1>
      <p className="subtitulo-pagina">Busca tareas finalizadas, revisa su valorización y aprueba el informe.</p>

      {error && <div className="error-banner">{error}</div>}

      <section className="tarjeta-documento">
        <h3>
          <History size={18} style={{ verticalAlign: -3 }} color="var(--violeta)" /> Historial de
          tareas
        </h3>
        <p className="descripcion">
          Descarga el historial completo de todas las tareas en formato Excel, sin importar su
          estado. Puedes filtrar por rango de fechas (desde y hasta); si no indicas fechas, se
          descargan todas.
        </p>
        <FiltrosFechas filtro={filtroHistorial} setFiltro={setFiltroHistorial} />
        <div className="fila-descarga">
          <button
            className="btn btn-primario"
            onClick={() =>
              descargar('/documentos/historial.xlsx', nombreHistorial(), filtroHistorial)
            }
            disabled={descargando === '/documentos/historial.xlsx'}
          >
            <FileSpreadsheet size={18} />
            {descargando === '/documentos/historial.xlsx' ? 'Descargando…' : 'Descargar Excel'}
          </button>
        </div>
        {progresoDescarga?.ruta === '/documentos/historial.xlsx' && <IndicadorDescarga progreso={progresoDescarga} />}
      </section>

      <section className="tarjeta-documento">
        <h3>
          <FileText size={18} style={{ verticalAlign: -3 }} color="var(--violeta)" /> Informes de
          tareas finalizadas
        </h3>
        <p className="descripcion">
          Filtra por edificio, técnico, dirección o fecha de finalización. Revisa la valorización y
          el informe antes de generar el documento definitivo.
        </p>
        <form onSubmit={buscarInformes}>
          <div className="fila">
          <div className="campo-sugerencias campo-busqueda-edificio">
            <div className="campo">
              <label htmlFor="buscar-edificio">Nombre del edificio</label>
              <input
                id="buscar-edificio"
                value={busquedaEdificio}
                onChange={(e) => {
                  setBusquedaEdificio(e.target.value);
                  setEdificioSeleccionado('');
                  setTareasEdificio([]);
                  setTareaSeleccionada(null);
                  setBusquedaRealizada(false);
                  setError('');
                }}
                onKeyDown={(e) => e.key === 'Escape' && setSugerencias([])}
                placeholder="Ej: Edificio Vicuña Urban"
                autoComplete="off"
                aria-autocomplete="list"
                aria-controls="sugerencias-edificios"
              />
            </div>
            {!edificioSeleccionado && busquedaEdificio.trim().length >= 2 && (
              <div className="sugerencias" id="sugerencias-edificios" role="listbox">
                {cargandoSugerencias ? (
                  <div className="sugerencias-vacias">Buscando edificios…</div>
                ) : sugerencias.length ? (
                  sugerencias.map((nombre) => (
                    <button
                      className="sugerencia-item"
                      key={nombre}
                      type="button"
                      role="option"
                      aria-selected="false"
                      onClick={() => seleccionarEdificio(nombre)}
                    >
                      <strong>{nombre}</strong>
                      <span>Usar como filtro</span>
                    </button>
                  ))
                ) : (
                  <div className="sugerencias-vacias">
                    No hay sugerencias para este nombre.
                  </div>
                )}
              </div>
            )}
          </div>
          <div className="campo">
            <label htmlFor="buscar-tecnico-informe">Nombre del técnico</label>
            <input
              id="buscar-tecnico-informe"
              value={filtrosInformes.nombreTecnico}
              onChange={(e) => setFiltrosInformes((f) => ({ ...f, nombreTecnico: e.target.value }))}
              placeholder="Nombre o apellido"
            />
          </div>
          <div className="campo">
            <label htmlFor="buscar-direccion-informe">Dirección</label>
            <input
              id="buscar-direccion-informe"
              value={filtrosInformes.direccion}
              onChange={(e) => setFiltrosInformes((f) => ({ ...f, direccion: e.target.value }))}
              placeholder="Calle, número o comuna"
            />
          </div>
          <div className="campo">
            <label htmlFor="fecha-desde-informe">Fecha desde</label>
            <input
              id="fecha-desde-informe"
              type="date"
              value={filtrosInformes.fechaDesde}
              onChange={(e) => setFiltrosInformes((f) => ({ ...f, fechaDesde: e.target.value }))}
            />
          </div>
          <div className="campo">
            <label htmlFor="fecha-hasta-informe">Fecha hasta</label>
            <input
              id="fecha-hasta-informe"
              type="date"
              value={filtrosInformes.fechaHasta}
              onChange={(e) => setFiltrosInformes((f) => ({ ...f, fechaHasta: e.target.value }))}
            />
          </div>
          </div>
          <div className="fila-descarga">
            <button className="btn btn-primario" type="submit" disabled={cargandoTareas}>
              <Search size={18} />
              {cargandoTareas ? 'Buscando…' : 'Buscar tarea'}
            </button>
            <button className="btn btn-secundario" type="button" onClick={limpiarFiltrosInformes}>
              <X size={18} /> Limpiar filtros
            </button>
          </div>
        </form>

        {busquedaRealizada && (
          <div className="resultado-edificio">
            <div className="resultado-edificio-cabecera">
              <strong>{tareasEdificio.length} tarea(s) encontrada(s)</strong>
            </div>
            {cargandoTareas ? (
              <p className="descripcion">Cargando mantenimientos…</p>
            ) : tareasEdificio.length ? (
              <>
                <p className="descripcion">Selecciona una tarea para revisar el Word y su valorización.</p>
                <div className="lista-mantenimientos" role="radiogroup" aria-label="Mantenimientos del edificio">
                  {tareasEdificio.map((tarea) => (
                    <label
                      className={`mantenimiento-opcion${tareaSeleccionada?.id === tarea.id ? ' seleccionado' : ''}`}
                      key={tarea.id}
                    >
                      <input
                        type="radio"
                        name="mantenimiento-seleccionado"
                        value={tarea.id}
                        checked={tareaSeleccionada?.id === tarea.id}
                        onChange={() => {
                          setTareaSeleccionada(tarea);
                          setRevision(null);
                          setVistaPreviaUrl((anterior) => { if (anterior) URL.revokeObjectURL(anterior); return ''; });
                        }}
                      />
                      <span className="mantenimiento-detalle">
                        <strong>{tarea.nombreRecinto}</strong>
                        <span>{tarea.direccion}</span>
                        <span>Técnico: {tarea.nombreTecnico || 'Sin técnico asignado'}</span>
                        <span>{fechaTarea(tarea.fecha)} · ID {tarea.codigo}</span>
                      </span>
                    </label>
                  ))}
                </div>
              </>
            ) : (
              <p className="descripcion">No se encontraron tareas con los filtros seleccionados.</p>
            )}
          </div>
        )}

        <div className="fila-descarga">
          <button className="btn btn-primario" onClick={abrirRevision} disabled={!tareaSeleccionada || cargandoRevision}>
            <FileText size={18} />
            {cargandoRevision ? 'Preparando vista previa…' : 'Vista previa del informe'}
          </button>
          {revision?.informeFinalizado && tareaSeleccionada?.id === revision?.tareaId && (
            <button className="btn btn-secundario" onClick={descargarInformeFinal}>
              <Download size={18} /> Descargar informe definitivo
            </button>
          )}
        </div>
      </section>

      {!!pantallaRevision && (
        <div className="revision-pantalla" role="main" aria-label="Revisión del informe">
          <header className="revision-barra">
            <button className="btn btn-secundario" onClick={pantallaRevision === 'editor' || pantallaRevision === 'correcciones'
              ? () => navigate(rutaInforme(tareaSeleccionada.id, 'informe'), { state: { tarea: tareaSeleccionada } })
              : cerrarRevision}
              disabled={pantallaRevision === 'cargando'}>
              <ArrowLeft size={18} /> {pantallaRevision === 'editor' || pantallaRevision === 'correcciones'
                ? 'Volver al informe' : 'Volver a documentos'}
            </button>
            <div>
              <strong>{pantallaRevision === 'editor' ? 'Valorización de servicios'
                : pantallaRevision === 'correcciones' ? 'Corregir texto del informe' : 'Vista previa del informe Word'}</strong>
              <span>{tareaSeleccionada?.nombreRecinto} · {tareaSeleccionada?.codigo}</span>
            </div>
            <span className={`revision-estado${pantallaRevision === 'definitivo' ? ' definitivo' : ''}`}>
              {pantallaRevision === 'definitivo' ? <><FileCheck2 size={15} /> Definitivo</> : 'Borrador de revisión'}
            </span>
          </header>
          {error && <div className="revision-error" role="alert">{error}</div>}

          {pantallaRevision === 'cargando' ? (
            <div className="revision-cargando"><div className="spinner" />Preparando el informe y su vista previa…</div>
          ) : pantallaRevision === 'correcciones' ? (
            <>
              <main className="revision-editor">
                <section className="correcciones-informe">
                  <h2>Correcciones de texto</h2>
                  <p>Agrega el texto tal como aparece en el informe y escribe su versión corregida. Se reemplazará exactamente ese texto en el documento y en sus tablas; los demás datos permanecen iguales.</p>
                  {correccionesEditadas.map((correccion, indice) => (
                    <div className="correccion-informe-fila" key={`correccion-${indice}`}>
                      <label>
                        <span>Texto actual</span>
                        <textarea maxLength={500} rows={2} value={correccion.textoBuscar}
                          placeholder="Copia aquí el texto que aparece con errores"
                          onChange={(e) => cambiarCorreccion(indice, 'textoBuscar', e.target.value)} />
                      </label>
                      <label>
                        <span>Texto corregido</span>
                        <textarea maxLength={500} rows={2} value={correccion.textoCorregido}
                          placeholder="Escribe el texto con la ortografía corregida"
                          onChange={(e) => cambiarCorreccion(indice, 'textoCorregido', e.target.value)} />
                      </label>
                      <button className="icono-btn boton-eliminar-fila" type="button" title="Quitar corrección"
                        aria-label={`Quitar corrección ${indice + 1}`}
                        onClick={() => setCorreccionesEditadas((actuales) => actuales.filter((_, i) => i !== indice))}>
                        <Trash2 size={18} />
                      </button>
                    </div>
                  ))}
                  <button className="btn btn-secundario" type="button" onClick={agregarCorreccion}
                    disabled={correccionesEditadas.length >= 50}>
                    + Agregar corrección
                  </button>
                </section>
              </main>
              <footer className="revision-acciones">
                <button className="btn btn-secundario" onClick={() => navigate(rutaInforme(tareaSeleccionada.id, 'informe'), { state: { tarea: tareaSeleccionada } })}
                  disabled={guardandoRevision}><X size={18} /> Volver sin guardar</button>
                <button className="btn btn-primario" onClick={guardarCorrecciones} disabled={guardandoRevision}>
                  <Check size={18} /> {guardandoRevision ? 'Guardando…' : 'Guardar y revisar informe'}
                </button>
              </footer>
            </>
          ) : pantallaRevision === 'editor' ? (
            <>
              <main className="revision-editor">
                <p className="valorizacion-borrador-aviso">
                  Puedes cambiar entre esta página y el informe sin perder lo escrito. Pulsa Guardar para actualizar la vista previa del informe.
                </p>
                <div className="valorizacion-hoja">
                  <h2>Rendicion de servicios</h2>
                  <div className="valorizacion-scroll">
                    <table className="tabla-valorizacion">
                      <thead><tr>
                        <th>Piso</th><th>Ubicación</th><th>Descripcion</th><th>Tipo de tablero</th>
                        <th>Tamaño tablero</th><th>Observaciones</th><th>Nivel de criticidad</th><th>Valor reparación</th><th aria-label="Acciones" />
                      </tr></thead>
                      <tbody>
                        {filasEditadas.map((fila) => (
                          <tr key={fila.id} style={{ backgroundColor: colorCriticidad(fila.criticidad) }}>
                            <td>{fila.piso}</td><td>{fila.ubicacion}</td><td>{fila.descripcion}</td>
                            <td>{fila.tipoTablero}</td><td>{fila.tamanioTablero}</td>
                            <td><textarea aria-label={`Observación ${fila.descripcion}`} value={fila.observacion} maxLength={3000}
                              onChange={(e) => cambiarFila(fila.id, 'observacion', e.target.value)} rows={2} /></td>
                            <td><select aria-label={`Criticidad ${fila.descripcion}`} value={fila.criticidad || ''}
                              onChange={(e) => cambiarFila(fila.id, 'criticidad', e.target.value)}>
                              <option value="">Seleccionar</option><option value="GRAVE">Grave</option>
                              <option value="MEDIA">Observación media</option><option value="LEVE">Observación leve</option>
                            </select></td>
                            <td><div className="valor-reparacion-celda">
                              <span aria-hidden="true">$</span>
                              <input aria-label={`Valor de reparación ${fila.descripcion}`} type="number" min="0" step="0.01"
                                value={fila.valorReparacion || ''} placeholder="Escribir valor"
                                onChange={(e) => cambiarFila(fila.id, 'valorReparacion', e.target.value)} />
                            </div></td>
                            <td><button className="icono-btn boton-eliminar-fila" title="Eliminar fila" aria-label="Eliminar fila"
                              onClick={() => {
                                if (window.confirm('¿Eliminar esta observación de la valorización?')) {
                                  setFilasEditadas((actuales) => actuales.filter((item) => item.id !== fila.id));
                                }
                              }}>
                              <Trash2 size={17} /></button></td>
                          </tr>
                        ))}
                        {!filasEditadas.length && <tr><td colSpan="9" className="valorizacion-vacia">No quedan filas en la valorización.</td></tr>}
                      </tbody>
                    </table>
                  </div>
                  <div className="valorizacion-totales" aria-live="polite">
                    <div><strong>Subtotal neto</strong><span>$ {formatoPesos(subtotalNeto)}</span></div>
                    <div><strong>IVA (19%)</strong><span>$ {formatoPesos(iva)}</span></div>
                    <div><strong>Total</strong><span>$ {formatoPesos(total)}</span></div>
                  </div>
                  <div className="valorizacion-informacion-adicional">
                    <label htmlFor="informacion-adicional-informe">Información adicional para el informe final</label>
                    <p>Escribe aquí el texto que quieres que aparezca en el informe definitivo.</p>
                    <textarea id="informacion-adicional-informe" value={informacionAdicional}
                      maxLength={5000} rows={4} placeholder="Escribe la información adicional…"
                      onChange={(e) => setInformacionAdicional(e.target.value)} />
                    <small>{informacionAdicional.length}/5000 caracteres</small>
                  </div>
                  <p className="valorizacion-nota">Los datos del tablero son de solo lectura. Puedes editar observaciones y valores de reparación, asignar criticidad o eliminar filas.</p>
                </div>
              </main>
              <footer className="revision-acciones">
                <button className="btn btn-secundario" onClick={cancelarEditor} disabled={guardandoRevision}><X size={18} /> Cancelar</button>
                <button className="btn btn-primario" onClick={guardarValorizacion} disabled={guardandoRevision}>
                  <Check size={18} /> {guardandoRevision ? 'Guardando…' : 'Guardar'}
                </button>
              </footer>
            </>
          ) : (
            <>
              <main className="revision-vista">
                {vistaPreviaUrl ? <iframe title="Vista previa del documento Word" src={vistaPreviaUrl} />
                  : <div className="revision-cargando">No se pudo cargar la vista previa.</div>}
              </main>
              <footer className="revision-acciones">
                {pantallaRevision === 'definitivo' ? (
                  <button className="btn btn-primario" onClick={descargarInformeFinal}><Download size={18} /> Descargar Word definitivo</button>
                ) : revision?.estado === 'VALORIZACION_GUARDADA' ? (
                  <>
                    <button className="btn btn-secundario" onClick={cerrarRevision}><X size={18} /> Cancelar</button>
                    <button className="btn btn-secundario" onClick={abrirEditorCorrecciones}><Pencil size={18} /> Corregir texto</button>
                    <button className="btn btn-secundario" onClick={abrirEditor}><Pencil size={18} /> Editar valorización</button>
                    <button className="btn btn-primario" onClick={generarInformeDefinitivo} disabled={generandoInforme}>
                      <FileCheck2 size={18} /> {generandoInforme ? 'Generando…' : 'Generar informe'}
                    </button>
                  </>
                ) : (
                  <>
                    <button className="btn btn-secundario" onClick={cerrarRevision}><X size={18} /> Cancelar</button>
                    <button className="btn btn-secundario" onClick={abrirEditorCorrecciones}><Pencil size={18} /> Corregir texto</button>
                    <button className="btn btn-primario" onClick={abrirEditor}><Pencil size={18} /> Revisar valorización</button>
                  </>
                )}
              </footer>
            </>
          )}
        </div>
      )}
    </div>
  );
}
