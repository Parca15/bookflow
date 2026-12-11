import { useMemo } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { clientService } from './clientService'
import { employeeService } from './employeeService'
import { catalogService } from './catalogService'
import { companyService } from './companyService'
import { cashService } from './cashService'

// Datos que casi no cambian y que varias pantallas piden al abrirse (clientes,
// empleados, servicios, datos de la empresa). Antes cada pantalla los volvía a
// pedir al servidor cada vez que se entraba; ahora se guardan unos minutos en la
// caché de React Query y se comparten entre pantallas.
const REFERENCE_STALE_MS = 5 * 60_000
// La caja abierta cambia más seguido (abrir/cerrar caja): caché corta, solo para
// no pedirla dos veces al mismo tiempo (menú + pantalla) en cada navegación.
const CASH_STALE_MS = 15_000

export const referenceKey = (kind, companyId) => ['ref', kind, companyId]

// Consulta de la caja abierta, compartida por el menú (useQuery) y las pantallas
// (fetchQuery). Guarda { ok: true, data } o, sin caja abierta (404), { ok: false, error }.
export const cashOpenQuery = (companyId) => ({
  queryKey: referenceKey('cashOpen', companyId),
  queryFn: () => cashService.getOpen(companyId).then(
    (r) => ({ ok: true, data: r.data }),
    (error) => {
      if (error?.response?.status === 404) return { ok: false, error }
      throw error
    },
  ),
  staleTime: CASH_STALE_MS,
  retry: false,
})

// Devuelve lo mismo que el servicio de axios ({ data }) para no cambiar a quien lo usa.
function cached(queryClient, key, request, staleTime) {
  return queryClient
    .fetchQuery({ queryKey: key, queryFn: () => request().then((r) => r.data), staleTime, retry: false })
    .then((data) => ({ data }))
}

export function useCachedServices() {
  const queryClient = useQueryClient()

  return useMemo(() => ({
    clients: (companyId) =>
      cached(queryClient, referenceKey('clients', companyId), () => clientService.getAll(companyId), REFERENCE_STALE_MS),
    employees: (companyId) =>
      cached(queryClient, referenceKey('employees', companyId), () => employeeService.getAll(companyId), REFERENCE_STALE_MS),
    catalog: (companyId) =>
      cached(queryClient, referenceKey('catalog', companyId), () => catalogService.getAll(companyId), REFERENCE_STALE_MS),
    company: (companyId) =>
      cached(queryClient, referenceKey('company', companyId), () => companyService.getById(companyId), REFERENCE_STALE_MS),

    // Sin caja abierta el servidor responde 404: también se guarda, y se vuelve a
    // lanzar el mismo error para que cada pantalla lo maneje como antes.
    // Con { fresh: true } se pregunta siempre al servidor (por ejemplo, antes de
    // cerrar sesión), sin usar lo guardado.
    cashOpen: (companyId, { fresh = false } = {}) =>
      queryClient
        .fetchQuery({ ...cashOpenQuery(companyId), ...(fresh ? { staleTime: 0 } : {}) })
        .then((result) => {
          if (!result.ok) throw result.error
          return { data: result.data }
        }),

    // Llamar después de crear, editar o borrar, para que las demás pantallas vean el cambio.
    invalidate: (kind, companyId) =>
      queryClient.invalidateQueries({ queryKey: referenceKey(kind, companyId) }),
  }), [queryClient])
}
