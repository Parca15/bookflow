// Cálculos de la agenda del equipo (línea de tiempo del día por empleado).

export const toMinutes = (t) => {
  if (!t) return null
  const [h, m] = String(t).split(':').map(Number)
  return Number.isFinite(h) ? h * 60 + (m || 0) : null
}

// Rango de horas a mostrar: de 8 a 19 por defecto, ampliado si hay citas fuera de él
export function dayRange(appointments) {
  let start = 8 * 60
  let end = 19 * 60
  for (const a of appointments) {
    const s = toMinutes(a.startTime)
    const e = toMinutes(a.endTime) ?? (s != null ? s + (a.totalDurationMinutes || 30) : null)
    if (s != null) start = Math.min(start, Math.floor(s / 60) * 60)
    if (e != null) end = Math.max(end, Math.ceil(e / 60) * 60)
  }
  return { start, end }
}

// Agrupa las citas por empleado. Los empleados activos sin citas también aparecen,
// para ver de un vistazo quién está libre.
export function buildLanes(appointments, employees) {
  const lanes = new Map()
  for (const e of employees) {
    if (e.status && e.status !== 'ACTIVE') continue
    lanes.set(e.id, { id: e.id, name: e.name || `Empleado #${e.id}`, items: [] })
  }
  for (const a of appointments) {
    const key = a.employeeId ?? 'none'
    if (!lanes.has(key)) {
      lanes.set(key, { id: key, name: key === 'none' ? 'Sin asignar' : `Empleado #${key}`, items: [] })
    }
    lanes.get(key).items.push(a)
  }
  for (const lane of lanes.values()) {
    lane.items.sort((x, y) => (toMinutes(x.startTime) ?? 0) - (toMinutes(y.startTime) ?? 0))
  }
  return [...lanes.values()].sort((x, y) => y.items.length - x.items.length || x.name.localeCompare(y.name))
}

// Lo que falta por cobrar hoy: saldo de las citas no canceladas
export function pendingBalance(appointments) {
  return appointments
    .filter((a) => a.status !== 'CANCELLED')
    .reduce((sum, a) => sum + Math.max(0, Number(a.balance) || 0), 0)
}

export function upcomingCount(appointments, now = new Date()) {
  const mins = now.getHours() * 60 + now.getMinutes()
  return appointments.filter((a) => a.status === 'SCHEDULED' && (toMinutes(a.startTime) ?? 0) >= mins).length
}

// Citas de días anteriores que siguen "Programadas": nadie las completó ni canceló.
// Devuelve la lista ordenada de la más antigua a la más reciente.
export function overdueAppointments(appointments, today) {
  return (appointments || [])
    .filter((a) => a.status === 'SCHEDULED' && a.appointmentDate && a.appointmentDate < today)
    .sort((a, b) => `${a.appointmentDate}${a.startTime || ''}`.localeCompare(`${b.appointmentDate}${b.startTime || ''}`))
}
