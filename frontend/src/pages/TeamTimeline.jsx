import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { fmt } from '../utils/format'
import {
  buildLanes, busyMinutes, dayRange, employeeStatus, endMinutes, formatMinutes, freeGaps, placeOverlapping, toMinutes,
} from './teamTimeline'

const STYLE = {
  COMPLETED: 'bg-emerald-500/10 text-emerald-800 border border-emerald-500/25',
  SCHEDULED: 'bg-brand-500/10 text-brand-800 border-2 border-brand-500',
  CANCELLED: 'bg-stone-100 text-apple-secondary border border-dashed border-stone-300 line-through',
}

// Píxeles por minuto: una hora mide 66 px en escritorio y 72 px en celular
const PX_DESKTOP = 1.1
const PX_MOBILE = 1.2

function useNowMinutes() {
  const [now, setNow] = useState(() => new Date())
  useEffect(() => {
    const id = setInterval(() => setNow(new Date()), 60_000)
    return () => clearInterval(id)
  }, [])
  return now.getHours() * 60 + now.getMinutes()
}

const initials = (name) => name.split(' ').map((p) => p[0]).slice(0, 2).join('').toUpperCase()

function Avatar({ name, small }) {
  return (
    <span className={`${small ? 'w-5 h-5 text-[9px]' : 'w-8 h-8 text-xs'} shrink-0 rounded-full bg-[#1C1917] text-[#F5EFE6] font-semibold flex items-center justify-center dark:bg-stone-200 dark:text-stone-900`}>
      {initials(name)}
    </span>
  )
}

// Horas de la izquierda y líneas de cada hora
function HourGrid({ start, end, px }) {
  const hours = []
  for (let m = start; m <= end; m += 60) hours.push(m)
  return hours.map((m) => (
    <span key={m} aria-hidden="true" className="absolute left-0 -translate-y-1/2 text-xs text-apple-secondary tabular-nums" style={{ top: (m - start) * px }}>
      {formatMinutes(m)}
    </span>
  ))
}

const hourLines = (px) => ({
  backgroundImage: `repeating-linear-gradient(180deg, var(--apple-border) 0 1px, transparent 1px ${60 * px}px)`,
})

function NowLine({ nowMin, start, px, left }) {
  return (
    <div aria-hidden="true" className="absolute right-0 h-0.5 bg-brand-500 z-10 pointer-events-none" style={{ top: (nowMin - start) * px, left }}>
      <span className="absolute -left-1 -top-1 w-2.5 h-2.5 rounded-full bg-brand-500" />
    </div>
  )
}

// Abono o saldo de una cita por venir
function paymentNote(a) {
  if (a.status !== 'SCHEDULED' || a.balance == null) return null
  return Number(a.balance) > 0 ? `Saldo ${fmt(a.balance)}` : 'Pagada'
}

// Una cita dentro de la cuadrícula. `col`/`cols` la ponen al lado de las que se cruzan.
function Block({ placed, start, px, label, showEmployee, employeeName, onOpen }) {
  const { appointment: a, start: s, end: e, col, cols } = placed
  const minutes = e - s
  const short = minutes <= 45
  const note = paymentNote(a)
  // En celular, con tres o más citas a la vez, cada bloque queda angosto: nombre corto y hora
  const narrow = showEmployee && cols >= 3
  const shortName = label.name.split(' ').length > 1 ? `${label.name.split(' ')[0]} ${label.name.split(' ')[1][0]}.` : label.name
  return (
    <button
      type="button"
      onClick={onOpen}
      title={`${formatMinutes(s)}–${formatMinutes(e)} · ${label.name} · ${label.services}`}
      className={`absolute flex flex-col justify-start rounded-lg ${narrow ? 'px-1.5' : 'px-2.5'} py-1.5 text-left overflow-hidden text-xs leading-tight hover:brightness-95 ${STYLE[a.status] || STYLE.SCHEDULED}`}
      style={{
        top: (s - start) * px + 2,
        height: Math.max(minutes * px - 4, 22),
        left: `calc(${(col / cols) * 100}% + 3px)`,
        width: `calc(${100 / cols}% - 6px)`,
      }}
    >
      {narrow ? (
        <>
          <span className="block w-full font-semibold truncate">{shortName}</span>
          {!short && <span className="block w-full truncate opacity-80">{formatMinutes(s)}</span>}
          {employeeName && minutes >= 60 && <span className="mt-1"><Avatar name={employeeName} small /></span>}
        </>
      ) : short ? (
        <span className="block w-full truncate"><b className="font-semibold">{label.name}</b> <span className="opacity-80">· {formatMinutes(s)}</span></span>
      ) : (
        <>
          <span className="block w-full font-semibold truncate">{label.name}</span>
          <span className="block w-full truncate opacity-80">{formatMinutes(s)} · {label.services || 'Cita'}</span>
          {showEmployee && employeeName && minutes >= 60 && (
            <span className="flex w-full items-center gap-1.5 mt-1 opacity-90"><Avatar name={employeeName} small /><span className="truncate">{employeeName}</span></span>
          )}
          {!showEmployee && note && minutes >= 60 && <span className="block mt-1 text-[11px] font-semibold truncate">{note}</span>}
        </>
      )}
    </button>
  )
}

