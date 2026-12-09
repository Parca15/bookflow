import { describe, it, expect } from 'vitest'
import { validateLogoFile, toBusinessForm, toWhatsappForm, formatWhatsappNumber, errorMessage } from '../settingsHelpers'

describe('settingsHelpers', () => {
  it('validates the logo file', () => {
    expect(validateLogoFile({ type: 'image/png', size: 1000 })).toBeNull()
    expect(validateLogoFile({ type: 'image/svg+xml', size: 1000 })).toMatch(/PNG, JPG o WEBP/)
    expect(validateLogoFile({ type: 'image/jpeg', size: 400 * 1024 })).toMatch(/300 KB/)
  })

  it('turns nulls into empty strings for the form', () => {
    expect(toBusinessForm({ businessName: 'Sol', phone: null })).toMatchObject({ businessName: 'Sol', phone: '' })
  })

  it('keeps defaults for missing WhatsApp fields', () => {
    expect(toWhatsappForm({ enabled: true })).toMatchObject({ enabled: true, reminderHoursBefore: 24, botEnabled: true })
  })

  it('formats Colombian numbers', () => {
    expect(formatWhatsappNumber('573001234567')).toBe('+57 300 123 4567')
    expect(formatWhatsappNumber('5215512345678')).toBe('+5215512345678')
  })

  it('reads the server error message', () => {
    expect(errorMessage({ response: { data: { message: 'Malo' } } }, 'x')).toBe('Malo')
    expect(errorMessage({}, 'x')).toBe('x')
  })
})
