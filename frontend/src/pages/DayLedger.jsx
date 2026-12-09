import { fmt } from '../utils/format'

const METHODS = [
  { key: 'cashPayments', label: 'Efectivo', color: 'bg-emerald-500' },
  { key: 'transferPayments', label: 'Transferencia', color: 'bg-brand-500' },
  { key: 'cardPayments', label: 'Tarjeta', color: 'bg-blue-500' },
  { key: 'otherPayments', label: 'Otro', color: 'bg-stone-400' },
]

function Label({ children }) {
  return <p className="text-[11px] font-medium uppercase tracking-[0.14em] text-apple-secondary mb-3">{children}</p>
}

// Cuentas del día en tres bloques: cuánto queda (neto), cómo pagaron los clientes
// y cuánto se ha cobrado de lo agendado hoy.
export default function DayLedger({ day, pending }) {
  const income = Number(day?.todayPayments) || 0
  const expenses = Number(day?.totalExpenses) || 0
  const net = Number(day?.todayNetResult ?? income - expenses) || 0
  const methods = METHODS
    .map((m) => ({ ...m, value: Number(day?.[m.key]) || 0 }))
    .filter((m) => m.value > 0)
  const paidTotal = methods.reduce((s, m) => s + m.value, 0)
  const expected = income + (pending || 0)
  const collectedPct = expected > 0 ? Math.round((income / expected) * 100) : 0

  if (income === 0 && expenses === 0 && !pending) {
    return (
      <p className="font-display text-lg text-apple-secondary py-6 border-y border-apple-border">
        Todavía no hay pagos ni gastos hoy. Aquí verás el dinero del día a medida que cobres.
      </p>
    )
  }

  return (
    <div className="grid grid-cols-1 md:grid-cols-3 border-y border-apple-border">
      {/* Neto */}
      <div className="py-5 md:pr-8">
        <Label>Te quedan hoy</Label>
        <p className={`font-display text-5xl tracking-tight tabular-nums ${net < 0 ? 'text-red-600' : ''}`}>{fmt(net)}</p>
        <dl className="mt-4 space-y-1 text-sm tabular-nums">
          <div className="flex justify-between"><dt className="text-apple-secondary">Ingresos</dt><dd>{fmt(income)}</dd></div>
          <div className="flex justify-between"><dt className="text-apple-secondary">Gastos</dt><dd className="text-red-600">{expenses ? `−${fmt(expenses)}` : fmt(0)}</dd></div>
        </dl>
      </div>

      {/* Métodos de pago */}
      <div className="py-5 md:px-8 border-t md:border-t-0 md:border-l border-apple-border">
        <Label>Cómo te pagaron</Label>
        {methods.length === 0 ? (
          <p className="text-sm text-apple-secondary">Aún no hay pagos.</p>
        ) : (
          <>
            <div className="flex h-2.5 rounded-full overflow-hidden gap-0.5" aria-hidden="true">
              {methods.map((m) => (
                <div key={m.key} className={m.color} style={{ width: `${(m.value / paidTotal) * 100}%` }} />
              ))}
            </div>
            <ul className="mt-4 space-y-2 text-sm tabular-nums">
              {methods.map((m) => (
                <li key={m.key} className="flex items-center gap-2">
                  <span className={`w-2 h-2 rounded-full ${m.color}`} />
                  <span className="flex-1">{m.label}</span>
                  <span className="text-apple-secondary text-xs w-10 text-right">{Math.round((m.value / paidTotal) * 100)}%</span>
                  <span className="w-24 text-right">{fmt(m.value)}</span>
                </li>
              ))}
            </ul>
          </>
        )}
      </div>

      {/* Cobro de lo agendado */}
      <div className="py-5 md:pl-8 border-t md:border-t-0 md:border-l border-apple-border">
        <Label>Cobro de hoy</Label>
        {pending == null ? (
          <p className="text-sm text-apple-secondary">No se pudo calcular lo pendiente.</p>
        ) : (
          <>
            <div className="flex items-baseline justify-between">
              <span className="font-display text-3xl tabular-nums">{collectedPct}%</span>
              <span className="text-sm text-apple-secondary">cobrado</span>
            </div>
            <div className="mt-2 h-2.5 rounded-full bg-stone-100 overflow-hidden" role="progressbar" aria-valuenow={collectedPct} aria-valuemin={0} aria-valuemax={100} aria-label="Porcentaje cobrado hoy">
              <div className="h-full bg-emerald-500 rounded-full" style={{ width: `${collectedPct}%` }} />
            </div>
            <p className="mt-4 text-sm leading-snug">
              {pending > 0
                ? <>Faltan <span className="font-semibold text-brand-600 tabular-nums">{fmt(pending)}</span> por cobrar de las citas de hoy.</>
                : 'Todo lo agendado hoy está cobrado.'}
            </p>
          </>
        )}
      </div>
    </div>
  )
}
