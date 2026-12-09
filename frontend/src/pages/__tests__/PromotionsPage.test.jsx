import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor, fireEvent, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import toast from 'react-hot-toast'
import PromotionsPage from '../PromotionsPage'
import { useAuth } from '../../context/AuthContext'
import { promotionService } from '../../services/promotionService'
import { catalogService } from '../../services/catalogService'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('react-hot-toast', () => {
  const t = vi.fn()
  t.success = vi.fn()
  t.error = vi.fn()
  return { default: t }
})
vi.mock('../../services/promotionService', () => ({
  promotionService: { getAll: vi.fn(), create: vi.fn(), update: vi.fn(), deactivate: vi.fn(), getByCode: vi.fn() },
}))
vi.mock('../../services/catalogService', () => ({ catalogService: { getAll: vi.fn() } }))

const active = {
  id: 1, name: 'Verano', type: 'COUPON', status: 'ACTIVE', discountType: 'PERCENTAGE', discountValue: 20,
  code: 'VERANO20', startDate: '2026-12-01T00:00:00', endDate: '2026-12-31T23:59:00',
  maxUses: 10, usedCount: 4, services: [{ serviceId: 10, serviceName: 'Corte' }],
}
const inactive = { ...active, id: 2, name: 'Invierno', status: 'INACTIVE', code: null, maxUses: null, services: [] }

const renderPage = async () => {
  renderWithProviders(<PromotionsPage />)
  await screen.findByRole('heading', { name: 'Promociones' })
}

