import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, within } from '@testing-library/react'
import DashboardPage from '../DashboardPage'
import { useAuth } from '../../context/AuthContext'
import { reportService } from '../../services/reportService'
import { appointmentService } from '../../services/appointmentService'
import { employeeService } from '../../services/employeeService'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('../../services/reportService', () => ({ reportService: { getDashboard: vi.fn() } }))
vi.mock('../../services/appointmentService', () => ({ appointmentService: { getRange: vi.fn() } }))
vi.mock('../../services/employeeService', () => ({ employeeService: { getAll: vi.fn() } }))
vi.mock('../../services/settingsService', () => ({
  settingsService: { getHandoffs: vi.fn(() => Promise.resolve({ data: [] })), releaseHandoff: vi.fn() },
}))

const base = {
  todayPayments: 0, todayAppointments: 0, todayNetResult: 0,
  cashPayments: 0, cardPayments: 0, transferPayments: 0, otherPayments: 0,
  totalExpenses: 0, todayAppointmentsList: [], cashRegister: null,
}

describe('DashboardPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuth.mockReturnValue({ user: { companyId: 3, fullName: 'Ana Pérez' } })
    employeeService.getAll.mockResolvedValue({ data: [] })
    appointmentService.getRange.mockResolvedValue({ data: [] })
  })

  it('shows the essentials of the day with friendly empty states', async () => {
    reportService.getDashboard.mockResolvedValue({ data: base })
    renderWithProviders(<DashboardPage />)

    expect(await screen.findByText(/, Ana$/)).toBeInTheDocument()
    expect(screen.getByText('Ingresos de hoy')).toBeInTheDocument()
    expect(screen.getByText('Por cobrar')).toBeInTheDocument()
    expect(screen.getByText('Cerrada')).toBeInTheDocument()
    expect(screen.getByText(/Todavía no hay pagos ni gastos hoy/)).toBeInTheDocument()
    expect(await screen.findByText('Un día en blanco.')).toBeInTheDocument()
    expect(screen.queryByText('Resumen mensual')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Reportes/ })).toHaveAttribute('href', '/reports')
    expect(appointmentService.getRange).toHaveBeenCalledWith(3, expect.any(String), expect.any(String))
  })

  it('puts each appointment in its employee lane and sums what is left to collect', async () => {
    reportService.getDashboard.mockResolvedValue({
      data: {
        ...base, todayPayments: 80000, cashPayments: 50000, transferPayments: 30000,
        totalExpenses: 10000, todayNetResult: 70000, todayAppointments: 2,
        cashRegister: { status: 'OPEN', netResult: 40000 },
        todayAppointmentsList: [{ id: 1, clientName: 'Laura Gómez' }, { id: 2, clientName: 'Carlos Ruiz' }],
      },
    })
    employeeService.getAll.mockResolvedValue({ data: [
      { id: 7, name: 'Mateo Díaz', status: 'ACTIVE' },
      { id: 8, name: 'Sofía Ríos', status: 'ACTIVE' },
    ] })
    appointmentService.getRange.mockResolvedValue({ data: [
      { id: 1, clientId: 11, employeeId: 7, startTime: '09:00:00', endTime: '10:00:00', status: 'COMPLETED', totalPrice: 45000, balance: 0 },
      { id: 2, clientId: 12, employeeId: 7, startTime: '15:00:00', endTime: '16:00:00', status: 'SCHEDULED', totalPrice: 110000, balance: 110000 },
    ] })
    renderWithProviders(<DashboardPage />)

    const lane = await screen.findByRole('group', { name: 'Citas de Mateo Díaz' })
    expect(within(lane).getAllByText('Laura Gómez').length).toBeGreaterThan(0)
    expect(within(lane).getAllByText('Carlos Ruiz').length).toBeGreaterThan(0)
    expect(screen.getByRole('group', { name: 'Estado de Sofía Ríos' })).toHaveTextContent('Libre todo el día')
    expect(screen.getByText('Abierta')).toBeInTheDocument()
    expect(screen.getByText('Transferencia')).toBeInTheDocument()
    expect(screen.queryByText('Tarjeta')).not.toBeInTheDocument()
    expect(screen.getByText(/por cobrar de las citas de hoy/)).toBeInTheDocument()
    expect(screen.getByRole('progressbar', { name: 'Porcentaje cobrado hoy' })).toHaveAttribute('aria-valuenow', '42')
  })
})
