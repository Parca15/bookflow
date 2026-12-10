import { useState, useEffect } from 'react'
import { format } from 'date-fns'
import { es } from 'date-fns/locale'
import { Plus, CheckSquare, Square, Search } from 'lucide-react'
import Modal from '../components/Modal'
import { fmt, addMinutes, clientName, methodLabels } from './calendarHelpers'
import { serviceDeposit, effectiveDeposit, employeeOffers } from './appointmentForm'
import { matchesSearch, formatNumberWithDots, parseFormattedNumber } from '../utils/format'

// A partir de cuántos elementos mostramos un buscador encima de la lista
const SEARCH_THRESHOLD = 6

// Qué le falta al formulario para poder crear la cita (para explicar el botón deshabilitado)
export function missingFields(form) {
  const missing = []
  if (!form.clientId) missing.push('cliente')
  if (!form.employeeId) missing.push('empleado')
  if (form.serviceIds.length === 0) missing.push('al menos un servicio')
  return missing
}

function joinSpanish(items) {
  if (items.length <= 1) return items.join('')
  return `${items.slice(0, -1).join(', ')} y ${items[items.length - 1]}`
}

export default function CreateAppointmentModal({
  isOpen, onClose, createForm, setCreateForm, clients, employees, catalog,
  selectedServices, totalPrice, totalMinutes, requiredDeposit = 0, onSave, saving, onToggleService
}) {
  const [clientQuery, setClientQuery] = useState('')
  const [serviceQuery, setServiceQuery] = useState('')

  // Al abrir de nuevo el formulario, limpiar las búsquedas anteriores
  useEffect(() => {
    if (isOpen) { setClientQuery(''); setServiceQuery('') }
  }, [isOpen])

  if (!isOpen) return null

  const dateLabel = createForm.appointmentDate
    ? format(new Date(createForm.appointmentDate + 'T12:00:00'), "d 'de' MMMM", { locale: es })
    : ''

  // La opción ya elegida se mantiene visible aunque no coincida con la búsqueda
  const visibleClients = clients.filter((c) =>
    String(c.id) === String(createForm.clientId) ||
    matchesSearch(clientQuery, clientName(c), c.documentNumber, c.phone)
  )
  const visibleCatalog = catalog.filter((c) =>
    createForm.serviceIds.includes(c.id) || matchesSearch(serviceQuery, c.name)
  )
  const missing = missingFields(createForm)

  // Solo se ofrecen los empleados que hacen los servicios elegidos. El ya elegido
  // se mantiene en la lista (marcado) para que no desaparezca sin explicación.
  const selectedEmployee = employees.find((e) => String(e.id) === String(createForm.employeeId))
  const employeeMismatch = selectedEmployee && !employeeOffers(selectedEmployee, createForm.serviceIds)
  const visibleEmployees = employees.filter((e) =>
    e === selectedEmployee || employeeOffers(e, createForm.serviceIds)
  )

  return (
    <Modal isOpen={isOpen} onClose={onClose} title={`Nueva cita — ${dateLabel}`} maxWidth="max-w-lg" closeLabel="Cerrar">
        <form onSubmit={onSave} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div className={clients.length > SEARCH_THRESHOLD ? 'sm:col-span-2' : ''}>
              <label className="label" htmlFor="apt-client">Cliente</label>
              {clients.length > SEARCH_THRESHOLD && (
                <div className="relative mb-2">
                  <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-apple-secondary" />
                  <input
                    type="search"
                    className="input-field pl-9"
                    placeholder="Buscar por nombre, documento o teléfono"
                    aria-label="Buscar cliente"
                    value={clientQuery}
                    onChange={(e) => {
                      const q = e.target.value
                      setClientQuery(q)
                      // Si la búsqueda deja un único cliente, lo seleccionamos de una vez
                      const matches = clients.filter((c) => matchesSearch(q, clientName(c), c.documentNumber, c.phone))
                      if (q && matches.length === 1) setCreateForm({ ...createForm, clientId: String(matches[0].id) })
                    }}
                  />
                </div>
              )}
              <select id="apt-client"
                className="input-field"
                value={createForm.clientId}
                onChange={(e) => setCreateForm({ ...createForm, clientId: e.target.value })}
                style={{ minHeight: '48px' }}
              >
                <option value="">Seleccionar...</option>
                {visibleClients.map((c) => (
                  <option key={c.id} value={c.id}>{clientName(c)}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="label" htmlFor="apt-employee">Empleado</label>
              <select id="apt-employee"
                className="input-field"
                value={createForm.employeeId}
                onChange={(e) => setCreateForm({ ...createForm, employeeId: e.target.value })}
                style={{ minHeight: '48px' }}
              >
                <option value="">Seleccionar...</option>
                {visibleEmployees.map((e) => (
                  <option key={e.id} value={e.id}>
                    {e.name} — {e.position}{e === selectedEmployee && employeeMismatch ? ' (no hace estos servicios)' : ''}
                  </option>
                ))}
              </select>
              {employeeMismatch && (
                <p className="text-sm text-red-600 mt-1" role="alert">
                  {selectedEmployee.name} no hace todos los servicios elegidos. Elige a otro empleado.
                </p>
              )}
              {createForm.serviceIds.length > 0 && visibleEmployees.length === 0 && (
                <p className="text-sm text-apple-secondary mt-1">
                  Ningún empleado hace todos estos servicios juntos.
                </p>
              )}
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
            <div>
              <label className="label" htmlFor="apt-date">Fecha</label>
              <input id="apt-date"
                type="date"
                className="input-field"
                value={createForm.appointmentDate}
                onChange={(e) => setCreateForm({ ...createForm, appointmentDate: e.target.value })}
                required
                style={{ minHeight: '48px' }}
              />
            </div>
            <div>
              <label className="label" htmlFor="apt-start">Inicio</label>
              <input id="apt-start"
                type="time"
                className="input-field"
                value={createForm.startTime}
                onChange={(e) => setCreateForm({ ...createForm, startTime: e.target.value })}
                required
                style={{ minHeight: '48px' }}
              />
            </div>
          </div>

          <div>
            <label className="label" htmlFor="apt-end">Fin (estimado)</label>
            <input id="apt-end"
              type="time"
              className="input-field"
              value={totalMinutes > 0 ? addMinutes(createForm.startTime, totalMinutes) : createForm.startTime}
              readOnly
              style={{ minHeight: '48px', backgroundColor: 'var(--apple-surface)', cursor: 'default' }}
            />
          </div>

          <div>
            <label className="label" id="apt-services-label">Servicios</label>
            {catalog.length > SEARCH_THRESHOLD && (
              <div className="relative mb-2">
                <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-apple-secondary" />
                <input
                  type="search"
                  className="input-field pl-9"
                  placeholder="Buscar servicio"
                  aria-label="Buscar servicio"
                  value={serviceQuery}
                  onChange={(e) => setServiceQuery(e.target.value)}
                />
              </div>
            )}
            <div role="group" aria-labelledby="apt-services-label" className="grid grid-cols-1 gap-2 max-h-56 overflow-y-auto border border-apple-border rounded-xl p-3">
              {visibleCatalog.map((c) => (
                <button
                  key={c.id}
                  type="button"
                  aria-pressed={createForm.serviceIds.includes(c.id)}
                  onClick={() => onToggleService(c.id)}
                  className={`flex items-center gap-2 px-3 py-2.5 rounded-lg text-sm text-left transition-colors ${
                    createForm.serviceIds.includes(c.id)
                      ? 'bg-brand-500/20 text-brand-600'
                      : 'bg-apple-hover text-apple-secondary hover:bg-stone-100'
                  }`}
                >
                  {createForm.serviceIds.includes(c.id) ? <CheckSquare className="w-4 h-4 shrink-0" /> : <Square className="w-4 h-4 shrink-0" />}
                  <span className="truncate">{c.name}</span>
                  <span className="text-apple-secondary shrink-0">{c.durationMinutes}min</span>
                  {serviceDeposit(c) > 0 && (
                    <span className="shrink-0 px-1.5 py-0.5 rounded text-xs bg-amber-500/15 text-amber-700" title="Este servicio exige abono para agendar">
                      Abono {fmt(serviceDeposit(c))}
                    </span>
                  )}
                  <span className="ml-auto font-medium shrink-0">{fmt(c.price)}</span>
                </button>
              ))}
              {catalog.length === 0 && (
                <p className="text-sm text-apple-secondary text-center py-2">No hay servicios en el catálogo</p>
              )}
              {catalog.length > 0 && visibleCatalog.length === 0 && (
                <p className="text-sm text-apple-secondary text-center py-2">Ningún servicio coincide con “{serviceQuery}”</p>
              )}
            </div>
          </div>

          {requiredDeposit > 0 && (
            <fieldset className="border border-amber-500/40 bg-amber-500/5 rounded-xl p-3 space-y-3">
              <legend className="px-1 text-sm font-medium text-amber-700">Abono obligatorio</legend>
              <p className="text-sm text-apple-secondary -mt-1">
                Estos servicios exigen un abono de <strong className="text-apple-text">{fmt(requiredDeposit)}</strong> para agendar. Se registra en la caja abierta.
              </p>
              <div>
                <label className="label" htmlFor="apt-deposit">Valor del abono (COP)</label>
                <input id="apt-deposit"
                  type="text"
                  inputMode="numeric"
                  className="input-field"
                  value={formatNumberWithDots(String(Math.round(effectiveDeposit(createForm, requiredDeposit))))}
                  onChange={(e) => setCreateForm({ ...createForm, depositAmount: parseFormattedNumber(e.target.value) || '0' })}
                  style={{ minHeight: '48px' }}
                />
              </div>
              <div>
                <span className="label" id="apt-deposit-method-label">Método de pago</span>
                <div role="radiogroup" aria-labelledby="apt-deposit-method-label" className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                  {Object.entries(methodLabels).map(([key, label]) => (
                    <button
                      key={key}
                      type="button"
                      role="radio"
                      aria-checked={createForm.depositMethod === key}
                      onClick={() => setCreateForm({ ...createForm, depositMethod: key })}
                      className={`px-3 py-2 rounded-lg text-sm font-medium transition-colors ${
                        createForm.depositMethod === key
                          ? 'bg-brand-500/20 text-brand-600'
                          : 'bg-apple-hover text-apple-secondary hover:bg-stone-100'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>
            </fieldset>
          )}

          <div>
            <label className="label" htmlFor="apt-notes">Notas (opcional)</label>
            <input id="apt-notes"
              type="text"
              className="input-field"
              value={createForm.notes}
              onChange={(e) => setCreateForm({ ...createForm, notes: e.target.value })}
              style={{ minHeight: '48px' }}
              placeholder="Ej: cliente alérgico a ciertos productos"
            />
          </div>

          <div className="bg-stone-100/60 rounded-xl p-3 flex items-center justify-between">
            <div>
              <p className="text-sm text-apple-secondary">Duración: {totalMinutes} min · Fin: {totalMinutes > 0 ? addMinutes(createForm.startTime, totalMinutes) : '—'}</p>
              <p className="text-sm text-apple-text">{selectedServices.map((s) => s.name).join(' + ') || 'Sin servicios'}</p>
            </div>
            <div className="text-right">
              <p className="text-sm text-apple-secondary">Total</p>
              <p className="text-lg font-bold text-emerald-600">{fmt(totalPrice)}</p>
              {requiredDeposit > 0 && (
                <p className="text-sm text-amber-700">Abono {fmt(effectiveDeposit(createForm, requiredDeposit))}</p>
              )}
            </div>
          </div>

          <button
            type="submit"
            disabled={saving || employeeMismatch || !createForm.clientId || !createForm.employeeId || createForm.serviceIds.length === 0}
            className="btn-primary w-full justify-center py-3 rounded-xl text-base font-medium transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
          >
            {saving ? 'Creando...' : 'Crear cita'}
            <Plus className="w-5 h-5 ml-2" />
          </button>
          {missing.length > 0 && !saving && (
            <p className="text-sm text-apple-secondary text-center -mt-2" role="status">
              Falta elegir {joinSpanish(missing)}
            </p>
          )}
        </form>
    </Modal>
  )
}
