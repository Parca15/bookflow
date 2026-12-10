import { describe, it, expect, vi, beforeEach } from 'vitest'
import { useState } from 'react'
import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route } from 'react-router-dom'
import PaymentModal from '../PaymentModal'
import { renderWithProviders } from '../../test/renderWithProviders'
import { useAuth } from '../../context/AuthContext'

vi.mock('react-hot-toast', () => ({ default: { success: vi.fn(), error: vi.fn() } }))
vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn(() => ({ user: { role: 'RECEPTIONIST' } })) }))

const appointment = { id: 42, clientId: 7, status: 'SCHEDULED', totalPrice: 100000 }
const clientMap = { 7: 'Laura Gómez' }

function Harness({ initialForm = { amount: '', paymentMethod: 'CASH', notes: '' }, ...props }) {
  const [form, setForm] = useState(initialForm)
  return (
    <>
      <PaymentModal
        isOpen
        onClose={vi.fn()}
        appointment={appointment}
        clientMap={clientMap}
        payments={[]}
        totalPaid={0}
        balance={100000}
        paymentForm={form}
        setPaymentForm={setForm}
        onPayment={vi.fn((e) => e.preventDefault())}
        saving={false}
        cashOpen={{ id: 1, status: 'OPEN' }}
        isPayFull={false}
        onOpenInvoice={vi.fn()}
        {...props}
      />
      <output data-testid="form">{JSON.stringify(form)}</output>
    </>
  )
}

const renderModal = (props) =>
  renderWithProviders(<Harness {...props} />, {
    route: '/calendar',
    path: '/calendar',
    extraRoutes: <Route path="/cash" element={<p>Página de caja</p>} />,
  })

const formState = () => JSON.parse(screen.getByTestId('form').textContent)

