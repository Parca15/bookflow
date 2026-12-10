import { describe, it, expect, vi, beforeEach } from 'vitest'
import api from '../api'
import { appointmentService } from '../appointmentService'
import { paymentService } from '../paymentService'
import { cashService } from '../cashService'
import { promotionService } from '../promotionService'
import { reportService } from '../reportService'
import { expenseService } from '../expenseService'
import { invoiceService } from '../invoiceService'

vi.mock('../api', () => ({
  default: { get: vi.fn(), post: vi.fn(), put: vi.fn(), patch: vi.fn(), delete: vi.fn() },
}))

// [descripción, llamada, método HTTP, argumentos esperados]
const cases = [
  ['appointments: list by date', () => appointmentService.getAll(3, '2026-12-09'), 'get',
    ['/api/v1/appointments/company/3', { params: { appointmentDate: '2026-12-09' } }]],
  ['appointments: get by id', () => appointmentService.getById(3, 42), 'get', ['/api/v1/appointments/company/3/42']],
  ['appointments: create', () => appointmentService.create(3, { a: 1 }), 'post', ['/api/v1/appointments/company/3', { a: 1 }]],
  ['appointments: update', () => appointmentService.update(3, 42, { a: 1 }), 'put', ['/api/v1/appointments/company/3/42', { a: 1 }]],
  ['appointments: complete', () => appointmentService.complete(3, 42), 'patch', ['/api/v1/appointments/company/3/42/complete']],
  ['appointments: cancel', () => appointmentService.cancel(3, 42), 'patch', ['/api/v1/appointments/company/3/42/cancel']],
  ['appointments: apply coupon', () => appointmentService.applyCoupon(3, 42, 'VERANO'), 'post',
    ['/api/v1/appointments/company/3/42/coupon', { code: 'VERANO' }]],
  ['appointments: remove coupon', () => appointmentService.removeCoupon(3, 42), 'delete', ['/api/v1/appointments/company/3/42/coupon']],

  ['payments: create', () => paymentService.create(3, 42, { amount: 1 }), 'post',
    ['/api/v1/companies/3/payments/appointment/42', { amount: 1 }]],
  ['payments: by appointment', () => paymentService.getByAppointment(3, 42), 'get', ['/api/v1/companies/3/payments/appointment/42']],
  ['payments: total paid', () => paymentService.getTotalPaid(3, 42), 'get', ['/api/v1/companies/3/payments/appointment/42/total']],
  ['payments: balance', () => paymentService.getBalance(3, 42), 'get', ['/api/v1/companies/3/payments/appointment/42/balance']],

  ['cash: open register', () => cashService.getOpen(3), 'get', ['/api/v1/companies/3/cash-registers/open']],
  ['cash: history', () => cashService.getAll(3), 'get', ['/api/v1/companies/3/cash-registers']],
  ['cash: open', () => cashService.open(3, { openingAmount: 1 }), 'post', ['/api/v1/companies/3/cash-registers', { openingAmount: 1 }]],
  ['cash: close', () => cashService.close(3, 12, { closingAmount: 1 }), 'put',
    ['/api/v1/companies/3/cash-registers/12/close', { closingAmount: 1 }]],

  ['promotions: list', () => promotionService.getAll(3), 'get', ['/api/v1/companies/3/promotions']],
  ['promotions: by code is URL-encoded', () => promotionService.getByCode(3, 'A B/1'), 'get',
    ['/api/v1/companies/3/promotions/code/A%20B%2F1']],
  ['promotions: deactivate', () => promotionService.deactivate(3, 1), 'patch', ['/api/v1/companies/3/promotions/1/deactivate']],

  ['reports: daily', () => reportService.getDaily(3, '2026-12-09'), 'get', ['/api/v1/companies/3/reports/daily?date=2026-12-09']],
  ['reports: monthly', () => reportService.getMonthly(3, 2026, 12), 'get', ['/api/v1/companies/3/reports/monthly?year=2026&month=12']],
  ['reports: dashboard', () => reportService.getDashboard(3), 'get', ['/api/v1/companies/3/reports/dashboard']],

  ['expenses: create', () => expenseService.create(3, { amount: 1 }), 'post', ['/api/v1/companies/3/expenses', { amount: 1 }]],
  ['expenses: by cash register', () => expenseService.getByCashRegister(3, 12), 'get',
    ['/api/v1/companies/3/expenses/cash-register/12']],

  ['invoices: from appointment', () => invoiceService.createFromAppointment(3, 42), 'post',
    ['/api/v1/companies/3/invoices/appointment/42']],
  ['invoices: cancel', () => invoiceService.cancel(3, 5), 'patch', ['/api/v1/companies/3/invoices/5/cancel']],
]

describe('API services', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    for (const m of ['get', 'post', 'put', 'patch', 'delete']) api[m].mockResolvedValue({ data: 'ok' })
  })

  it.each(cases)('%s', async (_name, call, method, args) => {
    const res = await call()
    expect(api[method]).toHaveBeenCalledWith(...args)
    expect(res).toEqual({ data: 'ok' })
  })
})

describe('cashService.getOpen sin caja abierta', () => {
  it('convierte el 204 en un error 404 para las pantallas', async () => {
    api.get.mockResolvedValue({ status: 204, data: '' })
    await expect(cashService.getOpen(3)).rejects.toMatchObject({ response: { status: 404 } })
  })
})