function StatusPill({ status, nowVisible }) {
  if (!nowVisible) return null
  if (status.kind === 'busy') {
    return <span className="inline-flex items-center gap-1.5 rounded-full px-2 py-0.5 text-[11px] font-medium bg-brand-500/10 text-brand-700"><span className="w-1.5 h-1.5 rounded-full bg-brand-500" />Atendiendo</span>
  }
  return (
    <span className="inline-flex rounded-full px-2 py-0.5 text-[11px] font-medium bg-emerald-500/10 text-emerald-700">
      {status.until ? `Libre hasta ${formatMinutes(status.until)}` : 'Libre ahora'}
    </span>
  )
}

// Agenda del día. En escritorio y tableta: una columna por empleado con sus citas,
// sus huecos libres y la línea de la hora actual. En celular: una sola línea de
// tiempo con todas las citas, que se lee mejor en pantallas angostas.
export default function TeamTimeline({ appointments, employees, clientNames }) {
  const navigate = useNavigate()
  const nowMin = useNowMinutes()
  const { start, end } = dayRange(appointments)
  const span = end - start
  const lanes = buildLanes(appointments, employees)
  const nowVisible = nowMin >= start && nowMin <= end
  const name = (a) => clientNames[a.id] || a.clientName || `Cliente #${a.clientId}`
  const services = (a) => (a.services || []).map((s) => s.serviceName || s.name).filter(Boolean).join(', ')
  const label = (a) => ({ name: name(a), services: services(a) })
  const laneName = (a) => lanes.find((l) => l.id === (a.employeeId ?? 'none'))?.name
  const openCalendar = () => navigate('/calendar')
  // Los huecos libres se muestran desde ahora (redondeado al cuarto de hora) en adelante
  const gapsFrom = Math.max(start, Math.ceil(nowMin / 15) * 15)

  if (appointments.length === 0 && lanes.length === 0) {
    return (
      <div className="py-10 text-center">
        <p className="font-display text-xl">Un día en blanco.</p>
        <p className="text-sm text-apple-secondary mt-1 mb-4">No hay citas agendadas para hoy.</p>
        <button onClick={() => navigate('/calendar?nueva=1')} className="btn-primary text-sm">Agendar la primera</button>
      </div>
    )
  }

  const bodyH = span * PX_DESKTOP
  const mobileH = span * PX_MOBILE
  const allPlaced = placeOverlapping(appointments)
  const current = appointments.filter((a) => a.status !== 'CANCELLED' && toMinutes(a.startTime) <= nowMin && endMinutes(a) > nowMin)
  const next = appointments
    .filter((a) => a.status === 'SCHEDULED' && toMinutes(a.startTime) > nowMin)
    .sort((x, y) => toMinutes(x.startTime) - toMinutes(y.startTime))[0]

  return (
    <>
      {/* Escritorio y tableta: columnas por empleado */}
      <div className="hidden md:block overflow-x-auto" role="group" aria-label="Agenda del equipo">
        <div className="flex" style={{ minWidth: 56 + lanes.length * 170 }}>
          <div className="w-14 shrink-0" />
          {lanes.map((lane) => {
            const busy = busyMinutes(lane.items)
            return (
              <div key={lane.id} role="group" aria-label={`Estado de ${lane.name}`} className="flex-1 min-w-0 flex items-start gap-2.5 px-2.5 pb-3 border-l border-apple-border">
                <Avatar name={lane.name} />
                <div className="min-w-0">
                  <p className="text-sm font-semibold truncate">{lane.name}</p>
                  <p className="text-xs text-apple-secondary tabular-nums">
                    {lane.items.length === 0 ? 'Libre todo el día' : `${Math.round(busy / 6) / 10} h ocupada · ${Math.round((busy / span) * 100)}%`}
                  </p>
                  <div className="mt-1"><StatusPill status={employeeStatus(lane.items, nowMin)} nowVisible={nowVisible} /></div>
                </div>
              </div>
            )
          })}
        </div>
        <div className="relative flex border-b border-apple-border mb-3" style={{ minWidth: 56 + lanes.length * 170 }}>
          <div className="w-14 shrink-0 relative" style={{ height: bodyH }}>
            <HourGrid start={start} end={end} px={PX_DESKTOP} />
          </div>
          {lanes.map((lane) => (
            <div key={lane.id} role="group" aria-label={`Citas de ${lane.name}`} className="flex-1 min-w-0 relative border-l border-apple-border" style={{ height: bodyH, ...hourLines(PX_DESKTOP) }}>
              {lane.id !== 'none' && freeGaps(lane.items, gapsFrom, end).map((g) => (
                <Link
                  key={g.start}
                  to={`/calendar?nueva=1&hora=${formatMinutes(g.start)}&empleado=${lane.id}`}
                  className="absolute left-1.5 right-1.5 rounded-lg border border-dashed border-stone-300 flex items-center justify-center text-xs text-apple-secondary hover:border-brand-500 hover:text-brand-600"
                  style={{ top: (g.start - start) * PX_DESKTOP + 2, height: (g.end - g.start) * PX_DESKTOP - 4 }}
                  title="Agendar en este hueco"
                >
                  + Libre {formatMinutes(g.start)}–{formatMinutes(g.end)}
                </Link>
              ))}
              {placeOverlapping(lane.items).map((p) => (
                <Block key={p.appointment.id} placed={p} start={start} px={PX_DESKTOP} label={label(p.appointment)} onOpen={openCalendar} />
              ))}
            </div>
          ))}
          {nowVisible && (
            <>
              <NowLine nowMin={nowMin} start={start} px={PX_DESKTOP} left={52} />
              <span aria-hidden="true" className="absolute left-0 -translate-y-1/2 z-10 rounded-md bg-brand-500 text-white text-[11px] font-semibold px-1.5 py-0.5 tabular-nums" style={{ top: (nowMin - start) * PX_DESKTOP }}>
                {formatMinutes(nowMin)}
              </span>
            </>
          )}
        </div>
      </div>

      {/* Celular: línea de tiempo del día con todas las citas */}
      <div className="md:hidden">
        {nowVisible && (current.length > 0 || next) && (
          <div className="mb-4 grid gap-2">
            {current.map((a) => (
              <div key={a.id} className="rounded-xl border-2 border-brand-500 bg-brand-500/5 px-3.5 py-2.5">
                <p className="text-[11px] uppercase tracking-[0.14em] text-brand-600 font-semibold">Ahora · termina {formatMinutes(endMinutes(a))}</p>
                <p className="text-sm font-semibold truncate">{name(a)}</p>
                <p className="text-xs text-apple-secondary truncate">{services(a) || 'Cita'}{laneName(a) ? ` · con ${laneName(a)}` : ''}</p>
              </div>
            ))}
            {next && (
              <div className="rounded-xl border border-apple-border px-3.5 py-2.5">
                <p className="text-[11px] uppercase tracking-[0.14em] text-apple-secondary font-semibold">
                  Sigue · {formatMinutes(toMinutes(next.startTime))} · en {toMinutes(next.startTime) - nowMin < 60 ? `${toMinutes(next.startTime) - nowMin} min` : `${Math.floor((toMinutes(next.startTime) - nowMin) / 60)} h ${(toMinutes(next.startTime) - nowMin) % 60} min`}
                </p>
                <p className="text-sm font-semibold truncate">{name(next)}</p>
                <p className="text-xs text-apple-secondary truncate">{services(next) || 'Cita'}{laneName(next) ? ` · con ${laneName(next)}` : ''}</p>
              </div>
            )}
          </div>
        )}
        {appointments.length === 0 ? (
          <p className="py-6 text-sm text-apple-secondary text-center">No hay citas para hoy.</p>
        ) : (
          <div className="relative" style={{ height: mobileH + 8 }} aria-label="Citas de hoy por hora">
            <div className="absolute inset-y-0 left-0 w-12"><HourGrid start={start} end={end} px={PX_MOBILE} /></div>
            <div className="absolute top-0 left-12 right-0" style={{ height: mobileH, ...hourLines(PX_MOBILE) }}>
              {allPlaced.map((p) => (
                <Block
                  key={p.appointment.id}
                  placed={p}
                  start={start}
                  px={PX_MOBILE}
                  label={label(p.appointment)}
                  showEmployee
                  employeeName={laneName(p.appointment)}
                  onOpen={openCalendar}
                />
              ))}
            </div>
            {nowVisible && <NowLine nowMin={nowMin} start={start} px={PX_MOBILE} left={44} />}
          </div>
        )}
      </div>
    </>
  )
}
