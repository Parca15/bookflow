import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route } from 'react-router-dom'
import toast from 'react-hot-toast'
import DayPanel from '../DayPanel'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('react-hot-toast', () => ({ default: { success: vi.fn(), error: vi.fn() } }))

const appointmentService = { complete: vi.fn(), cancel: vi.fn() }
const selectedDate = new Date(2026, 11, 9)
const scheduled = {
  id: 1, clientId: 7, status: 'SCHEDULED', appointmentDate: '2026-12-09', startTime: '09:00:00', totalPrice: 50000,
  services: [{ catalogName: 'Corte' }, { catalogName: 'Barba' }],
}

const renderPanel = (props = {}) => {
  const handlers = {
    onOpenCreateForm: vi.fn(),
    onStatusChange: vi.fn(),
    onOpenPaymentModal: vi.fn(),
    onOpenInvoiceModal: vi.fn(),
    onOpenCouponModal: vi.fn(),
  }
  renderWithProviders(
    <DayPanel
      selectedDate={selectedDate}
      selectedDayApts={[scheduled]}
      clientMap={{ 7: 'Laura Gómez' }}
      cashOpen={{ id: 1, status: 'OPEN' }}
      paidAppointments={new Set()}
      appointmentService={appointmentService}
      {...handlers}
      {...props}
    />,
    { route: '/calendar', path: '/calendar', extraRoutes: <Route path="/cash" element={<p>Página de caja</p>} /> }
  )
  return handlers
}

