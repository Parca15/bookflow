import { describe, it, expect } from 'vitest'
import { buildLanes, busyMinutes, dayRange, employeeStatus, formatMinutes, freeGaps, pendingBalance, placeOverlapping, toMinutes, upcomingCount } from '../teamTimeline'

describe('teamTimeline helpers', () => {
  it('converts times to minutes', () => {
    expect(toMinutes('09:30:00')).toBe(570)
    expect(toMinutes(null)).toBeNull()
  })

  it('uses 8 to 19 by default and widens for early or late appointments', () => {
    expect(dayRange([])).toEqual({ start: 480, end: 1140 })
    expect(dayRange([{ startTime: '07:15', endTime: '20:10' }])).toEqual({ start: 420, end: 1260 })
  })

  it('groups by employee, keeps idle employees and an unassigned lane', () => {
    const lanes = buildLanes(
      [{ id: 1, employeeId: 2, startTime: '11:00' }, { id: 2, employeeId: 2, startTime: '09:00' }, { id: 3, startTime: '10:00' }],
      [{ id: 2, name: 'Ana', status: 'ACTIVE' }, { id: 5, name: 'Bea', status: 'ACTIVE' }, { id: 6, name: 'Inactivo', status: 'INACTIVE' }],
    )
    expect(lanes.map((l) => l.name)).toEqual(['Ana', 'Sin asignar', 'Bea'])
    expect(lanes[0].items.map((a) => a.id)).toEqual([2, 1])
  })

  it('sums the balance of non-cancelled appointments', () => {
    expect(pendingBalance([
      { status: 'SCHEDULED', balance: 30000 },
      { status: 'COMPLETED', balance: 5000 },
      { status: 'CANCELLED', balance: 99999 },
      { status: 'SCHEDULED', balance: -10 },
    ])).toBe(35000)
  })

  it('counts scheduled appointments that have not started yet', () => {
    const now = new Date(2026, 0, 1, 12, 0)
    expect(upcomingCount([
      { status: 'SCHEDULED', startTime: '11:00' },
      { status: 'SCHEDULED', startTime: '15:00' },
      { status: 'COMPLETED', startTime: '16:00' },
    ], now)).toBe(1)
  })
})

import { overdueAppointments } from '../teamTimeline'

describe('overdueAppointments', () => {
  it('solo citas programadas de días anteriores, de la más antigua a la más nueva', () => {
    const list = [
      { id: 1, status: 'SCHEDULED', appointmentDate: '2026-12-09', startTime: '10:00' },
      { id: 2, status: 'SCHEDULED', appointmentDate: '2026-09-07', startTime: '09:00' },
      { id: 3, status: 'COMPLETED', appointmentDate: '2026-12-01', startTime: '09:00' },
      { id: 4, status: 'SCHEDULED', appointmentDate: '2026-12-10', startTime: '08:00' },
    ]
    expect(overdueAppointments(list, '2026-12-10').map((a) => a.id)).toEqual([2, 1])
    expect(overdueAppointments(null, '2026-12-10')).toEqual([])
  })
})

describe('agenda por columnas', () => {
  const ap = (startTime, endTime, extra = {}) => ({ startTime, endTime, status: 'SCHEDULED', ...extra })

  it('places overlapping appointments side by side', () => {
    const placed = placeOverlapping([ap('09:00', '10:00', { id: 1 }), ap('09:30', '10:30', { id: 2 }), ap('11:00', '12:00', { id: 3 })])
    expect(placed.map((p) => [p.appointment.id, p.col, p.cols])).toEqual([[1, 0, 2], [2, 1, 2], [3, 0, 1]])
  })

  it('finds free gaps from now on, ignoring cancelled appointments', () => {
    const items = [ap('09:00', '10:00'), ap('11:00', '11:30', { status: 'CANCELLED' }), ap('13:00', '14:00')]
    expect(freeGaps(items, 9 * 60, 19 * 60)).toEqual([{ start: 600, end: 780 }, { start: 840, end: 1140 }])
    expect(freeGaps(items, 13 * 60 + 30, 14 * 60 + 30)).toEqual([])
  })

  it('sums busy minutes and tells whether the employee is busy now', () => {
    const items = [ap('09:00', '10:30'), ap('15:00', '16:00'), ap('12:00', '13:00', { status: 'CANCELLED' })]
    expect(busyMinutes(items)).toBe(150)
    expect(employeeStatus(items, 9 * 60 + 15)).toEqual({ kind: 'busy', until: 630 })
    expect(employeeStatus(items, 12 * 60)).toEqual({ kind: 'free', until: 900 })
    expect(employeeStatus(items, 17 * 60)).toEqual({ kind: 'free', until: null })
    expect(formatMinutes(905)).toBe('15:05')
  })
})
