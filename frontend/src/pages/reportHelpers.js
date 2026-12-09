export const MONTHS = [
  'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
  'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre',
]

export const PAYMENT_KEYS = ['cashPayments', 'cardPayments', 'transferPayments', 'otherPayments']
export const EXPENSE_KEYS = ['cashExpenses', 'cardExpenses', 'transferExpenses', 'otherExpenses']

// Texto del periodo mostrado bajo el título y en el PDF
export function getPeriodLabel(view, date, year, month) {
  if (view === 'daily') {
    return new Date(date + 'T12:00:00').toLocaleDateString('es-CO', {
      weekday: 'long', year: 'numeric', month: 'long', day: 'numeric',
    })
  }
  return `${MONTHS[month - 1]} ${year}`
}

// Mayor valor entre las claves dadas del reporte (mínimo 1, para no dividir por cero)
export function maxOf(report, keys) {
  return Math.max(...keys.map((k) => report?.[k] || 0), 1)
}

// Ancho de la barra en porcentaje (0-100)
export function barPercent(value, max) {
  if (!max || max <= 0) return 0
  return Math.min(100, ((value || 0) / max) * 100)
}

export function reportFilename(view, date, year, month) {
  const suffix = view === 'daily' ? date : `${year}-${String(month).padStart(2, '0')}`
  return `reporte-${suffix}.pdf`
}

// Mueve una fecha YYYY-MM-DD n días (se usa mediodía local para evitar saltos por zona horaria)
export function shiftDate(date, days) {
  const d = new Date(date + 'T12:00:00')
  d.setDate(d.getDate() + days)
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

// Mueve un mes/año n meses
export function shiftMonth(year, month, delta) {
  const index = year * 12 + (month - 1) + delta
  return { year: Math.floor(index / 12), month: (index % 12) + 1 }
}
