import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ChevronDown, ChevronUp, Download, FileCheck2, FileSpreadsheet, FileText, History, Pencil, Search } from 'lucide-react';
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

  const abrirRevisionEnPestanas = (tarea) => {
    const prefijo = location.pathname.startsWith('/admin/') ? '/admin/documentos' : '/documentos';
    const rutaValorizacion = `${prefijo}/${tarea.id}/valorizacion`;
    const rutaWord = `${prefijo}/${tarea.id}/word`;
    // Ambos open deben ocurrir directamente en el gesto del usuario para
    // que el navegador permita las dos pestañas nuevas.
    const pestanaWord = window.open(rutaWord, '_blank');
    const pestanaValorizacion = window.open(rutaValorizacion, '_blank');
    if (pestanaWord) pestanaWord.opener = null;
    if (pestanaValorizacion) pestanaValorizacion.opener = null;
    setPestanasBloqueadas(pestanaWord && pestanaValorizacion ? null : {
      rutaWord: pestanaWord ? null : rutaWord,
      rutaValorizacion: pestanaValorizacion ? null : rutaValorizacion,
    });
  };

  const rutaRevision = location.pathname.match(/\/documentos\/(\d+)\/(valorizacion|informe|word)$/);
  if (rutaRevision) return rutaRevision[2] === 'valorizacion'
    ? <RevisionValorizacion tareaId={rutaRevision[1]} />
    : <RevisionWord tareaId={rutaRevision[1]} modo={rutaRevision[2]} />;

  return (
    <div>
      <h1 className="titulo-pagina">Documentos</h1>
      <p className="subtitulo-pagina">Busca tareas finalizadas, revisa su valorización y aprueba el informe.</p>

      {error && <div className="error-banner">{error}</div>}
      {pestanasBloqueadas && <div className="error-banner" role="alert">
        El navegador bloqueó una o más pestañas. Permite ventanas emergentes para este sitio y abre la pantalla pendiente:
        {pestanasBloqueadas.rutaWord && <> <a href={pestanasBloqueadas.rutaWord} target="_blank" rel="noreferrer">Abrir Word</a></>}
        {pestanasBloqueadas.rutaValorizacion && <> <a href={pestanasBloqueadas.rutaValorizacion} target="_blank" rel="noreferrer">Abrir valorización</a></>}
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
            <p className="descripcion">Tareas que aún requieren valorización y generación del Word definitivo.</p>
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
                      <button className="btn btn-primario boton-revisar-informe" onClick={() => abrirRevisionEnPestanas(tarea)}>
                        <Pencil size={15} /> Revisar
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
                    <th>Nombre edificio</th><th>Técnico cabecera</th><th>Inicio</th><th>Término</th><th>Word</th></tr>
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
                      <td><button className="icono-descarga-informe" title={`Descargar Word ${tarea.codigo}`}
                        aria-label={`Descargar informe Word ${tarea.codigo}`}
                        disabled={descargando === `/documentos/tareas/${tarea.id}/informe-final.docx`}
                        onClick={() => descargar(`/documentos/tareas/${tarea.id}/informe-final.docx`,
                          nombreAlternativo(tarea, '.docx'))}>
                        <Download size={19} />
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
