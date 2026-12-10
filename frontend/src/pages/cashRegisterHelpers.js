import { DollarSign, CreditCard, ArrowRightLeft, CircleDollarSign } from 'lucide-react'
export { fmt, methodLabels } from '../utils/format'

export const methodIcons = {
  CASH: DollarSign,
  CARD: CreditCard,
  TRANSFER: ArrowRightLeft,
  OTHER: CircleDollarSign,
}

/**
 * Efectivo que debería haber en la caja: apertura + pagos en efectivo - gastos en efectivo.
 * Mientras la caja está abierta el backend no trae expectedCashAmount (se fija al cerrar),
 * así que se calcula aquí con la misma fórmula.
 */
export const expectedCash = (cashRegister) => {
  if (!cashRegister) return 0
  if (cashRegister.expectedCashAmount != null) return Number(cashRegister.expectedCashAmount)
  return Number(cashRegister.openingAmount || 0)
    + Number(cashRegister.totalCashPayments || 0)
    - Number(cashRegister.totalCashExpenses || 0)
}
