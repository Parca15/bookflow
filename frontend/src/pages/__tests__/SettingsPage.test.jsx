import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import toast from 'react-hot-toast'
import SettingsPage from '../SettingsPage'
import { useAuth } from '../../context/AuthContext'
import { settingsService } from '../../services/settingsService'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('react-hot-toast', () => {
  const t = vi.fn()
  t.success = vi.fn()
  t.error = vi.fn()
  return { default: t }
})
vi.mock('../../services/settingsService', () => ({
  settingsService: {
    getBusiness: vi.fn(),
    updateBusiness: vi.fn(),
    getWhatsapp: vi.fn(),
    updateWhatsapp: vi.fn(),
    connectWhatsapp: vi.fn(),
    whatsappStatus: vi.fn(),
    disconnectWhatsapp: vi.fn(),
    sendTest: vi.fn(),
    einvoiceStatus: vi.fn(),
    getEInvoice: vi.fn(),
    updateEInvoice: vi.fn(),
  },
}))

const business = {
  companyId: 3, businessName: 'Barbería Sol', email: 'sol@barberia.com', phone: '3000000000',
  whatsappNumber: null, address: 'Calle 1 #2-3', businessHours: null, description: null, logoDataUrl: null,
}

const whatsapp = {
  serverConfigured: true, inboundConfigured: true, provider: 'NONE', status: 'DISCONNECTED',
  connectedNumber: null, enabled: false, notifyCreated: true, notifyRescheduled: true,
  notifyCancelled: true, notifyEmployee: true, remindClient: true, remindEmployee: true, reminderHoursBefore: 24, botEnabled: true,
}

const einvoice = {
  serverProvider: 'MATIAS', serverConfigured: true, requiresAccountId: true, enabled: false,
  documentKind: 'INVOICE', providerAccountId: null, resolutionNumber: null, prefix: null,
  rangeFrom: null, rangeTo: null, nextNumber: null, resolutionValidTo: null, vatResponsible: false,
  vatRate: 19, sendEmail: true, posTerminal: null, companyDocumentType: 'NIT', companyDocumentNumber: '900123456',
}

describe('SettingsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuth.mockReturnValue({ user: { companyId: 3, role: 'ADMIN' } })
    settingsService.getBusiness.mockResolvedValue({ data: business })
    settingsService.getWhatsapp.mockResolvedValue({ data: whatsapp })
    settingsService.getEInvoice.mockResolvedValue({ data: einvoice })
  })

  it('loads and saves the business profile', async () => {
    settingsService.updateBusiness.mockImplementation((data) => Promise.resolve({ data: { ...business, ...data } }))
    const user = userEvent.setup()
    renderWithProviders(<SettingsPage />)

    const name = await screen.findByLabelText('Nombre del negocio')
    expect(name).toHaveValue('Barbería Sol')

    await user.type(screen.getByLabelText('WhatsApp de contacto'), '3001234567')
    await user.click(screen.getByRole('button', { name: 'Guardar datos' }))

    await waitFor(() => expect(settingsService.updateBusiness).toHaveBeenCalledWith(
      expect.objectContaining({ businessName: 'Barbería Sol', whatsappNumber: '3001234567', address: 'Calle 1 #2-3' }),
    ))
    expect(toast.success).toHaveBeenCalledWith('Datos del negocio guardados')
  })

  it('shows the QR after pressing connect', async () => {
    settingsService.connectWhatsapp.mockResolvedValue({
      data: { status: 'CONNECTING', qrBase64: 'data:image/png;base64,AAA', pairingCode: 'WZYEH1YY' },
    })
    const user = userEvent.setup()
    renderWithProviders(<SettingsPage />)

    await user.click(await screen.findByRole('button', { name: /Conectar WhatsApp/ }))

    expect(await screen.findByAltText('Código QR para vincular WhatsApp')).toHaveAttribute('src', 'data:image/png;base64,AAA')
    expect(screen.getByText('WZYEH1YY')).toBeInTheDocument()
    expect(screen.getByText('Esperando que escanees el QR')).toBeInTheDocument()
  })

  it('warns when the WhatsApp server is not configured', async () => {
    settingsService.getWhatsapp.mockResolvedValue({ data: { ...whatsapp, serverConfigured: false } })
    renderWithProviders(<SettingsPage />)

    expect(await screen.findByText(/servidor de WhatsApp todavía no está configurado/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Conectar WhatsApp/ })).toBeDisabled()
  })

  it('saves the reminder preferences', async () => {
    settingsService.updateWhatsapp.mockImplementation((data) => Promise.resolve({ data: { ...whatsapp, ...data } }))
    const user = userEvent.setup()
    renderWithProviders(<SettingsPage />)

    await user.click(await screen.findByLabelText(/Enviar avisos por WhatsApp/))
    await user.click(screen.getByLabelText(/Recordatorio al profesional/))
    await user.click(screen.getByLabelText(/Avisar al profesional de sus citas/))
    await user.selectOptions(screen.getByLabelText('Enviar recordatorio'), '3')
    await user.click(screen.getByRole('button', { name: 'Guardar avisos' }))

    await waitFor(() => expect(settingsService.updateWhatsapp).toHaveBeenCalledWith(
      expect.objectContaining({ enabled: true, remindEmployee: false, notifyEmployee: false, reminderHoursBefore: 3 }),
    ))
  })

  it('hides WhatsApp settings from non-admin users', async () => {
    useAuth.mockReturnValue({ user: { companyId: 3, role: 'RECEPTIONIST' } })
    renderWithProviders(<SettingsPage />)

    expect(await screen.findByLabelText('Nombre del negocio')).toBeDisabled()
    expect(settingsService.getWhatsapp).not.toHaveBeenCalled()
    expect(screen.queryByText('Avisos automáticos')).not.toBeInTheDocument()
  })

  it('guarda la resolución de facturación electrónica', async () => {
    settingsService.updateEInvoice.mockImplementation((data) => Promise.resolve({ data: { ...einvoice, ...data } }))
    const user = userEvent.setup()
    renderWithProviders(<SettingsPage />)

    await screen.findByText('Facturación electrónica DIAN')
    expect(screen.getByText('900123456')).toBeInTheDocument()

    await user.click(screen.getByLabelText('Emitir facturas electrónicas'))
    await user.click(screen.getByRole('button', { name: 'Guardar facturación' }))
    expect(toast.error).toHaveBeenCalledWith('Falta el identificador del negocio en el proveedor')
    expect(settingsService.updateEInvoice).not.toHaveBeenCalled()

    await user.type(screen.getByLabelText('Identificador del negocio en el proveedor'), 'abc-123')
    await user.type(screen.getByLabelText('Número de resolución DIAN'), '18760000001')
    await user.type(screen.getByLabelText('Prefijo'), 'fe')
    await user.type(screen.getByLabelText('Rango desde'), '1')
    await user.type(screen.getByLabelText('Rango hasta'), '5000')
    await user.click(screen.getByRole('button', { name: 'Guardar facturación' }))

    await waitFor(() => expect(settingsService.updateEInvoice).toHaveBeenCalledWith(expect.objectContaining({
      enabled: true, providerAccountId: 'abc-123', resolutionNumber: '18760000001',
      prefix: 'FE', rangeFrom: 1, rangeTo: 5000, nextNumber: null,
    })))
    expect(toast.success).toHaveBeenCalledWith('Facturación electrónica guardada')
  })
})
