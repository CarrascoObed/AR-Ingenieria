import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { ArrowLeft, Check, ChevronDown, ChevronUp, Download, FileCheck2, FileSpreadsheet, FileText, History, Pencil, Search, Trash2, X } from 'lucide-react';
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

const formatoNumeroCLP = new Intl.NumberFormat('es-CL', { maximumFractionDigits: 0 });

function montoEnPesos(valor) {
  const texto = String(valor ?? '').trim();
  if (!texto) return 0n;
  const decimal = texto.match(/^(\d+)(?:\.(\d+))?$/);
  if (decimal) {
    const pesos = BigInt(decimal[1]);
    return decimal[2]?.[0] >= '5' ? pesos + 1n : pesos;
  }
  const digitos = texto.replace(/\D/g, '');
  return digitos ? BigInt(digitos) : 0n;
}

function textoMontoCLP(valor) {
  if (String(valor ?? '').trim() === '') return '';
  const pesos = montoEnPesos(valor);
  return formatoNumeroCLP.format(pesos);
}

function CampoMontoCLP({ descripcion, value, onChange }) {
  const inputRef = useRef(null);
  const digitosCursor = useRef(null);
  const valorVisible = textoMontoCLP(value);

  useLayoutEffect(() => {
    if (digitosCursor.current == null || !inputRef.current) return;
    const objetivo = digitosCursor.current;
    let digitos = 0;
    let posicion = 0;
    while (posicion < valorVisible.length && digitos < objetivo) {
      if (/\d/.test(valorVisible[posicion])) digitos += 1;
      posicion += 1;
    }
    inputRef.current.setSelectionRange(posicion, posicion);
    digitosCursor.current = null;
  }, [valorVisible]);

  return (
    <div className="valor-reparacion-celda">
      <span aria-hidden="true">$</span>
      <input
        ref={inputRef}
        aria-label={`Valor de reparación ${descripcion}`}
        type="text"
        inputMode="numeric"
        autoComplete="off"
        value={valorVisible}
        placeholder="Escribir valor"
        onChange={(evento) => {
          const texto = evento.target.value;
          const cursor = evento.target.selectionStart ?? texto.length;
          digitosCursor.current = texto.slice(0, cursor).replace(/\D/g, '').length;
          onChange(texto.replace(/\D/g, '').slice(0, 15));
        }}
      />
    </div>
  );
}

