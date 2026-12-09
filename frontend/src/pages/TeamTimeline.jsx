import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { fmt } from '../utils/format'
import { buildLanes, dayRange, toMinutes } from './teamTimeline'

const STYLE = {
  COMPLETED: 'bg-emerald-500/10 text-emerald-800 border border-emerald-500/25',
  SCHEDULED: 'bg-brand-500/10 text-brand-800 border-2 border-brand-500',
  CANCELLED: 'bg-stone-100 text-apple-secondary border border-dashed border-stone-300 line-through',
}

function useNowMinutes() {
  const [now, setNow] = useState(() => new Date())
  useEffect(() => {
    const id = setInterval(() => setNow(new Date()), 60_000)
    return () => clearInterval(id)
  }, [])
  return now.getHours() * 60 + now.getMinutes()
}

const initials = (name) => name.split(' ').map((p) => p[0]).slice(0, 2).join('').toUpperCase()

// Agenda del día por empleado en una línea de tiempo. En celular se muestra como
// lista ordenada por hora, que se lee mejor en pantallas angostas.
export default function TeamTimeline({ appointments, employees, clientNames }) {
  const navigate = useNavigate()
  const nowMin = useNowMinutes()
  const { start, end } = dayRange(appointments)
  const span = end - start
  const hours = []
  for (let m = start; m < end; m += 60) hours.push(m / 60)
  const lanes = buildLanes(appointments, employees)
  const pct = (m) => `${((m - start) / span) * 100}%`
  const nowVisible = nowMin >= start && nowMin <= end
  const name = (a) => clientNames[a.id] || a.clientName || `Cliente #${a.clientId}`
  const services = (a) => (a.services || []).map((s) => s.serviceName || s.name).filter(Boolean).join(', ')
  const sorted = [...appointments].sort((x, y) => (toMinutes(x.startTime) ?? 0) - (toMinutes(y.startTime) ?? 0))

  if (appointments.length === 0 && lanes.length === 0) {
    return (
      <div className="py-10 text-center">
        <p className="font-display text-xl">Un día en blanco.</p>
        <p className="text-sm text-apple-secondary mt-1 mb-4">No hay citas agendadas para hoy.</p>
        <button onClick={() => navigate('/calendar')} className="btn-primary text-sm">Agendar la primera</button>
      </div>
    )
  }

  return (
    <>
      {/* Escritorio y tableta: línea de tiempo por empleado */}
      <div className="hidden md:block" role="table" aria-label="Agenda del equipo">
        <div className="grid grid-cols-[140px_1fr]">
          <div />
          <div className="relative h-6 border-b border-apple-border" aria-hidden="true">
            {hours.map((h) => (
              <span key={h} className="absolute text-xs text-apple-secondary tabular-nums -translate-x-1/2 first:translate-x-0" style={{ left: pct(h * 60) }}>
                {h}
              </span>
            ))}
          </div>
        </div>
        {lanes.map((lane) => (
          <div key={lane.id} role="row" className="grid grid-cols-[140px_1fr] items-center border-b border-apple-border last:border-0">
            <div role="rowheader" className="flex items-center gap-2.5 py-3 pr-3 min-w-0">
              <span className="w-8 h-8 shrink-0 rounded-full bg-[#1C1917] text-[#F5EFE6] text-xs font-semibold flex items-center justify-center dark:bg-stone-200 dark:text-stone-900">
                {initials(lane.name)}
              </span>
              <span className="text-sm font-medium truncate">{lane.name}</span>
            </div>
            <div className="relative h-[4.5rem]" style={{ backgroundImage: `repeating-linear-gradient(90deg, var(--apple-border) 0 1px, transparent 1px ${100 / (span / 60)}%)` }}>
              {lane.items.length === 0 && (
                <span className="absolute inset-y-3 left-0 right-0 flex items-center px-3 text-xs text-apple-secondary rounded-lg border border-dashed border-apple-border">
                  Libre todo el día
                </span>
              )}
              {lane.items.map((a) => {
                const s = toMinutes(a.startTime)
                const e = toMinutes(a.endTime) ?? s + (a.totalDurationMinutes || 30)
                return (
                  <button
                    key={a.id}
                    type="button"
                    role="cell"
                    onClick={() => navigate('/calendar')}
                    title={`${a.startTime?.slice(0, 5)} · ${name(a)} · ${services(a)}`}
                    className={`absolute top-2 bottom-2 rounded-lg px-2.5 text-left overflow-hidden text-xs leading-tight hover:brightness-95 ${STYLE[a.status] || STYLE.SCHEDULED}`}
                    style={{ left: pct(s), width: `max(calc(${pct(e)} - ${pct(s)}), 6rem)` }}
                  >
                    <span className="block font-semibold truncate">{name(a)}</span>
                    <span className="block truncate opacity-80">{a.startTime?.slice(0, 5)} · {services(a) || 'Cita'}</span>
                  </button>
                )
              })}
              {nowVisible && (
                <span aria-hidden="true" className="absolute -top-px -bottom-px w-0.5 bg-brand-500 pointer-events-none" style={{ left: pct(nowMin) }} />
              )}
            </div>
          </div>
        ))}
      </div>

      {/* Celular: lista por hora */}
      <ol className="md:hidden">
        {sorted.map((a) => {
          const upcoming = a.status === 'SCHEDULED'
          return (
            <li key={a.id}>
              <button
                type="button"
                onClick={() => navigate('/calendar')}
                className={`w-full grid grid-cols-[52px_1fr_auto] gap-3 py-3 text-left border-t ${upcoming ? 'border-brand-500' : 'border-apple-border'}`}
              >
                <span className={`text-sm tabular-nums ${upcoming ? 'text-brand-600 font-semibold' : 'text-apple-secondary'}`}>{a.startTime?.slice(0, 5)}</span>
                <span className="min-w-0">
                  <span className={`block text-sm font-semibold truncate ${a.status === 'CANCELLED' ? 'line-through text-apple-secondary' : ''}`}>{name(a)}</span>
                  <span className="block text-xs text-apple-secondary truncate">
                    {services(a) || 'Cita'}{a.employeeId && lanes.find((l) => l.id === a.employeeId) ? ` · con ${lanes.find((l) => l.id === a.employeeId).name}` : ''}
                  </span>
                </span>
                <span className="text-sm tabular-nums">{fmt(a.totalPrice)}</span>
              </button>
            </li>
          )
        })}
        {sorted.length === 0 && <li className="py-6 text-sm text-apple-secondary text-center">No hay citas para hoy.</li>}
      </ol>
    </>
  )
}