describe('PaymentModal', () => {
  beforeEach(() => vi.clearAllMocks())

  it('renders nothing without an appointment', () => {
    renderWithProviders(<PaymentModal isOpen appointment={null} />)
    expect(screen.queryByText(/Cita #/)).not.toBeInTheDocument()
  })

  it('shows the appointment summary and empty history', () => {
    renderModal()
    expect(screen.getByRole('heading', { name: /Cita #42 — Laura Gómez/ })).toBeInTheDocument()
    expect(screen.getByText('Sin pagos registrados aún.')).toBeInTheDocument()
    expect(screen.getByText('Saldo').nextSibling).toHaveTextContent('100.000')
  })

  it('formats the amount with thousand separators while typing', async () => {
    const user = userEvent.setup()
    renderModal()
    await user.type(screen.getByLabelText('Monto del abono'), '45000')
    expect(screen.getByLabelText('Monto del abono')).toHaveValue('45.000')
  })

  it('submits a partial payment with the chosen method and notes', async () => {
    const onPayment = vi.fn((e) => e.preventDefault())
    const user = userEvent.setup()
    renderModal({ onPayment })

    await user.type(screen.getByLabelText('Monto del abono'), '30000')
    await user.click(screen.getByRole('radio', { name: 'Transferencia' }))
    await user.type(screen.getByLabelText('Notas (opcional)'), 'Nequi')
    await user.click(screen.getByRole('button', { name: /Registrar abono/ }))

    expect(onPayment).toHaveBeenCalledTimes(1)
    expect(formState()).toEqual({ amount: '30.000', paymentMethod: 'TRANSFER', notes: 'Nequi' })
  })

  it('fills the whole balance with one tap and warns when the amount is too high', async () => {
    const user = userEvent.setup()
    renderModal()
    await user.click(screen.getByRole('button', { name: /Usar saldo completo/ }))
    expect(screen.getByLabelText('Monto del abono')).toHaveValue('100.000')

    await user.type(screen.getByLabelText('Monto del abono'), '0')
    expect(screen.getByText(/Supera el saldo pendiente/)).toBeInTheDocument()
  })

  it('labels the form for full payment', () => {
    renderModal({ isPayFull: true, initialForm: { amount: '100.000', paymentMethod: 'CASH', notes: '' } })
    expect(screen.getByLabelText('Monto a pagar')).toHaveValue('100.000')
    expect(screen.getByRole('button', { name: /Pagar completo/ })).toBeInTheDocument()
  })

  it('hides the form and asks to open the cash register when it is closed', () => {
    renderModal({ cashOpen: null })
    expect(screen.queryByLabelText('Monto del abono')).not.toBeInTheDocument()
    expect(screen.getByText('Abre la caja para poder registrar pagos.')).toBeInTheDocument()
  })

  it('shows the fully paid state without a form', () => {
    renderModal({ balance: 0, totalPaid: 100000 })
    expect(screen.getByText('Cita pagada completamente')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Registrar abono/ })).not.toBeInTheDocument()
  })

  it('does not allow payments on cancelled appointments', () => {
    renderModal({ appointment: { ...appointment, status: 'CANCELLED' } })
    expect(screen.queryByLabelText('Monto del abono')).not.toBeInTheDocument()
    expect(screen.queryByText('Abre la caja para poder registrar pagos.')).not.toBeInTheDocument()
  })

  it('shows the coupon discount in the summary', () => {
    renderModal({
      appointment: { ...appointment, couponCode: 'VERANO20', couponDiscountAmount: 20000 },
      balance: 80000,
    })
    expect(screen.getByText('Cupón VERANO20')).toBeInTheDocument()
    expect(screen.getByText('Total con descuento').nextSibling).toHaveTextContent('80.000')
  })

  it('lists previous payments with method, date and notes', () => {
    renderModal({
      payments: [
        { id: 1, amount: 20000, paymentMethod: 'CARD', paymentDate: '2026-12-09T10:15:30', notes: 'Abono' },
        { id: 2, amount: 10000, paymentMethod: 'CASH', paymentDate: '2026-12-09T11:00:00', notes: null },
      ],
      totalPaid: 30000,
      balance: 70000,
    })
    expect(screen.getByText('Tarjeta', { selector: 'p' })).toBeInTheDocument()
    expect(screen.getByText('2026-12-09 10:15 · Abono')).toBeInTheDocument()
    expect(screen.getByText('2026-12-09 11:00')).toBeInTheDocument()
  })

  it('opens the invoice and closes itself', async () => {
    const onClose = vi.fn()
    const onOpenInvoice = vi.fn()
    const user = userEvent.setup()
    renderModal({ onClose, onOpenInvoice })

    await user.click(screen.getByRole('button', { name: /Ver factura/ }))

    expect(onClose).toHaveBeenCalled()
    expect(onOpenInvoice).toHaveBeenCalledWith(appointment)
  })
})

describe('PaymentModal: anular pagos', () => {
  const paid = { id: 5, amount: 30000, paymentMethod: 'CASH', paymentDate: '2026-12-10T10:00:00' }
  const voided = { id: 6, amount: 20000, paymentMethod: 'CARD', paymentDate: '2026-12-10T11:00:00', voided: true, voidReason: 'Devolución' }

  it('solo un administrador ve "Anular" y debe escribir el motivo', async () => {
    useAuth.mockReturnValue({ user: { role: 'ADMIN', companyId: 3 } })
    const user = userEvent.setup()
    const onVoidPayment = vi.fn()
    renderModal({ payments: [paid, voided], onVoidPayment })
    expect(screen.getByText('Anulado')).toBeInTheDocument()
    expect(screen.getByText('Motivo: Devolución')).toBeInTheDocument()
    const buttons = screen.getAllByRole('button', { name: 'Anular' })
    expect(buttons).toHaveLength(1)
    await user.click(buttons[0])
    await user.type(screen.getByRole('textbox', { name: /Motivo/ }), 'Se devolvió el dinero')
    await user.click(screen.getByRole('button', { name: /Confirmar|Aceptar|Guardar/ }))
    expect(onVoidPayment).toHaveBeenCalledWith(paid, 'Se devolvió el dinero')
  })

  it('una recepcionista no ve "Anular"', () => {
    useAuth.mockReturnValue({ user: { role: 'RECEPTIONIST' } })
    renderModal({ payments: [paid], onVoidPayment: vi.fn() })
    expect(screen.queryByRole('button', { name: 'Anular' })).not.toBeInTheDocument()
  })
})
