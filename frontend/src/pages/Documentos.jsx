import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Archive, Check, ChevronDown, ChevronUp, Eye, FileCheck2, FileSpreadsheet, FileText, History, Pencil, Search } from 'lucide-react';
import { api, mensajeError, mensajeErrorBlob } from '../api/client';
import { useLocation } from 'react-router-dom';
import RevisionValorizacion from './RevisionValorizacion';
import RevisionWord from './RevisionWord';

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

function fechaClave(fecha) {
  if (!fecha) return '';
  const partes = new Intl.DateTimeFormat('en-CA', {
    year: 'numeric', month: '2-digit', day: '2-digit', timeZone: 'America/Santiago',
  }).formatToParts(new Date(fecha));
  const parte = (tipo) => partes.find((elemento) => elemento.type === tipo)?.value || '';
  return `${parte('year')}-${parte('month')}-${parte('day')}`;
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

function FiltroTexto({ ariaLabel, ...props }) {
  return (
    <span className="filtro-texto-con-icono">
      <Search size={14} aria-hidden="true" />
      <input aria-label={ariaLabel} {...props} />
    </span>
  );
}

export default function Documentos() {
  const location = useLocation();
  const [filtroHistorial, setFiltroHistorial] = useState({
    fechaDesde: '',
    fechaHasta: '',
  });
  const [tareasPendientes, setTareasPendientes] = useState([]);
  const [informesDefinitivos, setInformesDefinitivos] = useState([]);
  const [filtrosDefinitivos, setFiltrosDefinitivos] = useState({
    codigo: '', direccion: '', nombreRecinto: '', nombreTecnico: '', fechaInicio: '', fechaFin: '',
  });
  const [mostrarDefinitivos, setMostrarDefinitivos] = useState(true);
  const [cargandoTareas, setCargandoTareas] = useState(false);
  const [error, setError] = useState('');
  const [pestanasBloqueadas, setPestanasBloqueadas] = useState(null);
  const [descargando, setDescargando] = useState('');
  const [progresoDescarga, setProgresoDescarga] = useState(null);
  const [finalizandoTarea, setFinalizandoTarea] = useState(null);
  const cargandoListasRef = useRef(false);

  const cargarListasInformes = useCallback(async ({ silencioso = false } = {}) => {
    if (cargandoListasRef.current) return;
    cargandoListasRef.current = true;
    if (!silencioso) {
      setCargandoTareas(true);
      setError('');
    }
    try {
      const [pendientes, definitivos] = await Promise.allSettled([
        api.get('/documentos/informes/pendientes'),
        api.get('/documentos/informes/definitivos'),
      ]);
      const errores = [];
      if (pendientes.status === 'fulfilled') {
        setTareasPendientes(pendientes.value.data);
      } else {
        errores.push(`pendientes: ${pendientes.reason?.response?.data?.mensaje || 'no se pudieron cargar'}`);
      }
      if (definitivos.status === 'fulfilled') {
        setInformesDefinitivos(definitivos.value.data);
      } else {
        errores.push(`definitivos: ${definitivos.reason?.response?.data?.mensaje || 'no se pudieron cargar'}`);
      }
      if (!silencioso) setError(errores.length ? `Error al cargar informes ${errores.join('; ')}.` : '');
    } catch {
      if (!silencioso) setError('No se pudieron cargar las listas de informes.');
    } finally {
      cargandoListasRef.current = false;
      if (!silencioso) setCargandoTareas(false);
    }
  }, []);

  useEffect(() => { cargarListasInformes(); }, [cargarListasInformes]);

  useEffect(() => {
    const intervalo = window.setInterval(() => cargarListasInformes({ silencioso: true }), 5000);
    return () => window.clearInterval(intervalo);
  }, [cargarListasInformes]);

  useEffect(() => {
    const actualizarListas = () => cargarListasInformes({ silencioso: true });
    window.addEventListener('aring:refresh-data', actualizarListas);
    return () => window.removeEventListener('aring:refresh-data', actualizarListas);
  }, [cargarListasInformes]);

  const sugerenciasFiltro = (campo) => [...new Set(informesDefinitivos
    .map((informe) => informe[campo])
    .filter((valor) => typeof valor === 'string' && valor.trim()))];

  const definitivosFiltrados = useMemo(() => {
    const contiene = (valor, filtro) => !filtro.trim()
      || String(valor || '').toLocaleLowerCase('es-CL').includes(filtro.trim().toLocaleLowerCase('es-CL'));
    return informesDefinitivos.filter((informe) => {
      return contiene(informe.codigo, filtrosDefinitivos.codigo)
        && contiene(informe.direccion, filtrosDefinitivos.direccion)
        && contiene(informe.nombreRecinto, filtrosDefinitivos.nombreRecinto)
        && contiene(informe.nombreTecnico, filtrosDefinitivos.nombreTecnico)
        && (!filtrosDefinitivos.fechaInicio || fechaClave(informe.fechaInicio) === filtrosDefinitivos.fechaInicio)
        && (!filtrosDefinitivos.fechaFin || fechaClave(informe.fechaFin) === filtrosDefinitivos.fechaFin);
    });
  }, [informesDefinitivos, filtrosDefinitivos]);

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
    const fecha = tarea.fechaFin || tarea.fechaInicio;
    const fechaArchivo = fecha
      ? new Intl.DateTimeFormat('en-GB', {
          day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'America/Santiago',
        }).format(new Date(fecha)).replaceAll('/', '-')
      : 'sin-fecha';
    const edificio = String(tarea.nombreRecinto || 'Tarea').trim().replaceAll(/\s+/g, '-');
    return `${tarea.codigo}-${edificio}-${fechaArchivo}${extension}`;
  };

  const abrirRevision = (tarea, vista) => {
    const prefijo = location.pathname.startsWith('/admin/') ? '/admin/documentos' : '/documentos';
    const ruta = `${prefijo}/${tarea.id}/${vista}`;
    const pestana = window.open(ruta, '_blank');
    if (pestana) {
      pestana.opener = null;
      setPestanasBloqueadas(null);
    } else {
      setPestanasBloqueadas({ ruta, vista });
    }
  };

  const terminarInforme = async (tarea) => {
    if (!window.confirm(`¿Generar el informe definitivo de la tarea ${tarea.codigo}? La edición quedará cerrada.`)) return;
    setFinalizandoTarea(tarea.id);
    setError('');
    try {
      await api.post(`/documentos/tareas/${tarea.id}/revision/finalizar`);
      await cargarListasInformes({ silencioso: true });
    } catch (e) {
      setError(mensajeError(e));
      await cargarListasInformes({ silencioso: true });
    } finally {
      setFinalizandoTarea(null);
    }
  };

  const rutaRevision = location.pathname.match(/\/documentos\/(\d+)\/(valorizacion|informe|word|vista)$/);
  if (rutaRevision) return rutaRevision[2] === 'valorizacion'
    ? <RevisionValorizacion tareaId={rutaRevision[1]} />
    : <RevisionWord tareaId={rutaRevision[1]} modo={rutaRevision[2]} />;

  return (
    <div>
      <h1 className="titulo-pagina">Documentos</h1>
      <p className="subtitulo-pagina">Busca tareas finalizadas, revisa su valorización y aprueba el informe.</p>

      {error && <div className="error-banner">{error}</div>}
      {pestanasBloqueadas && <div className="error-banner" role="alert">
        El navegador bloqueó la pestaña. Permite ventanas emergentes para este sitio o
        <a href={pestanasBloqueadas.ruta} target="_blank" rel="noreferrer"> abre {pestanasBloqueadas.vista === 'valorizacion' ? 'la valorización' : pestanasBloqueadas.vista === 'vista' ? 'la vista del informe' : 'el Informe'}</a>.
      </div>}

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

      <section className="tarjeta-documento tarjeta-informes-pendientes">
        <div className="cabecera-lista-informes">
          <div>
            <h3><FileText size={19} /> Informes de tareas finalizadas</h3>
            <p className="descripcion">Avanza en orden: guarda la valorización, revisa el informe y termina para generar el documento definitivo.</p>
          </div>
          <strong className="contador-informes">{tareasPendientes.length} pendientes</strong>
        </div>
        {cargandoTareas ? <p className="descripcion">Cargando tareas finalizadas…</p> : tareasPendientes.length ? (
          <div className="tabla-informes-contenedor">
            <table className="tabla-informes">
              <thead><tr>
                <th>Tipo de tarea</th><th>ID</th><th>Dirección</th><th>Nombre edificio</th>
                <th>Técnico cabecera</th><th>Fecha de inicio</th><th>Fecha de término</th><th>Acción</th>
              </tr></thead>
              <tbody>{tareasPendientes.map((tarea) => (
                <tr key={tarea.id}>
                  <td>{tarea.tipoTarea}</td><td>{tarea.codigo}</td><td>{tarea.direccion}</td>
                  <td>{tarea.nombreRecinto}</td><td>{tarea.nombreTecnico}</td>
                  <td>{fechaTarea(tarea.fechaInicio)}</td><td>{fechaTarea(tarea.fechaFin)}</td>
                  <td>{tarea.tieneTableros ? (
                    <div className="acciones-informe-pendiente">
                      <button className="btn btn-primario boton-revisar-informe" onClick={() => abrirRevision(tarea, 'valorizacion')}>
                        <Pencil size={15} /> Valorización
                      </button>
                      <button className="btn btn-secundario boton-revisar-informe"
                        disabled={tarea.estadoRevision !== 'VALORIZACION_GUARDADA' || tarea.wordEdicionAbierta}
                        title={tarea.estadoRevision !== 'VALORIZACION_GUARDADA' ? 'Guarda primero la valorización.' : tarea.wordEdicionAbierta ? 'Cierra la edición Word que ya está abierta.' : undefined}
                        onClick={() => abrirRevision(tarea, 'informe')}>
                        <FileText size={15} /> Informe
                      </button>
                      <button className="btn btn-accion-finalizar boton-revisar-informe"
                        disabled={finalizandoTarea === tarea.id || tarea.estadoRevision !== 'VALORIZACION_GUARDADA' || tarea.wordDesactualizado || tarea.wordEdicionAbierta || !tarea.wordRevisado}
                        title={!tarea.wordRevisado ? 'Abre, revisa y cierra el Informe antes de terminar.' : tarea.wordDesactualizado ? 'Actualiza y guarda el Word.' : tarea.wordEdicionAbierta ? 'Cierra la edición Word primero.' : undefined}
                        onClick={() => terminarInforme(tarea)}>
                        <Check size={15} /> {finalizandoTarea === tarea.id ? 'Terminando…' : 'Terminar'}
                      </button>
                    </div>
                  ) : <span title="La tarea terminó, pero todavía no hay tableros recibidos en el servidor.">
                    Sin tableros recibidos
                  </span>}</td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        ) : <p className="mensaje-lista-informes">No hay tareas pendientes de valorizar. ¡Todo al día!</p>}
      </section>

      <section className="tarjeta-documento tarjeta-informes-definitivos">
        <button className="cabecera-lista-informes cabecera-plegable" onClick={() => setMostrarDefinitivos((actual) => !actual)}
          aria-expanded={mostrarDefinitivos}>
          <span>
            <h3><FileCheck2 size={19} /> Tareas finalizadas</h3>
            <span className="descripcion">Informes definitivos listos para consultar y descargar en Word.</span>
          </span>
          <span className="cabecera-lista-final-derecha">
            <strong className="contador-informes">{informesDefinitivos.length} informes</strong>
            {mostrarDefinitivos ? <ChevronUp size={20} /> : <ChevronDown size={20} />}
          </span>
        </button>
        {mostrarDefinitivos && (
          <>
            <div className="tabla-informes-contenedor">
              <table className="tabla-informes">
                <thead>
                  <tr><th>Tipo de tarea <small>Filtro futuro</small></th><th>ID</th><th>Dirección</th>
                    <th>Nombre edificio</th><th>Técnico cabecera</th><th>Inicio</th><th>Término</th><th>Archivos ZIP</th></tr>
                  <tr className="fila-filtros-informes">
                    <th><span className="filtro-futuro">Próximamente</span></th>
                    <th><FiltroTexto ariaLabel="Filtrar por ID" list="sugerencias-codigos-finales" value={filtrosDefinitivos.codigo}
                      onChange={(e) => setFiltrosDefinitivos((f) => ({ ...f, codigo: e.target.value }))} placeholder="ID" /></th>
                    <th><FiltroTexto ariaLabel="Filtrar por dirección" list="sugerencias-direcciones-finales" value={filtrosDefinitivos.direccion}
                      onChange={(e) => setFiltrosDefinitivos((f) => ({ ...f, direccion: e.target.value }))} placeholder="Dirección" /></th>
                    <th><FiltroTexto ariaLabel="Filtrar por edificio" list="sugerencias-edificios-finales" value={filtrosDefinitivos.nombreRecinto}
                      onChange={(e) => setFiltrosDefinitivos((f) => ({ ...f, nombreRecinto: e.target.value }))} placeholder="Edificio" /></th>
                    <th><FiltroTexto ariaLabel="Filtrar por técnico" list="sugerencias-tecnicos-finales" value={filtrosDefinitivos.nombreTecnico}
                      onChange={(e) => setFiltrosDefinitivos((f) => ({ ...f, nombreTecnico: e.target.value }))} placeholder="Técnico" /></th>
                    <th><input type="date" aria-label="Filtrar por fecha de inicio" value={filtrosDefinitivos.fechaInicio}
                      onChange={(e) => setFiltrosDefinitivos((f) => ({ ...f, fechaInicio: e.target.value }))} /></th>
                    <th><input type="date" aria-label="Filtrar por fecha de término" value={filtrosDefinitivos.fechaFin}
                      onChange={(e) => setFiltrosDefinitivos((f) => ({ ...f, fechaFin: e.target.value }))} /></th>
                    <th><button className="btn-limpiar-filtros" onClick={() => setFiltrosDefinitivos({
                      codigo: '', direccion: '', nombreRecinto: '', nombreTecnico: '', fechaInicio: '', fechaFin: '',
                    })}>Limpiar</button></th>
                  </tr>
                </thead>
                <tbody>
                  {definitivosFiltrados.map((tarea) => (
                    <tr key={tarea.id}>
                      <td>{tarea.tipoTarea}</td><td>{tarea.codigo}</td><td>{tarea.direccion}</td>
                      <td>{tarea.nombreRecinto}</td><td>{tarea.nombreTecnico}</td>
                      <td>{fechaTarea(tarea.fechaInicio)}</td><td>{fechaTarea(tarea.fechaFin)}</td>
                      <td><button className="icono-descarga-informe" title={`Descargar Word y Excel en ZIP ${tarea.codigo}`}
                        aria-label={`Descargar informe Word y Excel de valorización en ZIP ${tarea.codigo}`}
                        disabled={descargando === `/documentos/tareas/${tarea.id}/documentos-finales.zip`}
                        onClick={() => descargar(`/documentos/tareas/${tarea.id}/documentos-finales.zip`,
                          nombreAlternativo(tarea, '.zip'))}>
                        <Archive size={19} />
                      </button></td>
                    </tr>
                  ))}
                  {!definitivosFiltrados.length && <tr><td colSpan="8" className="sin-informes-encontrados">
                    {informesDefinitivos.length ? 'No hay informes que coincidan con esos filtros.' : 'Aún no hay informes definitivos.'}
                  </td></tr>}
                </tbody>
              </table>
            </div>
            {['codigo', 'direccion', 'nombreRecinto', 'nombreTecnico'].map((campo) => (
              <datalist key={campo} id={`sugerencias-${campo === 'nombreRecinto' ? 'edificios' : campo === 'nombreTecnico' ? 'tecnicos' : campo === 'codigo' ? 'codigos' : 'direcciones'}-finales`}>
                {sugerenciasFiltro(campo).map((valor) => <option key={valor} value={valor} />)}
              </datalist>
            ))}
            {informesDefinitivos.length > 0 && <p className="descripcion contador-filtrado-informes">
              Mostrando {definitivosFiltrados.length} de {informesDefinitivos.length} informes.
            </p>}
          </>
        )}
      </section>

    </div>
  );
}
