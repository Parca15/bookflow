import { describe, it, expect } from 'vitest'
import { fmt, clientName, addMinutes, statusColors, statusLabels, methodLabels, formatNumberWithDots, parseFormattedNumber, toLocalISODate } from '../format'

describe('fmt', () => {
  it('formats COP currency', () => {
    const result = fmt(50000)
    expect(result).toContain('50.000')
  })

  it('handles zero', () => {
    const result = fmt(0)
    expect(result).toContain('0')
  })

  it('handles large numbers', () => {
    const result = fmt(1000000)
    expect(result).toContain('1.000.000')
  })
})

describe('clientName', () => {
  it('returns full name when available', () => {
    expect(clientName({ fullName: 'John Doe' })).toBe('John Doe')
  })

  it('falls back to name property', () => {
    expect(clientName({ name: 'Jane' })).toBe('Jane')
  })

  it('returns Sin nombre when no name', () => {
    expect(clientName({})).toBe('Sin nombre')
  })

  it('returns Sin cliente when null', () => {
    expect(clientName(null)).toBe('Sin cliente')
  })
})

describe('addMinutes', () => {
  it('adds minutes correctly', () => {
    expect(addMinutes('10:30', 45)).toBe('11:15')
  })

  it('handles hour overflow', () => {
    expect(addMinutes('23:30', 60)).toBe('00:30')
  })

  it('handles zero minutes', () => {
    expect(addMinutes('14:00', 0)).toBe('14:00')
  })
})

describe('statusColors', () => {
  it('has color for each status', () => {
    expect(statusColors.SCHEDULED).toBeDefined()
    expect(statusColors.COMPLETED).toBeDefined()
    expect(statusColors.CANCELLED).toBeDefined()
    expect(statusColors.ACTIVE).toBeDefined()
    expect(statusColors.INACTIVE).toBeDefined()
  })
})

describe('statusLabels', () => {
  it('has label for each status', () => {
    expect(statusLabels.SCHEDULED).toBe('Programada')
    expect(statusLabels.COMPLETED).toBe('Completada')
    expect(statusLabels.CANCELLED).toBe('Cancelada')
    expect(statusLabels.ACTIVE).toBe('Activo')
    expect(statusLabels.INACTIVE).toBe('Inactivo')
  })
})

describe('methodLabels', () => {
  it('has label for each payment method', () => {
    expect(methodLabels.CASH).toBe('Efectivo')
    expect(methodLabels.CARD).toBe('Tarjeta')
    expect(methodLabels.TRANSFER).toBe('Transferencia')
    expect(methodLabels.OTHER).toBe('Otro')
  })
})

describe('formatNumberWithDots', () => {
  it('adds thousands separators and strips non-digits', () => {
    expect(formatNumberWithDots('1234567')).toBe('1.234.567')
    expect(formatNumberWithDots('$ 50.000')).toBe('50.000')
    expect(formatNumberWithDots(0)).toBe('0')
  })

  it('returns empty string for empty input', () => {
    expect(formatNumberWithDots('')).toBe('')
    expect(formatNumberWithDots(null)).toBe('')
    expect(formatNumberWithDots('abc')).toBe('')
  })
})

describe('parseFormattedNumber', () => {
  it('removes the dots so the value can be parsed', () => {
    expect(parseFormattedNumber('1.234.567')).toBe('1234567')
    expect(parseFloat(parseFormattedNumber(formatNumberWithDots('85000')))).toBe(85000)
    expect(parseFormattedNumber('')).toBe('')
  })
})

describe('toLocalISODate', () => {
  it('uses the local calendar day, not UTC', () => {
    // 9 de diciembre a las 23:30 hora local sigue siendo el 9, aunque en UTC ya sea el 10
    expect(toLocalISODate(new Date(2026, 11, 9, 23, 30))).toBe('2026-12-09')
    expect(toLocalISODate(new Date(2026, 0, 5, 0, 5))).toBe('2026-01-05')
  })
})

describe('matchesSearch', () => {
  it('ignores accents and case', async () => {
    const { matchesSearch, normalizeText } = await import('../format')
    expect(normalizeText('  JOSÉ Peña ')).toBe('jose pena')
    expect(matchesSearch('jose', 'José Pérez')).toBe(true)
    expect(matchesSearch('PEREZ', 'José Pérez')).toBe(true)
  })

  it('matches any field and treats an empty query as a match', async () => {
    const { matchesSearch } = await import('../format')
    expect(matchesSearch('', 'x')).toBe(true)
    expect(matchesSearch('123', 'Ana', undefined, '10123')).toBe(true)
    expect(matchesSearch('zzz', 'Ana', null)).toBe(false)
  })
})

import { formatTime, serviceName, APPOINTMENT_STATUSES, ROLE_LABELS } from '../format'

describe('formatTime', () => {
  it('quita los segundos', () => {
    expect(formatTime('16:00:00')).toBe('16:00')
    expect(formatTime('09:30')).toBe('09:30')
    expect(formatTime(null)).toBe('')
  })
})

describe('serviceName', () => {
  it('usa serviceName del backend', () => {
    expect(serviceName({ serviceName: 'Corte', catalogId: 2 })).toBe('Corte')
    expect(serviceName({ catalogName: 'Barba' })).toBe('Barba')
    expect(serviceName({ catalogId: 2 })).toBe('Servicio')
  })
})

describe('APPOINTMENT_STATUSES y ROLE_LABELS', () => {
  it('solo estados de cita y roles en español', () => {
    expect(APPOINTMENT_STATUSES).toEqual(['SCHEDULED', 'COMPLETED', 'CANCELLED'])
    expect(ROLE_LABELS.MANAGER).toBe('Gerente')
  })
})
