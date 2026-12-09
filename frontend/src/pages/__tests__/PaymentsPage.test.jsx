import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import PaymentsPage from '../PaymentsPage'
import { useAuth } from '../../context/AuthContext'
import { appointmentService } from '../../services/appointmentService'
import { clientService } from '../../services/clientService'
import { cashService } from '../../services/cashService'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('react-hot-toast', () => ({ default: { success: vi.fn(), error: vi.fn() } }))
vi.mock('../../services/appointmentService', () => ({
  appointmentService: { getAll: vi.fn(), getPaymentsPage: vi.fn() },
}))
vi.mock('../../services/clientService', () => ({ clientService: { getAll: vi.fn() } }))
vi.mock('../../services/cashService', () => ({ cashService: { getOpen: vi.fn() } }))
vi.mock('../../services/paymentService', () => ({
  paymentService: { create: vi.fn(), getByAppointment: vi.fn(), getTotalPaid: vi.fn(), getBalance: vi.fn() },
}))

const owing = {
  id: 7, clientId: 1, status: 'COMPLETED', appointmentDate: '2026-12-01', startTime: '10:00:00',
  totalPrice: 50000, totalPaid: 20000, balance: 30000, services: [],
}

const page = (content, totalElements, totalPages) => ({ data: { content, totalElements, totalPages } })

describe('PaymentsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuth.mockReturnValue({ user: { companyId: 3 } })
    clientService.getAll.mockResolvedValue({ data: [{ id: 1, fullName: 'Laura Gómez' }] })
    cashService.getOpen.mockResolvedValue({ data: { id: 1, status: 'OPEN' } })
    appointmentService.getPaymentsPage.mockResolvedValue(page([owing], 30, 2))
  })

  it('asks the server only for one page of appointments that still owe money', async () => {
    renderWithProviders(<PaymentsPage />)
    expect(await screen.findByText('30 citas pendientes de pago')).toBeInTheDocument()
    expect(screen.getByText('Laura Gómez')).toBeInTheDocument()
    expect(appointmentService.getPaymentsPage).toHaveBeenCalledWith(3, 'payable', 0, 24)
    expect(appointmentService.getAll).not.toHaveBeenCalled()
  })

  it('loads the next page and other filters from the server', async () => {
    const user = userEvent.setup()
    renderWithProviders(<PaymentsPage />)
    await screen.findByText('30 citas pendientes de pago')

    await user.click(screen.getByRole('button', { name: '2' }))
    await waitFor(() => expect(appointmentService.getPaymentsPage).toHaveBeenCalledWith(3, 'payable', 1, 24))

    await user.click(screen.getByRole('button', { name: 'Todas' }))
    await waitFor(() => expect(appointmentService.getPaymentsPage).toHaveBeenCalledWith(3, 'all', 0, 24))
    // El contador del encabezado sigue siendo el de las citas por pagar
    expect(screen.getByText('30 citas pendientes de pago')).toBeInTheDocument()
  })

  it('shows "Ver pagos" for an appointment that is already paid', async () => {
    appointmentService.getPaymentsPage.mockResolvedValue(page([{ ...owing, totalPaid: 50000, balance: 0 }], 1, 1))
    renderWithProviders(<PaymentsPage />)
    expect(await screen.findByRole('button', { name: 'Ver pagos' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Abonar/ })).not.toBeInTheDocument()
  })
})