describe('PromotionsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuth.mockReturnValue({ user: { companyId: 3 } })
    promotionService.getAll.mockResolvedValue({ data: [active, inactive] })
    catalogService.getAll.mockResolvedValue({
      data: [
        { id: 10, name: 'Corte', price: 25000, status: 'ACTIVE' },
        { id: 11, name: 'Tinte', price: 80000, status: 'INACTIVE' },
      ],
    })
  })

  it('shows only active promotions by default and all on demand', async () => {
    const user = userEvent.setup()
    await renderPage()

    expect(screen.getByText('1 activas de 2')).toBeInTheDocument()
    expect(screen.getByText('Verano')).toBeInTheDocument()
    expect(screen.queryByText('Invierno')).not.toBeInTheDocument()
    expect(screen.getByText('-20%')).toBeInTheDocument()
    expect(screen.getByText('🎟️ Usos: 4/10')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Todas' }))
    expect(screen.getByText('Invierno')).toBeInTheDocument()
  })

  it('shows an empty state when there are no promotions', async () => {
    promotionService.getAll.mockResolvedValue({ data: [] })
    await renderPage()
    expect(screen.getByText(/No hay promociones activas/)).toBeInTheDocument()
  })

  it('shows an error when promotions cannot be loaded', async () => {
    promotionService.getAll.mockRejectedValue(new Error('500'))
    await renderPage()
    expect(toast.error).toHaveBeenCalledWith('Error al cargar promociones')
  })

  it('creates a promotion with the form values', async () => {
    promotionService.create.mockResolvedValue({ data: {} })
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: /Nueva promoción/ }))
    await user.type(screen.getByLabelText('Nombre'), 'Navidad')
    await user.selectOptions(screen.getByLabelText('Tipo de descuento'), 'FIXED')
    await user.type(screen.getByLabelText('Valor del descuento'), '10000')
    await user.type(screen.getByLabelText('Código (opcional)'), 'navidad')
    fireEvent.change(screen.getByLabelText('Inicio'), { target: { value: '2026-12-20T00:00' } })
    fireEvent.change(screen.getByLabelText('Fin'), { target: { value: '2026-12-26T00:00' } })
    await user.click(screen.getByRole('button', { name: /Corte/ }))
    // El servicio inactivo no se puede elegir
    expect(screen.getByRole('button', { name: /Tinte/ })).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Crear' }))

    await waitFor(() => expect(promotionService.create).toHaveBeenCalledWith(3, expect.objectContaining({
      name: 'Navidad', type: 'DISCOUNT', discountType: 'FIXED', discountValue: 10000, code: 'NAVIDAD',
      startDate: '2026-12-20T00:00', endDate: '2026-12-26T00:00', serviceIds: [10],
    })))
    expect(toast.success).toHaveBeenCalledWith('Promoción creada')
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Crear' })).not.toBeInTheDocument())
  })

  it('validates that the end date is after the start date', async () => {
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: /Nueva promoción/ }))
    await user.type(screen.getByLabelText('Nombre'), 'Mal fechada')
    await user.type(screen.getByLabelText('Valor del descuento'), '5')
    fireEvent.change(screen.getByLabelText('Inicio'), { target: { value: '2026-12-20T00:00' } })
    fireEvent.change(screen.getByLabelText('Fin'), { target: { value: '2026-12-19T00:00' } })
    await user.click(screen.getByRole('button', { name: 'Crear' }))

    expect(toast.error).toHaveBeenCalledWith('La fecha fin debe ser mayor a la inicio')
    expect(promotionService.create).not.toHaveBeenCalled()
  })

  it('edits an existing promotion', async () => {
    promotionService.update.mockResolvedValue({ data: {} })
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: /Editar/ }))
    expect(screen.getByRole('heading', { name: 'Editar promoción' })).toBeInTheDocument()
    expect(screen.getByLabelText('Nombre')).toHaveValue('Verano')
    expect(screen.getByLabelText('Código (opcional)')).toHaveValue('VERANO20')
    expect(screen.getByRole('button', { name: /Corte/ })).toHaveAttribute('aria-pressed', 'true')

    await user.clear(screen.getByLabelText('Nombre'))
    await user.type(screen.getByLabelText('Nombre'), 'Verano extendido')
    await user.click(screen.getByRole('button', { name: 'Actualizar' }))

    await waitFor(() => expect(promotionService.update).toHaveBeenCalledWith(3, 1, expect.objectContaining({
      name: 'Verano extendido', code: 'VERANO20', maxUses: 10, serviceIds: [10],
    })))
    expect(toast.success).toHaveBeenCalledWith('Promoción actualizada')
  })

  it('starts a new promotion with an empty form after editing another', async () => {
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: /Editar/ }))
    await user.click(screen.getByRole('button', { name: 'Cerrar' }))
    await user.click(screen.getByRole('button', { name: /Nueva promoción/ }))

    expect(screen.getByLabelText('Nombre')).toHaveValue('')
    expect(screen.getByLabelText('Inicio')).not.toHaveValue('2026-12-01T00:00')
  })

  it('deactivates a promotion after confirmation', async () => {
    promotionService.deactivate.mockResolvedValue({})
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: 'Desactivar' }))

    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByText('¿Desactivar "Verano"?')).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Desactivar' }))
    await waitFor(() => expect(promotionService.deactivate).toHaveBeenCalledWith(3, 1))
    expect(toast.success).toHaveBeenCalledWith('Promoción desactivada')
  })

  it('does nothing when deactivation is not confirmed', async () => {
    const user = userEvent.setup()
    await renderPage()

    await user.click(screen.getByRole('button', { name: 'Desactivar' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Cancelar' }))

    expect(promotionService.deactivate).not.toHaveBeenCalled()
  })

  it('looks up a coupon by code', async () => {
    promotionService.getByCode.mockResolvedValue({ data: active })
    const user = userEvent.setup()
    await renderPage()

    await user.type(screen.getByPlaceholderText('Validar cupón por código...'), ' VERANO20 ')
    await user.click(screen.getByRole('button', { name: 'Buscar' }))

    await waitFor(() => expect(promotionService.getByCode).toHaveBeenCalledWith(3, 'VERANO20'))
    expect(await screen.findByText('-20% · Cupón')).toBeInTheDocument()
  })

  it('tells the user when a coupon does not exist', async () => {
    promotionService.getByCode.mockRejectedValue({ response: { status: 404 } })
    const user = userEvent.setup()
    await renderPage()

    await user.type(screen.getByPlaceholderText('Validar cupón por código...'), 'NOEXISTE')
    await user.click(screen.getByRole('button', { name: 'Buscar' }))

    await waitFor(() => expect(toast).toHaveBeenCalledWith('No existe cupón con ese código'))
  })
})
