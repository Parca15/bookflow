import { describe, it, expect, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import useConfirm from '../useConfirm'

function Harness({ onResult }) {
  const [confirm, dialog] = useConfirm()
  return (
    <>
      <button onClick={async () => onResult(await confirm({ message: '¿Seguro?', confirmText: 'Sí' }))}>Acción</button>
      {dialog}
    </>
  )
}

describe('useConfirm', () => {
  it('resolves true when the user confirms', async () => {
    const onResult = vi.fn()
    const user = userEvent.setup()
    render(<Harness onResult={onResult} />)
    await user.click(screen.getByRole('button', { name: 'Acción' }))
    expect(screen.getByText('¿Seguro?')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Sí' }))
    expect(onResult).toHaveBeenCalledWith(true)
  })

  it('resolves false when the user cancels', async () => {
    const onResult = vi.fn()
    const user = userEvent.setup()
    render(<Harness onResult={onResult} />)
    await user.click(screen.getByRole('button', { name: 'Acción' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Cancelar' }))
    expect(onResult).toHaveBeenCalledWith(false)
  })
})
