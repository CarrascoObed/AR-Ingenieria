import { useCallback, useEffect, useRef, useSyncExternalStore } from 'react';

const EMPTY = Object.freeze({ data: undefined, error: null, isFetching: false, updatedAt: 0 });
const entries = new Map();
const listeners = new Map();

function publicar(clave, entrada) {
  entries.set(clave, entrada);
  listeners.get(clave)?.forEach((listener) => listener());
}

function suscribir(clave, listener) {
  const grupo = listeners.get(clave) || new Set();
  grupo.add(listener);
  listeners.set(clave, grupo);
  return () => {
    grupo.delete(listener);
    if (!grupo.size) listeners.delete(clave);
  };
}

/** Conserva el último resultado entre rutas y lo actualiza sin ocultar datos visibles. */
export function useCachedQuery(clave, consulta, { staleTime = 30_000, enabled = true } = {}) {
  const consultaRef = useRef(consulta);
  consultaRef.current = consulta;

  const subscribe = useCallback((listener) => suscribir(clave, listener), [clave]);
  const getSnapshot = useCallback(() => entries.get(clave) || EMPTY, [clave]);
  const estado = useSyncExternalStore(subscribe, getSnapshot, getSnapshot);

  const refetch = useCallback(async (forzar = true) => {
    const actual = entries.get(clave) || EMPTY;
    if (actual.promise) return actual.promise;
    if (!forzar && actual.data !== undefined && Date.now() - actual.updatedAt < staleTime) {
      return actual.data;
    }

    const promesa = Promise.resolve()
      .then(() => consultaRef.current())
      .then((data) => {
        publicar(clave, { data, error: null, isFetching: false, updatedAt: Date.now() });
        return data;
      })
      .catch((error) => {
        publicar(clave, { ...actual, error, isFetching: false, promise: undefined });
        throw error;
      });

    publicar(clave, { ...actual, error: null, isFetching: true, promise: promesa });
    return promesa;
  }, [clave, staleTime]);

  useEffect(() => {
    if (!enabled) return undefined;
    refetch(false).catch(() => {});
    const actualizar = () => refetch(true).catch(() => {});
    const invalidar = (event) => {
      if (event.detail?.keys?.includes(clave)) actualizar();
    };
    window.addEventListener('aring:refresh-data', actualizar);
    window.addEventListener('aring:invalidate-data', invalidar);
    return () => {
      window.removeEventListener('aring:refresh-data', actualizar);
      window.removeEventListener('aring:invalidate-data', invalidar);
    };
  }, [clave, enabled, refetch]);

  return {
    data: estado.data,
    error: estado.error,
    isFetching: estado.isFetching,
    isLoading: estado.data === undefined && !estado.error,
    refetch,
  };
}

export function invalidarConsultas(...keys) {
  keys.forEach((clave) => {
    const entrada = entries.get(clave);
    if (entrada) publicar(clave, { ...entrada, updatedAt: 0 });
  });
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('aring:invalidate-data', { detail: { keys } }));
  }
}
