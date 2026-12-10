import { describe, it, expect } from 'vitest'
import {
  DEFAULT_EINVOICE,
  toEInvoiceForm,
  toEInvoicePayload,
  validateEInvoiceForm,
  remainingNumbers,
} from '../einvoiceHelpers'

describe('einvoiceHelpers', () => {
  it('convierte null en cadenas vacías para el formulario', () => {
    const form = toEInvoiceForm({ enabled: true, prefix: null, rangeFrom: 1, vatRate: 19 })
    expect(form.enabled).toBe(true)
    expect(form.prefix).toBe('')
    expect(form.rangeFrom).toBe(1)
    expect(form.documentKind).toBe('INVOICE')
  })

  it('arma el cuerpo con números y mayúsculas', () => {
    const payload = toEInvoicePayload({
      ...DEFAULT_EINVOICE, prefix: ' fe ', rangeFrom: '1', rangeTo: '5000', nextNumber: '', resolutionValidTo: '',
    })
    expect(payload).toMatchObject({ prefix: 'FE', rangeFrom: 1, rangeTo: 5000, nextNumber: null, resolutionValidTo: null, vatRate: 19 })
  })

  it('valida el rango y lo obligatorio al encender', () => {
    expect(validateEInvoiceForm({ ...DEFAULT_EINVOICE, rangeFrom: '10', rangeTo: '5' })).toMatch(/al revés/)
    expect(validateEInvoiceForm({ ...DEFAULT_EINVOICE, rangeFrom: '1', rangeTo: '5', nextNumber: '6' })).toMatch(/fuera del rango/)
    expect(validateEInvoiceForm(DEFAULT_EINVOICE)).toBeNull()
    expect(validateEInvoiceForm({ ...DEFAULT_EINVOICE, enabled: true }, { requiresAccountId: true })).toMatch(/identificador/)
    expect(validateEInvoiceForm({ ...DEFAULT_EINVOICE, enabled: true })).toMatch(/resolución/)
    expect(validateEInvoiceForm({ ...DEFAULT_EINVOICE, enabled: true, resolutionNumber: '1' })).toMatch(/rango/)
    expect(validateEInvoiceForm({ ...DEFAULT_EINVOICE, enabled: true, resolutionNumber: '1', rangeFrom: 1, rangeTo: 9 })).toBeNull()
  })

  it('cuenta los números que quedan', () => {
    expect(remainingNumbers({ rangeFrom: 1, rangeTo: 100, nextNumber: 91 })).toBe(10)
    expect(remainingNumbers({ rangeFrom: 1, rangeTo: 100, nextNumber: '' })).toBe(100)
    expect(remainingNumbers({ rangeFrom: '', rangeTo: '', nextNumber: '' })).toBeNull()
  })
})
