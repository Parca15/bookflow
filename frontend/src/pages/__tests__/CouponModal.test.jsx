import { describe, it, expect, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import CouponModal from '../CouponModal'

const appointment = { id: 8, totalPrice: 50000 }

describe('CouponModal', () => {
  it('renders nothing when closed', () => {
    const { container } = render(<CouponModal isOpen={false} appointment={appointment} />)
    expect(container).toBeEmptyDOMElement()
  })

  it('applies a trimmed coupon code', async () => {
    const onApplyCoupon = vi.fn()
    const user = userEvent.setup()
    render(<CouponModal isOpen appointment={appointment} onApplyCoupon={onApplyCoupon} onClose={vi.fn()} />)

    await user.type(screen.getByLabelText('Código de cupón'), '  VERANO20 ')
    await user.click(screen.getByRole('button', { name: /Aplicar cupón/ }))

    expect(onApplyCoupon).toHaveBeenCalledWith('VERANO20')
  })

  it('does not apply an empty code', async () => {
    const onApplyCoupon = vi.fn()
    const user = userEvent.setup()
    render(<CouponModal isOpen appointment={appointment} onApplyCoupon={onApplyCoupon} onClose={vi.fn()} />)

    await user.click(screen.getByRole('button', { name: /Aplicar cupón/ }))

    expect(onApplyCoupon).not.toHaveBeenCalled()
  })

  it('shows the applied coupon and the discounted total', () => {
    render(
      <CouponModal
        isOpen
        appointment={{ ...appointment, promotionId: 3, couponCode: 'VERANO20', couponDiscountAmount: 10000 }}
        onClose={vi.fn()}
      />
    )
    expect(screen.getByText('Cupón VERANO20 aplicado')).toBeInTheDocument()
    expect(screen.getByText('Total con descuento').nextSibling).toHaveTextContent('40.000')
    expect(screen.queryByLabelText('Código de cupón')).not.toBeInTheDocument()
  })

  it('never shows a negative total when the discount exceeds the price', () => {
    render(
      <CouponModal
        isOpen
        appointment={{ ...appointment, promotionId: 3, couponCode: 'TODO', couponDiscountAmount: 90000 }}
        onClose={vi.fn()}
      />
    )
    expect(screen.getByText('Total con descuento').nextSibling).toHaveTextContent(/\$\s?0$/)
  })

  it('removes an applied coupon', async () => {
    const onRemoveCoupon = vi.fn()
    const user = userEvent.setup()
    render(
      <CouponModal
        isOpen
        appointment={{ ...appointment, promotionId: 3, couponCode: 'VERANO20', couponDiscountAmount: 10000 }}
        onRemoveCoupon={onRemoveCoupon}
        onClose={vi.fn()}
      />
    )
    await user.click(screen.getByRole('button', { name: 'Quitar cupón' }))
    expect(onRemoveCoupon).toHaveBeenCalled()
  })

  it('disables actions while saving', () => {
    render(<CouponModal isOpen appointment={appointment} saving onClose={vi.fn()} />)
    expect(screen.getByRole('button', { name: /Aplicando/ })).toBeDisabled()
    expect(screen.getByLabelText('Código de cupón')).toBeDisabled()
  })
})
