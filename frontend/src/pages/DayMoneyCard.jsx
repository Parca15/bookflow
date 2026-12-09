import { BentoCard } from '../components/BentoCard'
import { methodIcons, methodColors, methodBg, fmt } from './dashboardHelpers'
import { Banknote } from 'lucide-react'

const METHODS = [
  { key: 'cashPayments', label: 'Efectivo', method: 'CASH' },
  { key: 'cardPayments', label: 'Tarjeta', method: 'CARD' },
  { key: 'transferPayments', label: 'Transferencia', method: 'TRANSFER' },
  { key: 'otherPayments', label: 'Otro', method: 'OTHER' },
]

// Dinero del día en una sola tarjeta: cómo entraron los pagos, cuánto salió en
// gastos y el neto. Solo muestra los métodos que tuvieron movimiento.
export default function DayMoneyCard({ day }) {
  const used = METHODS
    .map((m) => ({ ...m, value: Number(day?.[m.key]) || 0 }))
    .filter((m) => m.value > 0)
  const max = Math.max(1, ...used.map((m) => m.value))
  const expenses = Number(day?.totalExpenses) || 0
  const net = Number(day?.netResult) || 0
  const empty = used.length === 0 && expenses === 0

  return (
    <BentoCard className="flex flex-col">
      <h3 className="font-semibold mb-4 flex items-center gap-2">
        <Banknote className="w-4 h-4 text-brand-500" />Dinero del día
      </h3>

      {empty ? (
        <p className="text-sm text-apple-secondary text-center my-auto py-6">
          Aún no hay pagos ni gastos hoy
        </p>
      ) : (
        <>
          <div className="space-y-3">
            {used.map(({ method, label, value }) => {
              const Icon = methodIcons[method]
              return (
                <div key={method}>
                  <div className="flex items-center justify-between mb-1">
                    <span className="flex items-center gap-2 text-sm">
                      <Icon className={`w-4 h-4 ${methodColors[method]}`} />{label}
                    </span>
                    <span className="text-sm font-semibold">{fmt(value)}</span>
                  </div>
                  <div className="w-full bg-stone-100 rounded-full h-1.5">
                    <div className={`${methodBg[method]} h-1.5 rounded-full`} style={{ width: `${(value / max) * 100}%` }} />
                  </div>
                </div>
              )
            })}
          </div>

          <div className="mt-auto pt-4 space-y-1.5">
            {expenses > 0 && (
              <div className="flex items-center justify-between text-sm">
                <span className="text-apple-secondary">Gastos</span>
                <span className="font-semibold text-red-600">− {fmt(expenses)}</span>
              </div>
            )}
            <div className="flex items-center justify-between border-t border-apple-border pt-2">
              <span className="text-sm font-medium">Neto</span>
              <span className={`font-bold ${net >= 0 ? 'text-emerald-600' : 'text-red-600'}`}>{fmt(net)}</span>
            </div>
          </div>
        </>
      )}
    </BentoCard>
  )
}
