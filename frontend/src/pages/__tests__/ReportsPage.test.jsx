import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import ReportsPage from '../ReportsPage'
import { useAuth } from '../../context/AuthContext'
import { reportService } from '../../services/reportService'
import { companyService } from '../../services/companyService'
import { renderWithProviders } from '../../test/renderWithProviders'
import { toLocalISODate } from '../../utils/format'
import { shiftDate } from '../reportHelpers'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('react-hot-toast', () => ({ default: { success: vi.fn(), error: vi.fn() } }))
vi.mock('html2pdf.js', () => ({ default: vi.fn() }))
vi.mock('../../services/reportService', () => ({ reportService: { getDaily: vi.fn(), getMonthly: vi.fn(), getRatings: vi.fn(() => Promise.resolve({ data: { average: 0, count: 0, byEmployee: [], recent: [] } })) } }))
vi.mock('../../services/companyService', () => ({ companyService: { getById: vi.fn() } }))

const user = { companyId: 3 }
const report = {
  totalAppointments: 5, completedAppointments: 3, cancelledAppointments: 1,
  totalPayments: 300000, totalExpenses: 50000, netResult: 250000,
  cashPayments: 200000, cardPayments: 100000,
  topServices: [{ serviceName: 'Corte', count: 4, revenue: 100000 }],
}

describe('ReportsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuth.mockReturnValue({ user })
    reportService.getDaily.mockResolvedValue({ data: report })
    reportService.getMonthly.mockResolvedValue({ data: report })
    companyService.getById.mockResolvedValue({ data: { name: 'Salón' } })
  })

  it('loads today\'s daily report using the local date', async () => {
    renderWithProviders(<ReportsPage />)
    await screen.findByRole('heading', { name: 'Reportes' })
    expect(reportService.getDaily).toHaveBeenCalledWith(3, toLocalISODate())
  })

  it('moves to the previous and next day', async () => {
    const u = userEvent.setup()
    renderWithProviders(<ReportsPage />)
    await screen.findByRole('heading', { name: 'Reportes' })
    const today = toLocalISODate()

    await u.click(screen.getByRole('button', { name: 'Día anterior' }))
    await waitFor(() => expect(reportService.getDaily).toHaveBeenLastCalledWith(3, shiftDate(today, -1)))

    await u.click(screen.getByRole('button', { name: 'Día siguiente' }))
    await waitFor(() => expect(reportService.getDaily).toHaveBeenLastCalledWith(3, today))
  })

  it('switches to the monthly view and navigates months', async () => {
    const u = userEvent.setup()
    renderWithProviders(<ReportsPage />)
    await screen.findByRole('heading', { name: 'Reportes' })
    const now = new Date()

    await u.click(screen.getByRole('button', { name: 'Mensual' }))
    await waitFor(() => expect(reportService.getMonthly).toHaveBeenCalledWith(3, now.getFullYear(), now.getMonth() + 1))

    await u.click(screen.getByRole('button', { name: 'Mes siguiente' }))
    const next = new Date(now.getFullYear(), now.getMonth() + 1, 1)
    await waitFor(() => expect(reportService.getMonthly).toHaveBeenLastCalledWith(3, next.getFullYear(), next.getMonth() + 1))
  })
})
