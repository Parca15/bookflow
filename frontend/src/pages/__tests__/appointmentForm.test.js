import { describe, it, expect } from 'vitest'
import {
  emptyAppointmentForm,
  toggleId,
  summarizeServices,
  validateAppointmentForm,
  buildAppointmentPayload,
  effectiveDeposit,
  missingSetupMessage,
  employeeOffers,
  employeesForServices, buildReschedulePayload, rescheduleChanged } from '../appointmentForm'

const catalog = [
  { id: 1, name: 'Corte', price: 25000, durationMinutes: 30 },
  { id: 2, name: 'Tinte', price: '80000.50', durationMinutes: '90' },
  { id: 3, name: 'Barba', price: null, durationMinutes: null },
]

describe('appointmentForm', () => {
  it('builds an empty form with date and default start time', () => {
    expect(emptyAppointmentForm('2026-12-09')).toEqual({
      clientId: '', employeeId: '', appointmentDate: '2026-12-09', startTime: '09:00', notes: '', serviceIds: [],
      depositAmount: '', depositMethod: 'TRANSFER',
    })
    expect(emptyAppointmentForm('2026-12-09', '14:30').startTime).toBe('14:30')
  })

  it('toggles ids without mutating the original list', () => {
    const ids = [1, 2]
    expect(toggleId(ids, 3)).toEqual([1, 2, 3])
    expect(toggleId(ids, 1)).toEqual([2])
    expect(ids).toEqual([1, 2])
  })

  describe('summarizeServices', () => {
    it('sums price and duration of selected services', () => {
      const { selectedServices, totalPrice, totalMinutes } = summarizeServices(catalog, [1, 2])
      expect(selectedServices.map((s) => s.name)).toEqual(['Corte', 'Tinte'])
      expect(totalPrice).toBeCloseTo(105000.5)
      expect(totalMinutes).toBe(120)
    })

    it('treats missing price or duration as zero', () => {
      const { totalPrice, totalMinutes } = summarizeServices(catalog, [3])
      expect(totalPrice).toBe(0)
      expect(totalMinutes).toBe(0)
    })

    it('returns zeros when nothing is selected', () => {
      expect(summarizeServices(catalog, [])).toEqual({ selectedServices: [], totalPrice: 0, totalMinutes: 0, requiredDeposit: 0 })
    })
  })

  describe('validateAppointmentForm', () => {
    const valid = { clientId: '1', employeeId: '2', serviceIds: [1] }

    it('accepts a complete form', () => {
      expect(validateAppointmentForm(valid)).toBeNull()
    })

    it('requires client, employee and at least one service, in that order', () => {
      expect(validateAppointmentForm({ ...valid, clientId: '', employeeId: '' })).toBe('Selecciona el cliente')
      expect(validateAppointmentForm({ ...valid, employeeId: '' })).toBe('Selecciona el empleado')
      expect(validateAppointmentForm({ ...valid, serviceIds: [] })).toBe('Selecciona al menos un servicio')
    })
  })

  describe('buildAppointmentPayload', () => {
    it('converts ids to numbers and services to catalog references', () => {
      const payload = buildAppointmentPayload({
        clientId: '7', employeeId: '3', appointmentDate: '2026-12-10', startTime: '10:00',
        notes: '  alérgico al tinte  ', serviceIds: [1, 2],
      })
      expect(payload).toEqual({
        clientId: 7, employeeId: 3, appointmentDate: '2026-12-10', startTime: '10:00',
        notes: 'alérgico al tinte', services: [{ catalogId: 1 }, { catalogId: 2 }],
      })
    })

    it('sends null notes when blank', () => {
      const payload = buildAppointmentPayload({
        clientId: '1', employeeId: '1', appointmentDate: '2026-12-10', startTime: '10:00', notes: '   ', serviceIds: [1],
      })
      expect(payload.notes).toBeNull()
    })
  })

  describe('missingSetupMessage', () => {
    const base = { clients: [{}], employees: [{}], catalog: [{}] }

    it('returns null when clients, employees and services exist', () => {
      expect(missingSetupMessage(base)).toBeNull()
    })

    it('asks for the first missing piece', () => {
      expect(missingSetupMessage({ ...base, clients: [] })).toMatch(/cliente/)
      expect(missingSetupMessage({ ...base, employees: [] })).toMatch(/empleado/)
      expect(missingSetupMessage({ ...base, catalog: [] })).toMatch(/catálogo/)
    })
  })

  describe('abono obligatorio', () => {
    const withDeposit = [
      { id: 1, name: 'Corte', price: 25000, durationMinutes: 30 },
      { id: 4, name: 'Tinte', price: 80000, durationMinutes: 90, depositRequired: true, depositAmount: '30000.00' },
      { id: 5, name: 'Keratina', price: 120000, durationMinutes: 120, depositRequired: true, depositAmount: 50000 },
      { id: 6, name: 'Uñas', price: 30000, durationMinutes: 60, depositRequired: false, depositAmount: 10000 },
    ]
    const form = { clientId: '1', employeeId: '2', serviceIds: [4], appointmentDate: '2026-12-11', startTime: '10:00', notes: '', depositAmount: '', depositMethod: 'TRANSFER' }

    it('suma solo el abono de los servicios que lo exigen', () => {
      expect(summarizeServices(withDeposit, [1, 4, 5, 6]).requiredDeposit).toBe(80000)
      expect(summarizeServices(withDeposit, [1, 6]).requiredDeposit).toBe(0)
    })

    it('usa el abono exigido si no se escribió otro valor', () => {
      expect(effectiveDeposit(form, 30000)).toBe(30000)
      expect(effectiveDeposit({ ...form, depositAmount: '40000' }, 30000)).toBe(40000)
    })

    it('no deja crear la cita con un abono menor al exigido', () => {
      expect(validateAppointmentForm(form, 30000)).toBeNull()
      expect(validateAppointmentForm({ ...form, depositAmount: '10000' }, 30000))
        .toBe('El abono no cubre el valor que exigen los servicios')
    })

    it('envía el abono solo cuando los servicios lo exigen', () => {
      expect(buildAppointmentPayload(form, 30000).deposit).toEqual({ amount: 30000, paymentMethod: 'TRANSFER' })
      expect(buildAppointmentPayload({ ...form, depositAmount: '35000', depositMethod: 'CASH' }, 30000).deposit)
        .toEqual({ amount: 35000, paymentMethod: 'CASH' })
      expect(buildAppointmentPayload({ ...form, depositAmount: '35000' }, 0).deposit).toBeUndefined()
    })
  })

  it('only offers employees who do every selected service (none marked = all)', () => {
    const ana = { id: 1, serviceIds: [] }
    const carlos = { id: 2, serviceIds: [1, 3] }
    const luis = { id: 3 }
    expect(employeeOffers(ana, [1, 2])).toBe(true)
    expect(employeeOffers(luis, [2])).toBe(true)
    expect(employeeOffers(carlos, [1, 3])).toBe(true)
    expect(employeeOffers(carlos, [1, 2])).toBe(false)
    expect(employeesForServices([ana, carlos, luis], [2]).map((e) => e.id)).toEqual([1, 3])
  })
})

describe('reschedule', () => {
  const apt = {
    id: 3, clientId: 7, employeeId: 2, appointmentDate: '2026-12-12', startTime: '10:00:00', notes: 'Alérgica',
    services: [{ catalogId: 11 }, { catalogId: 12 }],
  }

  it('keeps client, services and notes and sends the new slot', () => {
    expect(buildReschedulePayload(apt, { employeeId: '4', appointmentDate: '2026-12-13', startTime: '15:30' })).toEqual({
      clientId: 7, employeeId: 4, appointmentDate: '2026-12-13', startTime: '15:30', notes: 'Alérgica',
      services: [{ catalogId: 11 }, { catalogId: 12 }],
    })
  })

  it('detects when nothing changed', () => {
    expect(rescheduleChanged(apt, { employeeId: '2', appointmentDate: '2026-12-12', startTime: '10:00' })).toBe(false)
    expect(rescheduleChanged(apt, { employeeId: '2', appointmentDate: '2026-12-12', startTime: '10:30' })).toBe(true)
  })
})
