import { describe, it, expect } from 'vitest'
import {
  getPeriodLabel,
  maxOf,
  barPercent,
  reportFilename,
  shiftDate,
  shiftMonth,
  PAYMENT_KEYS,
} from '../reportHelpers'

describe('reportHelpers', () => {
  it('labels monthly and daily periods in Spanish', () => {
    expect(getPeriodLabel('monthly', null, 2026, 12)).toBe('Diciembre 2026')
    expect(getPeriodLabel('daily', '2026-12-09')).toMatch(/9 de diciembre de 2026/)
  })

  it('finds the max among report keys, never below 1', () => {
    expect(maxOf({ cashPayments: 5, cardPayments: 20, transferPayments: null }, PAYMENT_KEYS)).toBe(20)
    expect(maxOf(null, PAYMENT_KEYS)).toBe(1)
    expect(maxOf({}, PAYMENT_KEYS)).toBe(1)
  })

  it('computes bar widths safely', () => {
    expect(barPercent(25, 100)).toBe(25)
    expect(barPercent(null, 100)).toBe(0)
    expect(barPercent(10, 0)).toBe(0)
    expect(barPercent(150, 100)).toBe(100)
  })

  it('names the PDF file after the period', () => {
    expect(reportFilename('daily', '2026-12-09', 2026, 12)).toBe('reporte-2026-12-09.pdf')
    expect(reportFilename('monthly', '2026-12-09', 2026, 3)).toBe('reporte-2026-03.pdf')
  })

  it('moves dates across month and year boundaries', () => {
    expect(shiftDate('2026-12-31', 1)).toBe('2027-01-01')
    expect(shiftDate('2026-03-01', -1)).toBe('2026-02-28')
  })

  it('moves months across year boundaries', () => {
    expect(shiftMonth(2026, 12, 1)).toEqual({ year: 2027, month: 1 })
    expect(shiftMonth(2026, 1, -1)).toEqual({ year: 2025, month: 12 })
    expect(shiftMonth(2026, 6, 0)).toEqual({ year: 2026, month: 6 })
  })
})
