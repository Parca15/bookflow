import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import toast from 'react-hot-toast'
import AppointmentsPage from '../AppointmentsPage'
import { useAuth } from '../../context/AuthContext'
import { appointmentService } from '../../services/appointmentService'
import { clientService } from '../../services/clientService'
import { employeeService } from '../../services/employeeService'
import { catalogService } from '../../services/catalogService'
import { renderWithProviders } from '../../test/renderWithProviders'
import { toLocalISODate } from '../../utils/format'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('react-hot-toast', () => ({ default: { success: vi.fn(), error: vi.fn() } }))
vi.mock('../../services/appointmentService', () => ({
  appointmentService: { getAll: vi.fn(), getRange: vi.fn(), create: vi.fn(), complete: vi.fn(), cancel: vi.fn() },
}))
vi.mock('../../services/clientService', () => ({ clientService: { getAll: vi.fn() } }))
vi.mock('../../services/employeeService', () => ({ employeeService: { getAll: vi.fn() } }))
vi.mock('../../services/catalogService', () => ({ catalogService: { getAll: vi.fn() } }))

const today = toLocalISODate()
const apt = { id: 42, clientId: 1, employeeId: 5, status: 'SCHEDULED', appointmentDate: today, startTime: '10:00:00', endTime: '11:00:00', totalPrice: 50000 }

const renderPage = async () => {
  renderWithProviders(<AppointmentsPage />)
  await screen.findByRole('heading', { name: 'Citas' })
}

describe('AppointmentsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuth.mockReturnValue({ user: { companyId: 3 } })
    appointmentService.getRange.mockResolvedValue({ data: [apt] })
    clientService.getAll.mockResolvedValue({ data: [{ id: 1, fullName: 'Laura Gómez' }] })
    employeeService.getAll.mockResolvedValue({ data: [{ id: 5, name: 'Camila', position: 'Estilista', status: 'ACTIVE' }] })
    catalogService.getAll.mockResolvedValue({ data: [{ id: 10, name: 'Corte', price: 25000, durationMinutes: 30, status: 'ACTIVE' }] })
  })

  it('shows this week\'s appointments in the calendar', async () => {
    await renderPage()
    expect(screen.getAllByText('Laura Gómez').length).toBeGreaterThan(0)
  })

  it('creates an appointment from the "Nueva cita" button', async () => {
    appointmentService.create.mockResolvedValue({ data: {} })
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: /Nueva cita/ }))
    await user.selectOptions(screen.getByLabelText('Cliente'), '1')
    await user.selectOptions(screen.getByLabelText('Empleado'), '5')
    await user.click(screen.getByRole('button', { name: /Corte/ }))
    await user.click(screen.getByRole('button', { name: /Crear cita/ }))

    await waitFor(() => expect(appointmentService.create).toHaveBeenCalledWith(3, {
      clientId: 1, employeeId: 5, appointmentDate: today, startTime: '09:00', notes: null, services: [{ catalogId: 10 }],
    }))
    expect(toast.success).toHaveBeenCalledWith('Cita creada')
  })

  it('asks for an employee before creating appointments', async () => {
    employeeService.getAll.mockResolvedValue({ data: [] })
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: /Nueva cita/ }))

    expect(toast.error).toHaveBeenCalledWith('Primero registra un empleado con horario')
  })

  it('completes an appointment from its detail', async () => {
    appointmentService.complete.mockResolvedValue({})
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getAllByText('Laura Gómez')[0])
    await user.click(await screen.findByRole('button', { name: /Completar/ }))

    await waitFor(() => expect(appointmentService.complete).toHaveBeenCalledWith(3, 42))
    expect(toast.success).toHaveBeenCalledWith('Cita actualizada')
  })

  it('only asks for the appointments of the visible week', async () => {
    await renderPage()
    expect(appointmentService.getAll).not.toHaveBeenCalled()
    const [companyId, from, to] = appointmentService.getRange.mock.calls[0]
    expect(companyId).toBe(3)
    expect(from <= today && today <= to).toBe(true)
    const days = (new Date(to) - new Date(from)) / 86400000
    expect(days).toBe(6)
  })
})
