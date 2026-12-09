import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import toast from 'react-hot-toast'
import CalendarPage from '../CalendarPage'
import { useAuth } from '../../context/AuthContext'
import { appointmentService } from '../../services/appointmentService'
import { clientService } from '../../services/clientService'
import { employeeService } from '../../services/employeeService'
import { catalogService } from '../../services/catalogService'
import { paymentService } from '../../services/paymentService'
import { companyService } from '../../services/companyService'
import { cashService } from '../../services/cashService'
import { renderWithProviders } from '../../test/renderWithProviders'
import { toLocalISODate } from '../../utils/format'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('react-hot-toast', () => ({ default: { success: vi.fn(), error: vi.fn() } }))
vi.mock('../../components/InvoicePDF', () => ({ default: () => <div>Factura abierta</div> }))
vi.mock('../../services/appointmentService', () => ({
  appointmentService: {
    getAll: vi.fn(), getRange: vi.fn(), getById: vi.fn(), create: vi.fn(), complete: vi.fn(), cancel: vi.fn(),
    applyCoupon: vi.fn(), removeCoupon: vi.fn(),
  },
}))
vi.mock('../../services/clientService', () => ({ clientService: { getAll: vi.fn() } }))
vi.mock('../../services/employeeService', () => ({ employeeService: { getAll: vi.fn() } }))
vi.mock('../../services/catalogService', () => ({ catalogService: { getAll: vi.fn() } }))
vi.mock('../../services/companyService', () => ({ companyService: { getById: vi.fn() } }))
vi.mock('../../services/cashService', () => ({ cashService: { getOpen: vi.fn() } }))
vi.mock('../../services/paymentService', () => ({
  paymentService: { create: vi.fn(), getByAppointment: vi.fn(), getTotalPaid: vi.fn(), getBalance: vi.fn() },
}))

const today = toLocalISODate()
const appointment = {
  id: 42, clientId: 1, employeeId: 5, status: 'SCHEDULED', appointmentDate: today,
  startTime: '10:00:00', totalPrice: 100000, totalPaid: 0, balance: 100000, services: [{ catalogName: 'Corte' }],
}

const setupData = ({ appointments = [appointment], cashOpen = { id: 1, status: 'OPEN' }, clients, employees, catalog } = {}) => {
  appointmentService.getRange.mockResolvedValue({ data: appointments })
  clientService.getAll.mockResolvedValue({ data: clients ?? [{ id: 1, fullName: 'Laura Gómez' }] })
  employeeService.getAll.mockResolvedValue({
    data: employees ?? [
      { id: 5, name: 'Camila', position: 'Estilista', status: 'ACTIVE' },
      { id: 6, name: 'Retirado', position: 'Barbero', status: 'INACTIVE' },
    ],
  })
  catalogService.getAll.mockResolvedValue({
    data: catalog ?? [
      { id: 10, name: 'Corte', price: 25000, durationMinutes: 30, status: 'ACTIVE' },
      { id: 11, name: 'Viejo', price: 1, durationMinutes: 5, status: 'INACTIVE' },
    ],
  })
  companyService.getById.mockResolvedValue({ data: { id: 3, name: 'Salón' } })
  if (cashOpen) cashService.getOpen.mockResolvedValue({ data: cashOpen })
  else cashService.getOpen.mockRejectedValue({ response: { status: 404 } })
  paymentService.getBalance.mockResolvedValue({ data: 100000 })
  paymentService.getByAppointment.mockResolvedValue({ data: [] })
  paymentService.getTotalPaid.mockResolvedValue({ data: 0 })
}

const renderPage = async () => {
  const utils = renderWithProviders(<CalendarPage />, { route: '/calendar' })
  await screen.findByRole('heading', { name: 'Calendario' })
  return utils
}

