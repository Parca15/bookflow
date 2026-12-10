import { describe, it, expect } from 'vitest'
import {
  discountText,
  toLocalInput,
  emptyPromotionForm,
  promotionToForm,
  validatePromotionForm,
  buildPromotionPayload,
  usagePercent,
  formatPeriod,
} from '../promotionHelpers'

const validForm = {
  name: ' Verano ',
  description: '',
  type: 'COUPON',
  discountType: 'PERCENTAGE',
  discountValue: '15',
  code: ' verano26 ',
  startDate: '2026-12-01T00:00',
  endDate: '2026-12-31T23:59',
  minPurchase: '',
  maxUses: '',
  serviceIds: [1],
}

describe('promotionHelpers', () => {
  it('formats percentage and fixed discounts', () => {
    expect(discountText({ discountType: 'PERCENTAGE', discountValue: 20 })).toBe('-20%')
    expect(discountText({ discountType: 'FIXED', discountValue: 10000 })).toMatch(/^-\$\s?10\.000$/)
  })

  it('trims ISO dates for datetime-local inputs', () => {
    expect(toLocalInput('2026-12-09T15:30:45.123Z')).toBe('2026-12-09T15:30')
    expect(toLocalInput(null)).toBe('')
    expect(formatPeriod('2026-12-09T15:30:00')).toBe('2026-12-09 15:30')
  })

  it('creates an empty form valid for 30 days from now', () => {
    const now = new Date(2026, 11, 9, 10, 0)
    const form = emptyPromotionForm(now)
    expect(form.startDate).toBe('2026-12-09T10:00')
    expect(form.endDate).toBe('2027-01-08T10:00')
    expect(form.name).toBe('')
    expect(form.serviceIds).toEqual([])
  })

  it('maps an existing promotion into form values', () => {
    const form = promotionToForm({
      name: 'Combo', type: 'PACKAGE', discountType: 'FIXED', discountValue: 5000,
      startDate: '2026-12-01T08:00:00', endDate: '2026-12-02T08:00:00',
      minPurchase: 0, maxUses: 0, services: [{ serviceId: 4 }, { serviceId: 9 }],
    })
    expect(form).toMatchObject({
      name: 'Combo', description: '', code: '', discountValue: '5000',
      startDate: '2026-12-01T08:00', minPurchase: '', maxUses: '0', serviceIds: [4, 9],
    })
  })

  describe('validatePromotionForm', () => {
    it('accepts a valid form', () => {
      expect(validatePromotionForm(validForm)).toBeNull()
    })

    it('rejects missing name, invalid value and bad dates', () => {
      expect(validatePromotionForm({ ...validForm, name: '  ' })).toBe('El nombre es requerido')
      expect(validatePromotionForm({ ...validForm, discountValue: '0' })).toBe('Valor de descuento inválido')
      expect(validatePromotionForm({ ...validForm, discountValue: '' })).toBe('Valor de descuento inválido')
      expect(validatePromotionForm({ ...validForm, endDate: '' })).toBe('Define la vigencia')
      expect(validatePromotionForm({ ...validForm, endDate: validForm.startDate })).toMatch(/fecha fin/)
    })
  })

  it('builds the API payload with trimmed, upper-case code and numbers', () => {
    expect(buildPromotionPayload({ ...validForm, minPurchase: '50000', maxUses: '10' })).toEqual({
      name: 'Verano',
      description: null,
      type: 'COUPON',
      discountType: 'PERCENTAGE',
      discountValue: 15,
      code: 'VERANO26',
      startDate: '2026-12-01T00:00',
      endDate: '2026-12-31T23:59',
      minPurchase: 50000,
      maxUses: 10,
      serviceIds: [1],
    })
    const noOptional = buildPromotionPayload({ ...validForm, code: '  ' })
    expect(noOptional.code).toBeNull()
    expect(noOptional.minPurchase).toBeNull()
    expect(noOptional.maxUses).toBeNull()
  })

  it('computes usage percentage capped at 100', () => {
    expect(usagePercent({ maxUses: null, usedCount: 3 })).toBeNull()
    expect(usagePercent({ maxUses: 4, usedCount: 1 })).toBe(25)
    expect(usagePercent({ maxUses: 3, usedCount: 7 })).toBe(100)
    expect(usagePercent({ maxUses: 3 })).toBe(0)
  })
})

import { isExpired, isUsable } from '../promotionHelpers'

describe('isExpired / isUsable', () => {
  const now = new Date('2026-12-10T12:00:00')
  it('una promoción activa con fecha de fin pasada está vencida', () => {
    const promo = { status: 'ACTIVE', endDate: '2026-10-21T23:09:00' }
    expect(isExpired(promo, now)).toBe(true)
    expect(isUsable(promo, now)).toBe(false)
  })
  it('vigente si la fecha de fin no ha llegado o no tiene', () => {
    expect(isUsable({ status: 'ACTIVE', endDate: '2027-01-01T00:00:00' }, now)).toBe(true)
    expect(isUsable({ status: 'ACTIVE' }, now)).toBe(true)
    expect(isUsable({ status: 'INACTIVE' }, now)).toBe(false)
  })
})
