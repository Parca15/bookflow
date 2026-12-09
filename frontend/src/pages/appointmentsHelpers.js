export { fmt, clientName, addMinutes, statusColors, statusLabels, methodLabels } from '../utils/format'

export function getSlot(apt) {
  const [sh, sm] = (apt.startTime || '09:00').slice(0, 5).split(':').map(Number)
  let duration = 60
  if (apt.endTime) {
    const [eh, em] = apt.endTime.slice(0, 5).split(':').map(Number)
    duration = eh * 60 + em - (sh * 60 + sm)
    if (duration <= 0) duration = 60
  } else if (apt.totalDurationMinutes) {
    duration = apt.totalDurationMinutes
  }
  return { sh, sm, duration }
}

export const START_HOUR = 7
export const END_HOUR = 21
export const HOUR_HEIGHT = 56
export const PX_PER_MIN = HOUR_HEIGHT / 60

function slotRange(apt) {
  const { sh, sm, duration } = getSlot(apt)
  const start = sh * 60 + sm
  return { start, end: start + duration }
}

// Agrupa las citas por fecha (YYYY-MM-DD), ordenadas por hora, y calcula para cada una
// el carril (_lane) en que se dibuja y cuántas citas se cruzan con ella (_concurrency).
// Devuelve copias: no modifica las citas originales.
export function groupByDay(appointments) {
  const byDay = {}
  appointments.forEach((apt) => {
    const key = apt.appointmentDate
    if (!byDay[key]) byDay[key] = []
    byDay[key].push({ ...apt })
  })

  Object.values(byDay).forEach((list) => {
    list.sort((a, b) => (a.startTime || '').localeCompare(b.startTime || ''))
    const lanes = []
    list.forEach((apt) => {
      const { start, end } = slotRange(apt)
      const free = lanes.findIndex((laneEnd) => start >= laneEnd)
      if (free >= 0) {
        apt._lane = free
        lanes[free] = end
      } else {
        apt._lane = lanes.length
        lanes.push(end)
      }
    })
    list.forEach((apt) => {
      const { start, end } = slotRange(apt)
      apt._concurrency = list.filter((o) => {
        const other = slotRange(o)
        return start < other.end && other.start < end
      }).length
    })
  })

  return byDay
}

// Convierte la posición vertical de un clic en la grilla semanal en una hora "HH:mm",
// redondeada a la media hora anterior y limitada al horario visible.
export function timeFromOffset(offsetY) {
  const minutesFromStart = Math.max(0, Math.floor(offsetY / PX_PER_MIN))
  let hour = START_HOUR + Math.floor(minutesFromStart / 60)
  const minute = minutesFromStart % 60 < 30 ? 0 : 30
  if (hour >= END_HOUR) hour = END_HOUR - 1
  return `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`
}
