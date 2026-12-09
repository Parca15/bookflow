import { useCallback, useRef, useState } from 'react'
import ConfirmDialog from '../components/ConfirmDialog'

// Reemplazo de window.confirm con el diálogo de la app.
// Uso: const [confirm, confirmDialog] = useConfirm()
//      if (!(await confirm({ message: '¿Seguro?', danger: true }))) return
//      ...y renderizar {confirmDialog} en el JSX.
export default function useConfirm() {
  const [options, setOptions] = useState(null)
  const resolverRef = useRef(null)

  const confirm = useCallback((opts) => {
    const normalized = typeof opts === 'string' ? { message: opts } : opts
    return new Promise((resolve) => {
      resolverRef.current = resolve
      setOptions(normalized)
    })
  }, [])

  const settle = (value) => {
    resolverRef.current?.(value)
    resolverRef.current = null
    setOptions(null)
  }

  const dialog = (
    <ConfirmDialog
      isOpen={!!options}
      onClose={() => settle(false)}
      onConfirm={() => settle(true)}
      title={options?.title}
      message={options?.message}
      confirmText={options?.confirmText}
      danger={options?.danger}
    />
  )

  return [confirm, dialog]
}
