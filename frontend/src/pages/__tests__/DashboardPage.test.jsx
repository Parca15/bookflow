import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen } from '@testing-library/react'
import DashboardPage from '../DashboardPage'
import { useAuth } from '../../context/AuthContext'
import { reportService } from '../../services/reportService'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('../../services/reportService', () => ({ reportService: { getDashboard: vi.fn() } }))

const base = {
  todayPayments: 0, todayAppointments: 0, todayNetResult: 0,
  cashPayments: 0, cardPayments: 0, transferPayments: 0, otherPayments: 0,
  totalExpenses: 0, todayAppointmentsList: [], cashRegister: null,
}

describe('DashboardPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuth.mockReturnValue({ user: { companyId: 3, fullName: 'Ana Pérez' } })
  })

  it('shows only the essentials of the day, with friendly empty states', async () => {
    reportService.getDashboard.mockResolvedValue({ data: base })
    renderWithProviders(<DashboardPage />)

    expect(await screen.findByText(/, Ana$/)).toBeInTheDocument()
    expect(screen.getByText('Ingresos hoy')).toBeInTheDocument()
    expect(screen.getByText('Citas hoy')).toBeInTheDocument()
    expect(screen.getByText('Cerrada')).toBeInTheDocument()
    expect(screen.getByText('Aún no hay pagos ni gastos hoy')).toBeInTheDocument()
    expect(screen.getByText('No hay citas para hoy todavía')).toBeInTheDocument()
    // Lo mensual vive en Reportes
    expect(screen.queryByText('Resumen mensual')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Reportes/ })).toHaveAttribute('href', '/reports')
  })

  it('lists only the payment methods that had money and the net of the day', async () => {
    reportService.getDashboard.mockResolvedValue({
      data: {
        ...base, todayPayments: 80000, cashPayments: 50000, transferPayments: 30000,
        totalExpenses: 10000, todayNetResult: 70000,
        cashRegister: { status: 'OPEN', netResult: 40000 },
      },
    })
    renderWithProviders(<DashboardPage />)

    expect(await screen.findByText('Efectivo')).toBeInTheDocument()
    expect(screen.getByText('Transferencia')).toBeInTheDocument()
    expect(screen.queryByText('Tarjeta')).not.toBeInTheDocument()
    expect(screen.getByText('Gastos')).toBeInTheDocument()
    expect(screen.getByText('Neto')).toBeInTheDocument()
    expect(screen.getByText('Abierta')).toBeInTheDocument()
  })
})