describe('DayPanel', () => {
  beforeEach(() => vi.clearAllMocks())

  it('shows an empty state with a button to create an appointment', async () => {
    const user = userEvent.setup()
    const { onOpenCreateForm } = renderPanel({ selectedDayApts: [] })
    expect(screen.getByText('No hay citas este día')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Nueva cita/ }))
    expect(onOpenCreateForm).toHaveBeenCalledWith(selectedDate)
  })

  it('lists the appointments of the day with client, time, services and price', () => {
    renderPanel()
    expect(screen.getByText('1 cita')).toBeInTheDocument()
    expect(screen.getByText('Laura Gómez')).toBeInTheDocument()
    expect(screen.getByText('09:00')).toBeInTheDocument()
    expect(screen.getByText('Corte')).toBeInTheDocument()
    expect(screen.getByText('Barba')).toBeInTheDocument()
    expect(screen.getByText('Programada')).toBeInTheDocument()
  })

  it('falls back to the client id when the name is unknown', () => {
    renderPanel({ clientMap: {} })
    expect(screen.getByText('Cliente #7')).toBeInTheDocument()
  })

  it('completes and cancels scheduled appointments', async () => {
    const user = userEvent.setup()
    const { onStatusChange } = renderPanel()
    await user.click(screen.getByRole('button', { name: /Completar/ }))
    expect(onStatusChange).toHaveBeenCalledWith(scheduled, appointmentService.complete)
    await user.click(screen.getByRole('button', { name: /Cancelar/ }))
    // Cancelar pide confirmación antes de llamar al servicio
    expect(onStatusChange).toHaveBeenCalledTimes(1)
    expect(screen.getByText('¿Cancelar la cita de Laura Gómez a las 09:00?')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Sí, cancelar cita' }))
    expect(onStatusChange).toHaveBeenCalledWith(scheduled, appointmentService.cancel)
  })

  it('does not cancel when the confirmation is dismissed', async () => {
    const user = userEvent.setup()
    const { onStatusChange } = renderPanel()
    await user.click(screen.getByRole('button', { name: /^Cancelar$/ }))
    const dialog = screen.getByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: /^Cancelar$/ }))
    expect(onStatusChange).not.toHaveBeenCalled()
  })

  it('marks fully paid appointments', () => {
    renderPanel({ paidAppointments: new Set([1]) })
    expect(screen.getByText('Pagada')).toBeInTheDocument()
  })

  it('opens the payment modal for full and partial payments', async () => {
    const user = userEvent.setup()
    const { onOpenPaymentModal } = renderPanel()
    await user.click(screen.getByRole('button', { name: /Pagar/ }))
    expect(onOpenPaymentModal).toHaveBeenCalledWith(scheduled, true)
    await user.click(screen.getByRole('button', { name: /Abonar/ }))
    expect(onOpenPaymentModal).toHaveBeenCalledWith(scheduled, false)
  })

  it('sends the user to the cash page when paying with the register closed', async () => {
    const user = userEvent.setup()
    const { onOpenPaymentModal } = renderPanel({ cashOpen: null })
    await user.click(screen.getByRole('button', { name: /Pagar/ }))
    expect(onOpenPaymentModal).not.toHaveBeenCalled()
    expect(toast.error).toHaveBeenCalledWith('Debes abrir caja para registrar pagos')
    expect(screen.getByText('Página de caja')).toBeInTheDocument()
  })

  it('hides payment buttons for paid, cancelled or free appointments', () => {
    renderPanel({
      selectedDayApts: [
        { ...scheduled, id: 1 },
        { ...scheduled, id: 2, status: 'CANCELLED' },
        { ...scheduled, id: 3, totalPrice: 0 },
      ],
      paidAppointments: new Set([1]),
    })
    expect(screen.getByText('3 citas')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Pagar/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Abonar/ })).not.toBeInTheDocument()
    // La cancelada no muestra factura; las otras dos sí
    expect(screen.getAllByRole('button', { name: /Factura/ })).toHaveLength(2)
  })

  it('shows the applied coupon code and opens the coupon modal', async () => {
    const user = userEvent.setup()
    const apt = { ...scheduled, promotionId: 3, couponCode: 'VERANO20' }
    const { onOpenCouponModal } = renderPanel({ selectedDayApts: [apt] })
    await user.click(screen.getByRole('button', { name: /Cupón: VERANO20/ }))
    expect(onOpenCouponModal).toHaveBeenCalledWith(apt)
  })

  it('offers neither Completar nor Cancelar for completed appointments', () => {
    renderPanel({ selectedDayApts: [{ ...scheduled, status: 'COMPLETED' }] })
    expect(screen.queryByRole('button', { name: /Completar/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Cancelar/ })).not.toBeInTheDocument()
  })

  it('does not offer Completar before the appointment starts', () => {
    renderPanel({ selectedDayApts: [{ ...scheduled, appointmentDate: '2999-01-01' }] })
    expect(screen.queryByRole('button', { name: /Completar/ })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Cancelar/ })).toBeInTheDocument()
  })

  it('does not offer Cancelar once there is a payment or a deposit', () => {
    renderPanel({
      selectedDayApts: [
        { ...scheduled, id: 1, totalPaid: 10000 },
        { ...scheduled, id: 2, status: 'COMPLETED' },
      ],
      paidAppointments: new Set([2]),
    })
    expect(screen.queryByRole('button', { name: /Cancelar/ })).not.toBeInTheDocument()
    expect(screen.getAllByText('Tiene pagos o abonos: ya no se puede cancelar.')).toHaveLength(2)
  })

  it('opens the reschedule form for a scheduled appointment', async () => {
    const user = userEvent.setup()
    const onOpenReschedule = vi.fn()
    renderPanel({ onOpenReschedule })
    await user.click(screen.getByRole('button', { name: /Cambiar fecha u hora/ }))
    expect(onOpenReschedule).toHaveBeenCalledWith(scheduled)
  })

  it('an employee only gets the complete action', () => {
    renderPanel({ onOpenReschedule: vi.fn(), canManage: false })
    expect(screen.queryByRole('button', { name: /Cambiar fecha u hora/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Cancelar/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Pagar/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Nueva cita/ })).not.toBeInTheDocument()
  })
})
