import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { format } from 'date-fns'
import { es } from 'date-fns/locale'
import { Star } from 'lucide-react'
import { reportService } from '../services/reportService'

const PERIODS = [
  { days: 30, label: 'Últimos 30 días' },
  { days: 90, label: 'Últimos 3 meses' },
  { days: 365, label: 'Último año' },
]

function Stars({ value }) {
  return (
    <span className="text-amber-500" aria-label={`${value} de 5`}>
      {'★'.repeat(Math.round(value))}<span className="text-gray-300 dark:text-gray-600">{'★'.repeat(5 - Math.round(value))}</span>
    </span>
  )
}

/** Calificaciones que los clientes dejan por WhatsApp después de su cita. */
export default function RatingsCard() {
  const [days, setDays] = useState(30)
  const ratings = useQuery({
    queryKey: ['ratings', days],
    queryFn: () => reportService.getRatings(days),
    retry: false,
  })
  if (ratings.isError) return null
  const r = ratings.data?.data

  return (
    <section aria-label="Calificaciones de clientes" className="mt-6 bg-[var(--apple-card)] border border-apple-border p-6 rounded-2xl">
      <div className="flex flex-wrap items-center justify-between gap-3 mb-4">
        <h2 className="text-lg font-semibold flex items-center gap-2">
          <Star className="w-5 h-5 text-amber-500" />Calificaciones de clientes
        </h2>
        <select aria-label="Periodo de calificaciones" value={days} onChange={(e) => setDays(Number(e.target.value))} className="input-field max-w-[200px]">
          {PERIODS.map((p) => <option key={p.days} value={p.days}>{p.label}</option>)}
        </select>
      </div>

      {!r || r.count === 0 ? (
        <p className="text-sm text-apple-secondary">
          Aún no hay calificaciones. Cuando completas una cita, el bot de WhatsApp le pide al cliente una nota del 1 al 5.
        </p>
      ) : (
        <div className="grid gap-6 md:grid-cols-2">
          <div>
            <p className="font-display text-4xl tabular-nums">{r.average.toFixed(1)} <span className="text-base"><Stars value={r.average} /></span></p>
            <p className="text-xs text-apple-secondary mb-3">{r.count} {r.count === 1 ? 'calificación' : 'calificaciones'}</p>
            <ul className="divide-y divide-[var(--apple-border)] text-sm">
              {r.byEmployee.map((e) => (
                <li key={e.employeeId ?? 'none'} className="flex items-center justify-between py-2">
                  <span>{e.employeeName}</span>
                  <span className="tabular-nums"><Stars value={e.average} /> {e.average.toFixed(1)} <span className="text-apple-secondary">({e.count})</span></span>
                </li>
              ))}
            </ul>
          </div>
          <div>
            <h3 className="text-sm font-medium mb-2">Últimas opiniones</h3>
            <ul className="space-y-2 text-sm">
              {r.recent.map((x, i) => (
                <li key={i} className="rounded-xl border border-apple-border px-3 py-2">
                  <p><Stars value={x.score} /> <span className="text-apple-secondary text-xs">{x.employeeName ? `${x.employeeName} · ` : ''}{format(new Date(x.createdAt), "d 'de' MMM", { locale: es })}</span></p>
                  {x.comment && <p className="mt-1">“{x.comment}”</p>}
                </li>
              ))}
            </ul>
          </div>
        </div>
      )}
    </section>
  )
}
