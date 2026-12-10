import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import toast from 'react-hot-toast'
import CashRegisterPage from '../CashRegisterPage'
import { useAuth } from '../../context/AuthContext'
import { cashService } from '../../services/cashService'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('../../services/cashService', () => ({
  cashService: { getOpen: vi.fn(), getAll: vi.fn(), getById: vi.fn(), open: vi.fn(), close: vi.fn() },
}))
vi.mock('react-hot-toast', () => ({ default: { success: vi.fn(), error: vi.fn() } }))

const notFound = { response: { status: 404 } }
const openRegister = {
  id: 12, status: 'OPEN', openingDate: '2026-12-09T08:00:00', openingAmount: 100000,
  totalPayments: 250000, totalExpenses: 30000, netResult: 220000, expectedCashAmount: 180000,
  payments: [], expenses: [],
}

describe('CashRegisterPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuth.mockReturnValue({ user: { companyId: 3 } })
    cashService.getAll.mockResolvedValue({ data: [] })
  })

  it('shows "Abrir caja" when there is no open register', async () => {
    cashService.getOpen.mockRejectedValue(notFound)
    renderWithProviders(<CashRegisterPage />)
    expect(await screen.findByText('Sin caja abierta')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Abrir caja/ })).toBeInTheDocument()
  })

  it('opens the register with the typed amount', async () => {
    cashService.getOpen.mockRejectedValue(notFound)
    cashService.open.mockResolvedValue({ data: openRegister })
    const user = userEvent.setup()
    renderWithProviders(<CashRegisterPage />)

    await user.click(await screen.findByRole('button', { name: /Abrir caja/ }))
    await user.type(screen.getByLabelText('Monto de apertura'), '150000')
    expect(screen.getByLabelText('Monto de apertura')).toHaveValue('150.000')
    await user.click(screen.getByRole('button', { name: 'Aceptar' }))

    await waitFor(() => expect(cashService.open).toHaveBeenCalledWith(3, { openingAmount: 150000 }))
    expect(toast.success).toHaveBeenCalledWith('Caja abierta')
  })

  it('refuses to open a second register if one is already open', async () => {
    cashService.getOpen
      .mockRejectedValueOnce(notFound) // carga inicial
      .mockResolvedValueOnce({ data: openRegister }) // verificación al abrir
    const user = userEvent.setup()
    renderWithProviders(<CashRegisterPage />)

    await user.click(await screen.findByRole('button', { name: /Abrir caja/ }))
    await user.type(screen.getByLabelText('Monto de apertura'), '1000')
    await user.click(screen.getByRole('button', { name: 'Aceptar' }))

    await waitFor(() => expect(toast.error).toHaveBeenCalledWith(expect.stringMatching(/Ya tienes una caja abierta/)))
    expect(cashService.open).not.toHaveBeenCalled()
    expect(await screen.findByLabelText('Monto de cierre (efectivo físico)')).toBeInTheDocument()
  })

  it('shows the open register totals', async () => {
    cashService.getOpen.mockResolvedValue({ data: openRegister })
    renderWithProviders(<CashRegisterPage />)
    expect(await screen.findByText('Caja abierta desde 2026-12-09 08:00')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Cerrar caja/ })).toBeInTheDocument()
  })

  it('closes the register showing the difference against expected cash', async () => {
    cashService.getOpen.mockResolvedValue({ data: openRegister })
    cashService.close.mockResolvedValue({ data: {} })
    const user = userEvent.setup()
    renderWithProviders(<CashRegisterPage />)

    await user.click(await screen.findByRole('button', { name: /Cerrar caja/ }))
    const input = screen.getByLabelText('Monto de cierre (efectivo físico)')
    await user.type(input, '170000')
    expect(input).toHaveValue('170.000')
    expect(screen.getByText(/Diferencia:/).textContent).toMatch(/-\$\s?10\.000/)

    const dialogButtons = screen.getAllByRole('button', { name: 'Cerrar caja' })
    await user.click(dialogButtons[dialogButtons.length - 1])

    await waitFor(() => expect(cashService.close).toHaveBeenCalledWith(3, 12, { closingAmount: 170000 }))
    expect(toast.success).toHaveBeenCalledWith('Caja cerrada')
  })

  it('computes the expected cash while the register is still open', async () => {
    // El backend solo llena expectedCashAmount al cerrar: con la caja abierta llega null.
    cashService.getOpen.mockResolvedValue({ data: {
      ...openRegister, expectedCashAmount: null, totalCashPayments: 25000, totalCashExpenses: 15000,
    } })
    const user = userEvent.setup()
    renderWithProviders(<CashRegisterPage />)

    await user.click(await screen.findByRole('button', { name: /Cerrar caja/ }))
    expect(screen.getByText(/Efectivo esperado:/).textContent).toMatch(/\$\s?110\.000/)
    await user.type(screen.getByLabelText('Monto de cierre (efectivo físico)'), '110000')
    expect(screen.getByText(/Diferencia:/).textContent).toMatch(/\$\s?0/)
  })

  it('does not close without an amount', async () => {
    cashService.getOpen.mockResolvedValue({ data: openRegister })
    const user = userEvent.setup()
    renderWithProviders(<CashRegisterPage />)

    await user.click(await screen.findByRole('button', { name: /Cerrar caja/ }))
    const dialogButtons = screen.getAllByRole('button', { name: 'Cerrar caja' })
    await user.click(dialogButtons[dialogButtons.length - 1])

    expect(cashService.close).not.toHaveBeenCalled()
  })

  it('shows the server error when closing fails', async () => {
    cashService.getOpen.mockResolvedValue({ data: openRegister })
    cashService.close.mockRejectedValue({ response: { data: { message: 'La caja ya fue cerrada' } } })
    const user = userEvent.setup()
    renderWithProviders(<CashRegisterPage />)

    await user.click(await screen.findByRole('button', { name: /Cerrar caja/ }))
    await user.type(screen.getByLabelText('Monto de cierre (efectivo físico)'), '1000')
    const dialogButtons = screen.getAllByRole('button', { name: 'Cerrar caja' })
    await user.click(dialogButtons[dialogButtons.length - 1])

    await waitFor(() => expect(toast.error).toHaveBeenCalledWith('La caja ya fue cerrada'))
  })

  it('recovers a register left open that the open endpoint did not return', async () => {
    cashService.getOpen.mockRejectedValue(notFound)
    cashService.getAll.mockResolvedValue({ data: [{ ...openRegister }] })
    cashService.getById.mockResolvedValue({ data: openRegister })
    renderWithProviders(<CashRegisterPage />)

    expect(await screen.findByText('Caja abierta desde 2026-12-09 08:00')).toBeInTheDocument()
    expect(cashService.getById).toHaveBeenCalledWith(3, 12)
  })

  it('warns when the history cannot be loaded', async () => {
    cashService.getOpen.mockRejectedValue(notFound)
    cashService.getAll.mockRejectedValue({ response: { data: { message: 'Sin permiso' } } })
    vi.spyOn(console, 'error').mockImplementation(() => {})
    renderWithProviders(<CashRegisterPage />)

    await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Sin permiso'))
  })
})
