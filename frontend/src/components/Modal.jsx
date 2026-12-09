import { useEffect, useRef } from 'react'
import { X } from 'lucide-react'
import { motion, AnimatePresence } from 'motion/react'

export default function Modal({ isOpen, onClose, title, children, maxWidth = 'max-w-md', closeLabel = 'Cerrar modal' }) {
  const modalRef = useRef(null)
  const previousFocusRef = useRef(null)

  // onClose suele ser una función nueva en cada render (flecha inline). La guardamos en
  // un ref para que el efecto solo corra al abrir/cerrar; si dependiera de onClose,
  // el foco saltaría al primer botón con cada tecla que se escribe en el formulario.
  const onCloseRef = useRef(onClose)
  onCloseRef.current = onClose

  useEffect(() => {
    const handleEscape = (e) => {
      if (e.key === 'Escape') onCloseRef.current?.()
    }
    if (isOpen) {
      previousFocusRef.current = document.activeElement
      document.addEventListener('keydown', handleEscape)
      document.body.style.overflow = 'hidden'

      // Focus trap
      const modal = modalRef.current
      if (modal) {
        const getFocusable = () => modal.querySelectorAll(
          'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'
        )
        // Con mouse/teclado enfocamos el primer campo para escribir de una vez. En pantallas
        // táctiles no, para que el teclado del celular no tape el formulario al abrirlo.
        const initial = getFocusable()
        const finePointer = typeof window.matchMedia !== 'function' || window.matchMedia('(pointer: fine)').matches
        const firstField = finePointer
          ? Array.from(initial).find((el) => el.matches('input:not([type="hidden"]):not([readonly]), select, textarea'))
          : null
        ;(firstField || initial[0])?.focus()

        const handleTab = (e) => {
          if (e.key !== 'Tab') return

          const focusableElements = getFocusable()
          if (focusableElements.length === 0) return
          const firstElement = focusableElements[0]
          const lastElement = focusableElements[focusableElements.length - 1]

          if (e.shiftKey) {
            if (document.activeElement === firstElement) {
              e.preventDefault()
              lastElement.focus()
            }
          } else {
            if (document.activeElement === lastElement) {
              e.preventDefault()
              firstElement.focus()
            }
          }
        }

        modal.addEventListener('keydown', handleTab)
        return () => {
          modal.removeEventListener('keydown', handleTab)
          document.removeEventListener('keydown', handleEscape)
          document.body.style.overflow = ''
          if (previousFocusRef.current) {
            previousFocusRef.current.focus()
          }
        }
      }
    }
    return () => {
      document.removeEventListener('keydown', handleEscape)
      document.body.style.overflow = ''
    }
  }, [isOpen])

  return (
    <AnimatePresence>
      {isOpen && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-3"
          onClick={(e) => e.target === e.currentTarget && onCloseRef.current?.()}
          role="dialog"
          aria-modal="true"
          aria-labelledby="modal-title"
        >
          <motion.div
            ref={modalRef}
            initial={{ opacity: 0, scale: 0.95, y: 16 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.95, y: 16 }}
            transition={{ type: 'spring', bounce: 0, duration: 0.3 }}
            className={`bg-[var(--apple-card)] rounded-2xl border border-apple-border p-5 sm:p-6 w-full max-h-[92vh] overflow-y-auto overscroll-contain ${maxWidth}`}
          >
            <div className="flex items-center justify-between mb-4">
              <h3 id="modal-title" className="font-semibold text-lg">{title}</h3>
              <button
                type="button"
                onClick={onClose}
                className="p-2 -mr-2 rounded-lg hover:bg-apple-hover transition-colors"
                aria-label={closeLabel}
              >
                <X size={20} />
              </button>
            </div>
            {children}
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}
