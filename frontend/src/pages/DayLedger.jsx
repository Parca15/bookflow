import { fmt } from '../utils/format'

const METHODS = [
  ['cashPayments', 'Efectivo'],
  ['cardPayments', 'Tarjeta'],
  ['transferPayments', 'Transferencia'],
  ['otherPayments', 'Otro'],
]

function Line({ label, value, className = '' }) {
  return (
    <div className={`flex items-baseline gap-2 py-2 tabular-nums ${className}`}>
      <span>{label}</span>
      <span aria-hidden="true" className="flex-1 border-b border-dotted border-stone-300 translate-y-[-4px]" />
      <span>{value}</span>
    </div>
  )
}

// Las cuentas del día como un recibo: pagos por método (solo los que tuvieron
// movimiento), gastos y neto.
export default function DayLedger({ day, pending }) {
  const used = METHODS.map(([k, label]) => [label, Number(day?.[k]) || 0]).filter(([, v]) => v > 0)
  const expenses = Number(day?.totalExpenses) || 0
  const net = Number(day?.todayNetResult) || 0

  if (used.length === 0 && expenses === 0) {
    return (
      <p className="font-display italic text-lg text-apple-secondary">
        Todavía no hay pagos ni gastos hoy.
      </p>
    )
  }

  return (
    <div>
      {used.map(([label, v]) => <Line key={label} label={label} value={fmt(v)} />)}
      {expenses > 0 && <Line label="Gastos" value={<span className="text-red-600">−{fmt(expenses)}</span>} />}
      <Line
        label="Neto"
        value={fmt(net)}
        className="border-t-2 border-[var(--apple-text)] mt-2 pt-3 text-lg font-semibold"
      />
      {pending > 0 && (
        <p className="font-display text-lg text-apple-secondary mt-5 leading-snug">
          Faltan <span className="text-brand-600">{fmt(pending)}</span> por cobrar de las citas de hoy.
        </p>
      )}
    </div>
  )
}
