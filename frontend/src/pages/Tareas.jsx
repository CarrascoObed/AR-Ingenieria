import { useState } from 'react';
import { Pencil, Plus, Trash2, Wrench } from 'lucide-react';
import { api, mensajeError } from '../api/client';
import { invalidarConsultas, useCachedQuery } from '../api/queryCache';
import {
  Cargando,
  ChipEstado,
  Confirmar,
  ErrorBanner,
  Modal,
  OkBanner,
  Vacio,
} from '../ui/Componentes';

const FORM_VACIO = {
  tipo: 'MANTENIMIENTO',
  direccion: '',
  nombreRecinto: '',
  descripcion: '',
  tecnicoCabeceraId: '',
};

/** Minúsculas sin tildes ni 'ñ': hace la búsqueda insensible a acentos. */
function normalizar(texto) {
  return (texto || '')
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '');
}

export default function Tareas() {
  const consultaTareas = useCachedQuery('tareas', async () => {
    const res = await api.get('/tareas');
    return res.data.filter((tarea) => tarea.estado === 'No iniciada' || tarea.estado === 'En proceso');
  });
  const consultaTecnicos = useCachedQuery('tecnicos', async () => {
    const res = await api.get('/tecnicos');
    return res.data;
  });
  const consultaClientes = useCachedQuery('clientes', async () => {
    const res = await api.get('/clientes');
    return res.data;
  });
  const tareas = consultaTareas.data || [];
  const tecnicos = consultaTecnicos.data || [];
  const clientes = consultaClientes.data || [];
  const cargando = consultaTareas.isLoading || consultaTecnicos.isLoading;
  const [clienteId, setClienteId] = useState('');
  const [sugerenciasAbiertas, setSugerenciasAbiertas] = useState(false);
  const [campoBusquedaCliente, setCampoBusquedaCliente] = useState('direccion');
  const [error, setError] = useState('');
  const [aviso, setAviso] = useState('');

  const [crearAbierto, setCrearAbierto] = useState(false);
  const [form, setForm] = useState(FORM_VACIO);
  const [creando, setCreando] = useState(false);

  const [editando, setEditando] = useState(null);
  const [formEdit, setFormEdit] = useState(null);
  const [guardando, setGuardando] = useState(false);

  const [eliminando, setEliminando] = useState(null);
  const [confirmarAbierto, setConfirmarAbierto] = useState(false);

  const formCompleto =
    form.tipo === 'MANTENIMIENTO' &&
    form.direccion.trim() !== '' &&
    form.nombreRecinto.trim() !== '' &&
    form.descripcion.trim() !== '' &&
    form.tecnicoCabeceraId !== '';

  const abrirCrear = () => {
    setForm(FORM_VACIO);
    setClienteId('');
    setSugerenciasAbiertas(false);
    setError('');
    setCrearAbierto(true);
  };

  const crearTarea = async (e) => {
    e.preventDefault();
    if (!formCompleto) return;
    setCreando(true);
    setError('');
    try {
      const res = await api.post('/tareas', {
        ...form,
        tecnicoCabeceraId: Number(form.tecnicoCabeceraId),
        clienteId: clienteId ? Number(clienteId) : null,
      });
      setCrearAbierto(false);
      setAviso(`Tarea ${res.data.codigo} creada correctamente.`);
      invalidarConsultas('tareas', 'dashboard', 'documentos');
      setTimeout(() => setAviso(''), 5000);
    } catch (err) {
      setError(mensajeError(err));
    } finally {
      setCreando(false);
    }
  };

  const abrirEditar = (t) => {
    setEditando(t);
    setFormEdit({ tecnicoCabeceraId: String(t.tecnicoCabecera.id) });
    setError('');
  };

  const guardarEdicion = async (e) => {
    e.preventDefault();
    if (!formEdit?.tecnicoCabeceraId) return;
    setGuardando(true);
    setError('');
    try {
      await api.put(`/tareas/${editando.id}`, {
        tecnicoCabeceraId: Number(formEdit.tecnicoCabeceraId),
      });
      setEditando(null);
      setAviso(`Técnico de la tarea ${editando.codigo} actualizado.`);
      invalidarConsultas('tareas', 'dashboard', 'documentos');
      setTimeout(() => setAviso(''), 5000);
    } catch (err) {
      setError(mensajeError(err));
    } finally {
      setGuardando(false);
    }
  };

  const confirmarEliminar = async () => {
    setError('');
    try {
      await api.delete(`/tareas/${eliminando.id}`);
      setConfirmarAbierto(false);
      setEliminando(null);
      setAviso(`Tarea ${eliminando.codigo} eliminada.`);
      invalidarConsultas('tareas', 'dashboard', 'documentos');
      setTimeout(() => setAviso(''), 5000);
    } catch (err) {
      setError(mensajeError(err));
      setConfirmarAbierto(false);
    }
  };

  const actualizar = (campo) => (e) => setForm((f) => ({ ...f, [campo]: e.target.value }));

  const cambiarBusquedaCliente = (campo) => (e) => {
    const valor = e.target.value;
    const otroCampo = campo === 'direccion' ? 'nombreRecinto' : 'direccion';
    setForm((f) => ({ ...f, [campo]: valor, ...(clienteId ? { [otroCampo]: '' } : {}) }));
    setClienteId('');
    setCampoBusquedaCliente(campo);
    setSugerenciasAbiertas(true);
  };

  const elegirCliente = (c) => {
    setForm((f) => ({ ...f, direccion: c.direccion, nombreRecinto: c.nombreRecinto }));
    setClienteId(String(c.id));
    setSugerenciasAbiertas(false);
  };

  const textoBusqueda = normalizar(form[campoBusquedaCliente].trim());
  // Permite encontrar el cliente por dirección o por nombre del recinto.
  // Con el campo vacío muestra todos los clientes registrados.
  const sugerencias = textoBusqueda === ''
    ? clientes
    : clientes.filter((c) => normalizar(c[campoBusquedaCliente]).includes(textoBusqueda));
  const mostrarSugerencias =
    crearAbierto && sugerenciasAbiertas && clientes.length > 0 && sugerencias.length > 0;
  const sinCoincidencia =
    crearAbierto && sugerenciasAbiertas && textoBusqueda !== '' && clientes.length > 0 && sugerencias.length === 0;

  return (
    <div>
      <h1 className="titulo-pagina">Tareas</h1>
      <p className="subtitulo-pagina">
        Crea y administra las tareas asignadas a los técnicos.
      </p>

      <ErrorBanner mensaje={error || [consultaTareas.error, consultaTecnicos.error, consultaClientes.error]
        .filter(Boolean).map(mensajeError).join(' ')} />
      <OkBanner mensaje={aviso} />

      <div
        style={{
          marginBottom: 24,
          display: 'flex',
          justifyContent: 'center',
          gap: 12,
          flexWrap: 'wrap',
        }}
      >
        <button className="btn btn-primario" onClick={abrirCrear}>
          <Plus size={18} />
          Crear tarea
        </button>
      </div>

      {cargando ? (
        <Cargando mensaje="Cargando tareas…" />
      ) : tareas.length === 0 ? (
        <Vacio mensaje="Aún no hay tareas creadas." />
      ) : (
        <div className="lista-tareas">
          {tareas.map((t) => (
            <div key={t.id} className="tarjeta-tarea franja-tarea">
              <span className="codigo franja-tarea-id">{t.codigo}</span>
              <span className="franja-tarea-cliente">{t.nombreRecinto}</span>
              <span className="franja-tarea-direccion">{t.direccion}</span>
              <span className="franja-tarea-estado"><ChipEstado estado={t.estado} /></span>

              {t.estado === 'No iniciada' && (
                <div className="tarjeta-tarea-acciones franja-acciones">
                  <>
                    <button className="btn btn-chico btn-secundario" onClick={() => abrirEditar(t)}>
                      <Pencil size={15} />
                      Editar
                    </button>
                    <button
                      className="btn btn-chico btn-riesgo"
                      onClick={() => {
                        setEliminando(t);
                        setConfirmarAbierto(true);
                      }}
                    >
                      <Trash2 size={15} />
                      Eliminar
                    </button>
                  </>
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      {/* Modal crear tarea */}
      <Modal titulo="Crear tarea" abierto={crearAbierto} onCerrar={() => setCrearAbierto(false)}>
        <form onSubmit={crearTarea}>
          <div className="campo">
            <label>Tipo de tarea</label>
            <select value={form.tipo} onChange={actualizar('tipo')}>
              <option value="MANTENIMIENTO">Mantenimiento</option>
              <option value="REPARACION" disabled>
                Reparación (próximamente)
              </option>
              <option value="COTIZACION" disabled>
                Cotización (próximamente)
              </option>
            </select>
          </div>

          <div className="campo">
            <label>Dirección</label>
            <div className="campo-sugerencias">
              <input
                value={form.direccion}
                onChange={cambiarBusquedaCliente('direccion')}
                onFocus={() => {
                  setCampoBusquedaCliente('direccion');
                  setSugerenciasAbiertas(true);
                }}
                onBlur={() => setSugerenciasAbiertas(false)}
                placeholder="Ej: Av. Vicuña Mackena 3001. Ñuñoa."
                autoComplete="off"
              />
              {mostrarSugerencias && campoBusquedaCliente === 'direccion' && (
                <div className="sugerencias">
                  {sugerencias.map((c) => (
                    <button
                      key={c.id}
                      type="button"
                      className="sugerencia-item"
                      onMouseDown={(e) => {
                        e.preventDefault();
                        elegirCliente(c);
                      }}
                    >
                      <strong>{c.direccion}</strong>
                      <span>{c.nombreRecinto}</span>
                    </button>
                  ))}
                </div>
              )}
              {sinCoincidencia && campoBusquedaCliente === 'direccion' && (
                <small style={{ fontSize: 12, color: 'var(--rojo-error)', display: 'block', marginTop: 4 }}>
                  Ningún cliente coincide con la dirección escrita. La tarea se creará sin cliente asociado; revise las tildes o registre el cliente en la pantalla Clientes.
                </small>
              )}
            </div>
            <small style={{ fontSize: 12, color: 'var(--texto-gris)', display: 'block', marginTop: 4 }}>
              {clienteId && clientes.length > 0 ? (
                <span style={{ color: 'var(--verde-ok)' }}>
                  Cliente seleccionado:{' '}
                  {(() => {
                    const c = clientes.find((x) => String(x.id) === clienteId);
                    return c ? `${c.direccion} · ${c.nombreRecinto}` : '';
                  })()}
                  . Si cambias la dirección o el nombre, vuelve a elegir el cliente sugerido para mantener sus datos vinculados.
                </span>
              ) : clientes.length > 0 ? (
                'Busca por dirección o nombre del recinto y selecciona un resultado para completar ambos campos.'
              ) : (
                'No hay clientes registrados todavía. Puede escribir la dirección a mano.'
              )}
            </small>
          </div>

          <div className="campo">
            <label>Nombre del recinto</label>
            <div className="campo-sugerencias">
              <input
                value={form.nombreRecinto}
                onChange={cambiarBusquedaCliente('nombreRecinto')}
                onFocus={() => {
                  setCampoBusquedaCliente('nombreRecinto');
                  setSugerenciasAbiertas(true);
                }}
                onBlur={() => setSugerenciasAbiertas(false)}
                placeholder="Ej: Edificio Central"
                autoComplete="off"
              />
              {mostrarSugerencias && campoBusquedaCliente === 'nombreRecinto' && (
                <div className="sugerencias">
                  {sugerencias.map((c) => (
                    <button
                      key={c.id}
                      type="button"
                      className="sugerencia-item"
                      onMouseDown={(e) => {
                        e.preventDefault();
                        elegirCliente(c);
                      }}
                    >
                      <strong>{c.nombreRecinto}</strong>
                      <span>{c.direccion}</span>
                    </button>
                  ))}
                </div>
              )}
              {sinCoincidencia && campoBusquedaCliente === 'nombreRecinto' && (
                <small style={{ fontSize: 12, color: 'var(--rojo-error)', display: 'block', marginTop: 4 }}>
                  Ningún cliente coincide con el nombre escrito. La tarea se creará sin cliente asociado; revise el nombre o registre el cliente en la pantalla Clientes.
                </small>
              )}
            </div>
          </div>

          <div className="campo">
            <label>Descripción de la tarea</label>
            <textarea
              value={form.descripcion}
              onChange={actualizar('descripcion')}
              placeholder="Describa el detalle de la tarea a realizar"
            />
          </div>

          <div className="campo">
            <label>Técnico de cabecera</label>
            <select value={form.tecnicoCabeceraId} onChange={actualizar('tecnicoCabeceraId')}>
              <option value="">Seleccione un técnico</option>
              {tecnicos.map((t) => (
                <option key={t.id} value={t.id}>
                  {t.nombre} {t.apellido}
                </option>
              ))}
            </select>
            {tecnicos.length === 0 && (
              <span style={{ fontSize: 12, color: 'var(--rojo-error)' }}>
                No hay técnicos registrados. Cree uno primero.
              </span>
            )}
          </div>

          <div className="modal-pie">
            <button
              type="button"
              className="btn btn-secundario"
              onClick={() => setCrearAbierto(false)}
            >
              Cancelar
            </button>
            <button type="submit" className="btn btn-primario" disabled={!formCompleto || creando}>
              <Wrench size={18} />
              Crear tarea
            </button>
          </div>
        </form>
      </Modal>

      {/* Modal editar tarea */}
      <Modal titulo="Editar tarea" abierto={!!editando} onCerrar={() => setEditando(null)}>
        {formEdit && (
          <form onSubmit={guardarEdicion}>
            <p style={{ color: 'var(--texto-gris)', marginTop: 0 }}>
              Solo se puede modificar el técnico de cabecera de la tarea{' '}
              <strong>{editando?.codigo}</strong>.
            </p>
            <div className="campo">
              <label>Técnico de cabecera</label>
              <select
                value={formEdit.tecnicoCabeceraId}
                onChange={(e) =>
                  setFormEdit((f) => ({ ...f, tecnicoCabeceraId: e.target.value }))
                }
              >
                <option value="">Seleccione un técnico</option>
                {tecnicos.map((t) => (
                  <option key={t.id} value={t.id}>
                    {t.nombre} {t.apellido}
                  </option>
                ))}
              </select>
            </div>
            <div className="modal-pie">
              <button
                type="button"
                className="btn btn-secundario"
                onClick={() => setEditando(null)}
              >
                Cancelar
              </button>
              <button
                type="submit"
                className="btn btn-primario"
                disabled={!formEdit.tecnicoCabeceraId || guardando}
              >
                Guardar cambios
              </button>
            </div>
          </form>
        )}
      </Modal>

      <Confirmar
        abierto={confirmarAbierto}
        titulo="Eliminar tarea"
        mensaje={`¿Seguro que deseas eliminar la tarea ${eliminando?.codigo}? Esta acción no se puede deshacer.`}
        confirmarTexto="Eliminar"
        onConfirmar={confirmarEliminar}
        onCancelar={() => setConfirmarAbierto(false)}
      />

    </div>
  );
}