describe('CalendarPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuth.mockReturnValue({ user: { companyId: 3 } })
  })

  it('loads the data and shows today\'s appointments', async () => {
    setupData()
    await renderPage()
    expect(screen.getByText('Laura Gómez')).toBeInTheDocument()
    // Solo pide las citas del mes visible y no pide el saldo cita por cita
    expect(appointmentService.getAll).not.toHaveBeenCalled()
    const [companyId, from, to] = appointmentService.getRange.mock.calls[0]
    expect(companyId).toBe(3)
    expect(from <= today && today <= to).toBe(true)
    expect(paymentService.getBalance).not.toHaveBeenCalled()
  })

  it('falls back to asking each balance when the server does not send it', async () => {
    const { balance, totalPaid, ...legacy } = appointment
    setupData({ appointments: [legacy] })
    await renderPage()
    await waitFor(() => expect(paymentService.getBalance).toHaveBeenCalledWith(3, 42))
  })

  it('creates an appointment with only active employees and services', async () => {
    setupData({ appointments: [] })
    appointmentService.create.mockResolvedValue({ data: { id: 99 } })
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getAllByRole('button', { name: /Nueva cita/ })[0])
    expect(screen.queryByRole('option', { name: /Retirado/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Viejo/ })).not.toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Cliente'), '1')
    await user.selectOptions(screen.getByLabelText('Empleado'), '5')
    await user.click(screen.getByRole('button', { name: /Corte/ }))
    await user.type(screen.getByLabelText('Notas (opcional)'), '  Primera vez ')
    await user.click(screen.getByRole('button', { name: /Crear cita/ }))

    await waitFor(() => expect(appointmentService.create).toHaveBeenCalledWith(3, {
      clientId: 1, employeeId: 5, appointmentDate: today, startTime: '09:00',
      notes: 'Primera vez', services: [{ catalogId: 10 }],
    }))
    expect(toast.success).toHaveBeenCalledWith('Cita creada')
    await waitFor(() => expect(screen.queryByRole('button', { name: /Crear cita/ })).not.toBeInTheDocument())
    expect(appointmentService.getRange).toHaveBeenCalledTimes(2)
  })

  it('keeps the form open and shows the server error when creation fails', async () => {
    setupData({ appointments: [] })
    appointmentService.create.mockRejectedValue({ response: { data: { message: 'El empleado no está disponible' } } })
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getAllByRole('button', { name: /Nueva cita/ })[0])
    await user.selectOptions(screen.getByLabelText('Cliente'), '1')
    await user.selectOptions(screen.getByLabelText('Empleado'), '5')
    await user.click(screen.getByRole('button', { name: /Corte/ }))
    await user.click(screen.getByRole('button', { name: /Crear cita/ }))

    await waitFor(() => expect(toast.error).toHaveBeenCalledWith('El empleado no está disponible'))
    expect(screen.getByRole('button', { name: /Crear cita/ })).toBeEnabled()
  })

  it('asks to register a client before creating appointments', async () => {
    setupData({ appointments: [], clients: [] })
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getAllByRole('button', { name: /Nueva cita/ })[0])

    expect(toast.error).toHaveBeenCalledWith('Primero registra un cliente')
    expect(screen.queryByLabelText('Cliente')).not.toBeInTheDocument()
  })

  it('registers a full payment and refreshes the balance', async () => {
    setupData()
    paymentService.create.mockResolvedValue({ data: { id: 1 } })
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: /Pagar/ }))
    const amount = await screen.findByLabelText('Monto a pagar')
    await waitFor(() => expect(amount).toHaveValue('100.000'))

    paymentService.getBalance.mockResolvedValue({ data: 0 })
    paymentService.getTotalPaid.mockResolvedValue({ data: 100000 })
    paymentService.getByAppointment.mockResolvedValue({
      data: [{ id: 1, amount: 100000, paymentMethod: 'CARD', paymentDate: `${today}T10:30:00` }],
    })
    await user.selectOptions(screen.getByLabelText('Método'), 'CARD')
    await user.click(screen.getByRole('button', { name: /Pagar completo/ }))

    await waitFor(() => expect(paymentService.create).toHaveBeenCalledWith(3, 42, {
      amount: 100000, paymentMethod: 'CARD', notes: null,
    }))
    expect(toast.success).toHaveBeenCalledWith('Pago registrado')
    expect(await screen.findByText('Cita pagada completamente')).toBeInTheDocument()
  })

  it('rejects a payment without a valid amount', async () => {
    setupData()
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: /Abonar/ }))
    const amount = await screen.findByLabelText('Monto del abono')
    await user.type(amount, '0')
    await user.click(screen.getByRole('button', { name: /Registrar abono/ }))

    expect(toast.error).toHaveBeenCalledWith('Ingresa un monto válido')
    expect(paymentService.create).not.toHaveBeenCalled()
  })

  it('applies a coupon to an appointment', async () => {
    setupData()
    appointmentService.getById.mockResolvedValue({ data: appointment })
    appointmentService.applyCoupon.mockResolvedValue({
      data: { ...appointment, promotionId: 7, couponCode: 'VERANO20', couponDiscountAmount: 20000 },
    })
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: /^Cupón$/ }))
    await user.type(await screen.findByLabelText('Código de cupón'), 'VERANO20')
    await user.click(screen.getByRole('button', { name: /Aplicar cupón/ }))

    await waitFor(() => expect(appointmentService.applyCoupon).toHaveBeenCalledWith(3, 42, 'VERANO20'))
    expect(toast.success).toHaveBeenCalledWith('Cupón aplicado')
    expect(await screen.findByText('Cupón VERANO20 aplicado')).toBeInTheDocument()
  })

  it('completes an appointment', async () => {
    setupData()
    appointmentService.complete.mockResolvedValue({})
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: /Completar/ }))

    await waitFor(() => expect(appointmentService.complete).toHaveBeenCalledWith(3, 42))
    expect(toast.success).toHaveBeenCalledWith('Estado actualizado')
  })

  it('opens the invoice for an appointment', async () => {
    setupData()
    const user = userEvent.setup()
    await renderPage()

    const card = screen.getByText('Laura Gómez').closest('div')
    await user.click(within(card.parentElement).getByRole('button', { name: /Factura/ }))

    expect(await screen.findByText('Factura abierta')).toBeInTheDocument()
  })
})
