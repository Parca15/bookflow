import { describe, it, expect } from 'vitest'
import { getSlot, groupByDay, timeFromOffset, START_HOUR, PX_PER_MIN } from '../appointmentsHelpers'

describe('appointmentsHelpers', () => {
  describe('getSlot', () => {
    it('uses end time to compute duration', () => {
      expect(getSlot({ startTime: '10:15:00', endTime: '11:00:00' })).toEqual({ sh: 10, sm: 15, duration: 45 })
    })

    it('falls back to total duration when there is no end time', () => {
      expect(getSlot({ startTime: '08:00', totalDurationMinutes: 90 }).duration).toBe(90)
    })

    it('defaults to one hour at 09:00 when data is missing or invalid', () => {
      expect(getSlot({})).toEqual({ sh: 9, sm: 0, duration: 60 })
      expect(getSlot({ startTime: '12:00', endTime: '11:00' }).duration).toBe(60)
    })
  })

  describe('groupByDay', () => {
    const apts = [
      { id: 1, appointmentDate: '2026-12-09', startTime: '10:00', endTime: '11:00' },
      { id: 2, appointmentDate: '2026-12-09', startTime: '09:00', endTime: '10:00' },
      { id: 3, appointmentDate: '2026-12-09', startTime: '10:30', endTime: '11:30' },
      { id: 4, appointmentDate: '2026-12-10', startTime: '09:00', endTime: '09:30' },
    ]

    it('groups by date and sorts by start time', () => {
      const byDay = groupByDay(apts)
      expect(Object.keys(byDay).sort()).toEqual(['2026-12-09', '2026-12-10'])
      expect(byDay['2026-12-09'].map((a) => a.id)).toEqual([2, 1, 3])
    })

    it('puts overlapping appointments in different lanes', () => {
      const day = groupByDay(apts)['2026-12-09']
      const lane = Object.fromEntries(day.map((a) => [a.id, a._lane]))
      // 09-10 y 10-11 no se cruzan: comparten carril; 10:30 se cruza con 10-11
      expect(lane[2]).toBe(0)
      expect(lane[1]).toBe(0)
      expect(lane[3]).toBe(1)
    })

    it('counts how many appointments overlap each one (including itself)', () => {
      const day = groupByDay(apts)['2026-12-09']
      const conc = Object.fromEntries(day.map((a) => [a.id, a._concurrency]))
      expect(conc).toEqual({ 1: 2, 2: 1, 3: 2 })
    })

    it('does not mutate the original appointments', () => {
      groupByDay(apts)
      expect(apts[0]).not.toHaveProperty('_lane')
      expect(apts[0]).not.toHaveProperty('_concurrency')
    })
  })

  describe('timeFromOffset', () => {
    it('maps the top of the grid to the first hour', () => {
      expect(timeFromOffset(0)).toBe(`${String(START_HOUR).padStart(2, '0')}:00`)
      expect(timeFromOffset(-20)).toBe(`${String(START_HOUR).padStart(2, '0')}:00`)
    })

    it('rounds down to the half hour', () => {
      expect(timeFromOffset(PX_PER_MIN * (60 * 2 + 20))).toBe('09:00')
      expect(timeFromOffset(PX_PER_MIN * (60 * 2 + 45))).toBe('09:30')
    })

    it('never goes past the last visible hour', () => {
      expect(timeFromOffset(PX_PER_MIN * 60 * 30)).toMatch(/^20:/)
    })
  })
})