export default function Documentos() {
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
  const [tareaSeleccionada, setTareaSeleccionada] = useState(null);
  const [cargandoTareas, setCargandoTareas] = useState(false);
  const [error, setError] = useState('');
  const [descargando, setDescargando] = useState('');
  const [progresoDescarga, setProgresoDescarga] = useState(null);
  const [pantallaRevision, setPantallaRevision] = useState('');
  const [revision, setRevision] = useState(null);
  const [filasEditadas, setFilasEditadas] = useState([]);
  const [comentariosFinalesEditados, setComentariosFinalesEditados] = useState('');
  const [correccionesEditadas, setCorreccionesEditadas] = useState([]);
  const [vistaPreviaUrl, setVistaPreviaUrl] = useState('');
  const [cargandoRevision, setCargandoRevision] = useState(false);
  const [guardandoRevision, setGuardandoRevision] = useState(false);
  const [generandoInforme, setGenerandoInforme] = useState(false);
  const cargandoListasRef = useRef(false);

  useEffect(() => () => {
    if (vistaPreviaUrl) URL.revokeObjectURL(vistaPreviaUrl);
  }, [vistaPreviaUrl]);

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

  const resumenMontos = useMemo(() => {
    const subtotal = filasEditadas.reduce((suma, fila) => suma + montoEnPesos(fila.valorReparacion), 0n);
    const iva = (subtotal * 19n + 50n) / 100n;
    return { subtotal, iva, total: subtotal + iva };
  }, [filasEditadas]);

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

  const cargarVistaPrevia = async (tareaId) => {
    const res = await api.get(`/documentos/tareas/${tareaId}/revision/vista-previa.pdf`, {
      params: { _preview: Date.now() },
      responseType: 'blob',
      headers: { 'Cache-Control': 'no-cache' },
    });
    const url = URL.createObjectURL(new Blob([res.data], { type: 'application/pdf' }));
    setVistaPreviaUrl((anterior) => {
      if (anterior) URL.revokeObjectURL(anterior);
      return url;
    });
  };

  const abrirRevision = async (tarea = tareaSeleccionada) => {
    if (!tarea) return;
    setTareaSeleccionada(tarea);
    setError('');
    setCargandoRevision(true);
    setPantallaRevision('cargando');
    try {
      const { data } = await api.get(`/documentos/tareas/${tarea.id}/revision`);
      setRevision(data);
      setFilasEditadas(data.filas || []);
      setComentariosFinalesEditados(data.informacionAdicional || '');
      setCorreccionesEditadas(data.correcciones || []);
      await cargarVistaPrevia(tarea.id);
      setPantallaRevision(data.informeFinalizado ? 'definitivo' : 'previa');
    } catch (err) {
      setPantallaRevision('');
      setError(mensajeError(err));
    } finally {
      setCargandoRevision(false);
    }
  };

  const cerrarRevision = () => {
    setPantallaRevision('');
    setVistaPreviaUrl((anterior) => {
      if (anterior) URL.revokeObjectURL(anterior);
      return '';
    });
  };

  const abrirEditor = () => {
    if (revision?.informeFinalizado || revision?.estado === 'FINALIZADO') return;
    setFilasEditadas(revision?.filas || []);
    setComentariosFinalesEditados(revision?.informacionAdicional || '');
    setPantallaRevision('editor');
  };

  const abrirEditorCorrecciones = () => {
    if (revision?.informeFinalizado || revision?.estado !== 'VALORIZACION_GUARDADA') return;
    setCorreccionesEditadas(revision?.correcciones || []);
    setPantallaRevision('correcciones');
  };

  const agregarCorreccion = () => {
    if (correccionesEditadas.length >= 50) return;
    setCorreccionesEditadas((actuales) => [...actuales, { textoBuscar: '', textoCorregido: '' }]);
  };

  const cambiarCorreccion = (indice, campo, valor) => {
    setCorreccionesEditadas((actuales) => actuales.map((correccion, i) =>
      i === indice ? { ...correccion, [campo]: valor } : correccion));
  };

  const guardarCorrecciones = async () => {
    if (correccionesEditadas.some((correccion) => !correccion.textoBuscar?.trim()
      || !correccion.textoCorregido?.trim()
      || correccion.textoBuscar.trim() === correccion.textoCorregido.trim())) {
      setError('Completa cada corrección con el texto actual y su versión corregida.');
      return;
    }
    if (!window.confirm('¿Guardar las correcciones y actualizar la vista previa del informe?')) return;
    setGuardandoRevision(true);
    setError('');
    try {
      const { data } = await api.put(`/documentos/tareas/${tareaSeleccionada.id}/revision`, {
        filas: filasEditadas,
        informacionAdicional: comentariosFinalesEditados,
        correcciones: correccionesEditadas,
      });
      setRevision(data);
      setFilasEditadas(data.filas || []);
      setComentariosFinalesEditados(data.informacionAdicional || '');
      setCorreccionesEditadas(data.correcciones || []);
      await cargarVistaPrevia(tareaSeleccionada.id);
      setPantallaRevision('previa');
    } catch (err) {
      setError(mensajeError(err));
    } finally {
      setGuardandoRevision(false);
    }
  };

  const cancelarEditor = () => {
    setFilasEditadas(revision?.filas || []);
    setComentariosFinalesEditados(revision?.informacionAdicional || '');
    setPantallaRevision('previa');
  };

  const guardarValorizacion = async () => {
    if (!window.confirm('¿Confirmas estos cambios en la valorización? Se guardarán como borrador para incorporarlos al informe.')) return;
    setGuardandoRevision(true);
    setError('');
    try {
      const { data } = await api.put(`/documentos/tareas/${tareaSeleccionada.id}/revision`, {
        filas: filasEditadas,
        informacionAdicional: comentariosFinalesEditados,
      });
      setRevision(data);
      setFilasEditadas(data.filas || []);
      setComentariosFinalesEditados(data.informacionAdicional || '');
      await cargarVistaPrevia(tareaSeleccionada.id);
      setPantallaRevision('previa');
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
      await cargarVistaPrevia(tareaSeleccionada.id);
      setPantallaRevision('definitivo');
      await cargarListasInformes();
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
                    <button className="btn btn-primario boton-revisar-informe" onClick={() => abrirRevision(tarea)}
                      disabled={cargandoRevision}>
                      <Pencil size={15} /> Revisar
                    </button>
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

      {!!pantallaRevision && (
        <div className="revision-pantalla" role="dialog" aria-modal="true" aria-label="Revisión del informe">
          <header className="revision-barra">
            <button className="btn btn-secundario" onClick={pantallaRevision === 'editor' ? cancelarEditor
              : pantallaRevision === 'correcciones' ? () => setPantallaRevision('previa') : cerrarRevision}
              disabled={pantallaRevision === 'cargando'}>
              <ArrowLeft size={18} /> Volver
            </button>
            <div>
              <strong>{pantallaRevision === 'editor' ? 'Valorización de servicios'
                : pantallaRevision === 'correcciones' ? 'Correcciones del informe' : 'Vista previa del informe Word'}</strong>
              <span>{tareaSeleccionada?.nombreRecinto} · {tareaSeleccionada?.codigo}</span>
            </div>
            <span className={`revision-estado${pantallaRevision === 'definitivo' ? ' definitivo' : ''}`}>
              {pantallaRevision === 'definitivo' ? <><FileCheck2 size={15} /> Definitivo</> : 'Borrador de revisión'}
            </span>
          </header>
          {error && <div className="revision-error" role="alert">{error}</div>}

          {pantallaRevision === 'cargando' ? (
            <div className="revision-cargando"><div className="spinner" />Preparando el informe y su vista previa…</div>
          ) : pantallaRevision === 'editor' ? (
            <>
              <main className="revision-editor">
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
                            <td><CampoMontoCLP descripcion={fila.descripcion} value={fila.valorReparacion}
                              onChange={(valor) => cambiarFila(fila.id, 'valorReparacion', valor)} /></td>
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
                  <p className="valorizacion-nota">Los datos del tablero son de solo lectura. Puedes editar observaciones y valores de reparación, asignar criticidad o eliminar filas.</p>
                  <div className="valorizacion-totales" aria-live="polite" aria-label="Resumen de valorización">
                    <div><span>Subtotal neto</span><strong>$ {formatoNumeroCLP.format(resumenMontos.subtotal)}</strong></div>
                    <div><span>IVA (19 %)</span><strong>$ {formatoNumeroCLP.format(resumenMontos.iva)}</strong></div>
                    <div><span>Total</span><strong>$ {formatoNumeroCLP.format(resumenMontos.total)}</strong></div>
                  </div>
                  <div className="valorizacion-informacion-adicional">
                    <label htmlFor="comentarios-finales-valorizacion">Comentarios finales</label>
                    <p>Estos comentarios se guardarán y aparecerán en el informe final.</p>
                    <textarea id="comentarios-finales-valorizacion" maxLength={5000} rows={4}
                      value={comentariosFinalesEditados}
                      placeholder="Escriba aquí sus comentarios u observaciones finales..."
                      onChange={(e) => setComentariosFinalesEditados(e.target.value)} />
                    <small>{comentariosFinalesEditados.length}/5000 caracteres</small>
                  </div>
                </div>
              </main>
              <footer className="revision-acciones">
                <button className="btn btn-secundario" onClick={cancelarEditor} disabled={guardandoRevision}><X size={18} /> Cancelar</button>
                <button className="btn btn-primario" onClick={guardarValorizacion} disabled={guardandoRevision}>
                  <Check size={18} /> {guardandoRevision ? 'Guardando…' : 'Guardar'}
                </button>
              </footer>
            </>
          ) : pantallaRevision === 'correcciones' ? (
            <>
              <main className="revision-editor">
                <section className="correcciones-informe">
                  <h2>Correcciones de texto</h2>
                  <p>Escribe el texto tal como aparece en el informe y su versión corregida. Se aplicará al generar el Word definitivo.</p>
                  {correccionesEditadas.map((correccion, indice) => (
                    <div className="correccion-informe-fila" key={`correccion-${indice}`}>
                      <label>
                        <span>Texto actual</span>
                        <textarea value={correccion.textoBuscar} maxLength={2000} rows={2}
                          onChange={(e) => cambiarCorreccion(indice, 'textoBuscar', e.target.value)} />
                      </label>
                      <label>
                        <span>Texto corregido</span>
                        <textarea value={correccion.textoCorregido} maxLength={2000} rows={2}
                          onChange={(e) => cambiarCorreccion(indice, 'textoCorregido', e.target.value)} />
                      </label>
                      <button className="icono-btn boton-eliminar-fila" title="Quitar corrección" aria-label="Quitar corrección"
                        onClick={() => setCorreccionesEditadas((actuales) => actuales.filter((_, i) => i !== indice))}>
                        <Trash2 size={17} />
                      </button>
                    </div>
                  ))}
                  <button className="btn btn-secundario" onClick={agregarCorreccion} disabled={correccionesEditadas.length >= 50}>
                    Agregar corrección
                  </button>
                </section>
              </main>
              <footer className="revision-acciones">
                <button className="btn btn-secundario" onClick={() => setPantallaRevision('previa')} disabled={guardandoRevision}>
                  <X size={18} /> Cancelar
                </button>
                <button className="btn btn-primario" onClick={guardarCorrecciones} disabled={guardandoRevision}>
                  <Check size={18} /> {guardandoRevision ? 'Guardando…' : 'Guardar correcciones'}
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
                    <button className="btn btn-secundario" onClick={abrirEditor}><Pencil size={18} /> Editar valorización</button>
                    <button className="btn btn-secundario" onClick={abrirEditorCorrecciones}><Pencil size={18} /> Corregir texto</button>
                    <button className="btn btn-primario" onClick={generarInformeDefinitivo} disabled={generandoInforme}>
                      <FileCheck2 size={18} /> {generandoInforme ? 'Generando…' : 'Generar informe'}
                    </button>
                  </>
                ) : (
                  <>
                    <button className="btn btn-secundario" onClick={cerrarRevision}><X size={18} /> Cancelar</button>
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
