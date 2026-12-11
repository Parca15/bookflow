import { useState, useEffect } from 'react'
import { CalendarClock } from 'lucide-react'
import Modal from '../components/Modal'
import { addMinutes } from './calendarHelpers'
import { employeeOffers, rescheduleChanged } from './appointmentForm'

// Cambiar la fecha, la hora o el empleado de una cita agendada.
export default function RescheduleModal({ isOpen, onClose, appointment, clientLabel, employees, onSave, saving }) {
  const [form, setForm] = useState({ appointmentDate: '', startTime: '', employeeId: '' })

  useEffect(() => {
    if (isOpen && appointment) {
      setForm({
        appointmentDate: appointment.appointmentDate,
        startTime: (appointment.startTime || '').slice(0, 5),
        employeeId: String(appointment.employeeId ?? ''),
      })
    }
  }, [isOpen, appointment])

  if (!isOpen || !appointment) return null

  const serviceIds = (appointment.services || []).map((s) => s.catalogId)
  const minutes = appointment.totalDurationMinutes
    || (appointment.services || []).reduce((acc, s) => acc + (s.durationMinutes || 0), 0)
  // Solo empleados que hacen los servicios de la cita (y siempre el actual).
  const visibleEmployees = employees.filter((e) =>
    String(e.id) === String(appointment.employeeId) || employeeOffers(e, serviceIds)
  )
  const changed = rescheduleChanged(appointment, form)

  const submit = (e) => {
    e.preventDefault()
    if (changed) onSave(form)
  }

  return (
    <Modal isOpen={isOpen} onClose={onClose} title="Cambiar fecha u hora" maxWidth="max-w-md" closeLabel="Cerrar">
      <form onSubmit={submit} className="space-y-4">
        <p className="text-sm text-apple-secondary">
          Cita de <strong className="text-apple-text">{clientLabel}</strong>. Los servicios, pagos y cupón se mantienen.
        </p>
        <div className="grid grid-cols-2 gap-2">
          <div>
            <label className="label" htmlFor="rs-date">Fecha</label>
            <input id="rs-date" type="date" className="input-field" required
              value={form.appointmentDate}
              onChange={(e) => setForm({ ...form, appointmentDate: e.target.value })}
              style={{ minHeight: '48px' }} />
          </div>
          <div>
            <label className="label" htmlFor="rs-start">Hora</label>
            <input id="rs-start" type="time" className="input-field" required
              value={form.startTime}
              onChange={(e) => setForm({ ...form, startTime: e.target.value })}
              style={{ minHeight: '48px' }} />
          </div>
        </div>
        {minutes > 0 && form.startTime && (
          <p className="text-sm text-apple-secondary -mt-2">Termina a las {addMinutes(form.startTime, minutes)}</p>
        )}
        <div>
          <label className="label" htmlFor="rs-employee">Empleado</label>
          <select id="rs-employee" className="input-field"
            value={form.employeeId}
            onChange={(e) => setForm({ ...form, employeeId: e.target.value })}
            style={{ minHeight: '48px' }}>
            {visibleEmployees.map((e) => (
              <option key={e.id} value={e.id}>{e.name}{e.position ? ` — ${e.position}` : ''}</option>
            ))}
          </select>
        </div>
        <button type="submit" disabled={saving || !changed}
          className="btn-primary w-full justify-center py-3 disabled:opacity-50 disabled:cursor-not-allowed">
          <CalendarClock className="w-5 h-5" />{saving ? 'Guardando...' : 'Guardar cambio'}
        </button>
      </form>
    </Modal>
  )
}
