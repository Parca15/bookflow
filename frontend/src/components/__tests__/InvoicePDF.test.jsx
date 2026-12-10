import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import toast from 'react-hot-toast'
import InvoicePDF from '../InvoicePDF'
import { invoiceService } from '../../services/invoiceService'
import { settingsService } from '../../services/settingsService'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('react-hot-toast', () => {
  const t = vi.fn()
  t.success = vi.fn()
  t.error = vi.fn()
  return { default: t }
})
vi.mock('../../utils/pdf', () => ({ downloadPdf: vi.fn() }))
vi.mock('../../services/invoiceService', () => ({
  invoiceService: { getByAppointment: vi.fn(), emitElectronic: vi.fn() },
}))
vi.mock('../../services/settingsService', () => ({
  settingsService: { einvoiceStatus: vi.fn() },
}))

const props = {
  appointment: { id: 55 },
  client: { fullName: 'Ana Pérez' },
  company: { id: 3, businessName: 'Barbería Sol', documentNumber: '900123456' },
  services: [{ catalogName: 'Corte', price: 50000 }],
  payments: [],
  totalPaid: 50000,
  balance: 0,
  onClose: vi.fn(),
}

describe('InvoicePDF', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('no muestra nada de la DIAN si el negocio no factura electrónicamente', async () => {
    settingsService.einvoiceStatus.mockResolvedValue({ data: { enabled: false, ready: false } })
    renderWithProviders(<InvoicePDF {...props} />)
    await waitFor(() => expect(settingsService.einvoiceStatus).toHaveBeenCalled())
    expect(screen.queryByRole('button', { name: /DIAN/ })).not.toBeInTheDocument()
    expect(invoiceService.getByAppointment).not.toHaveBeenCalled()
  })

  it('envía a la DIAN y muestra el CUFE', async () => {
    settingsService.einvoiceStatus.mockResolvedValue({ data: { enabled: true, ready: true, documentKind: 'INVOICE' } })
    invoiceService.getByAppointment.mockRejectedValue({ response: { status: 404 } })
    invoiceService.emitElectronic.mockResolvedValue({
      data: { einvoiceStatus: 'ACCEPTED', einvoiceKind: 'INVOICE', einvoiceNumber: 'FE10', einvoiceKey: 'cufe-abc', einvoicePdfUrl: 'https://x/fe10.pdf' },
    })
    const user = userEvent.setup()
    renderWithProviders(<InvoicePDF {...props} />)

    await user.click(await screen.findByRole('button', { name: 'Enviar a la DIAN' }))

    expect(invoiceService.emitElectronic).toHaveBeenCalledWith(3, 55)
    expect(await screen.findByText('cufe-abc')).toBeInTheDocument()
    expect(screen.getByText('FACTURA ELECTRÓNICA DE VENTA')).toBeInTheDocument()
    expect(screen.getByText('FE10')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /representación gráfica/ })).toHaveAttribute('href', 'https://x/fe10.pdf')
    expect(toast.success).toHaveBeenCalledWith('La DIAN validó la factura')
  })

  it('muestra el motivo del rechazo y permite reintentar', async () => {
    settingsService.einvoiceStatus.mockResolvedValue({ data: { enabled: true, ready: true, documentKind: 'POS' } })
    invoiceService.getByAppointment.mockResolvedValue({
      data: { einvoiceStatus: 'REJECTED', einvoiceKind: 'POS', einvoiceMessage: 'Regla FAD06' },
    })
    renderWithProviders(<InvoicePDF {...props} />)

    expect(await screen.findByText('Regla FAD06')).toBeInTheDocument()
    expect(screen.getByText('Rechazada por la DIAN')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Reintentar envío' })).toBeEnabled()
  })
})
