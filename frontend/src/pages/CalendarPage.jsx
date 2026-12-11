import { useState, useEffect, useRef } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useCachedServices } from '../services/useCachedServices'
import { useAuth } from '../context/AuthContext'
import { useQueryClient } from '@tanstack/react-query'
import { appointmentService } from '../services/appointmentService'
import { paymentService } from '../services/paymentService'
import { cashService } from '../services/cashService'
import InvoicePDF from '../components/InvoicePDF'
import LoadingSpinner from '../components/LoadingSpinner'
import CalendarGrid from './CalendarGrid'
import DayPanel from './DayPanel'
import CreateAppointmentModal from './CreateAppointmentModal'
import PaymentModal from './PaymentModal'
import CouponModal from './CouponModal'
import RescheduleModal from './RescheduleModal'
import { clientName } from './calendarHelpers'
import {
  emptyAppointmentForm,
  toggleId,
  summarizeServices,
  validateAppointmentForm,
  buildAppointmentPayload,
  missingSetupMessage,
  buildReschedulePayload,
} from './appointmentForm'
import { formatNumberWithDots, parseFormattedNumber, toLocalISODate } from '../utils/format'
import { ChevronLeft, ChevronRight, Plus } from 'lucide-react'
import toast from 'react-hot-toast'
import { startOfMonth, endOfMonth, startOfWeek, endOfWeek, eachDayOfInterval, format, addMonths, isSameMonth } from 'date-fns'
import { es } from 'date-fns/locale'

export default function CalendarPage() {
  const { user } = useAuth()
  const cachedApi = useCachedServices()
  const queryClient = useQueryClient()

  const [currentDate, setCurrentDate] = useState(new Date())
  const [selectedDate, setSelectedDate] = useState(new Date())
  const [appointments, setAppointments] = useState([])
  const [clients, setClients] = useState([])
  const [employees, setEmployees] = useState([])
  const [catalog, setCatalog] = useState([])
  const [company, setCompany] = useState(null)
  const [cashOpen, setCashOpen] = useState(null)
  const [loading, setLoading] = useState(true)

  const [clientMap, setClientMap] = useState({})
  const [employeeMap, setEmployeeMap] = useState({})

  const [showCreateForm, setShowCreateForm] = useState(false)
  const [savingCreate, setSavingCreate] = useState(false)
  const [showPaymentModal, setShowPaymentModal] = useState(false)
  const [showCouponModal, setShowCouponModal] = useState(false)
  const [showInvoiceModal, setShowInvoiceModal] = useState(false)
  const [selectedAppointment, setSelectedAppointment] = useState(null)
  const [isPayFull, setIsPayFull] = useState(false)
  const [savingCoupon, setSavingCoupon] = useState(false)
  const [rescheduleApt, setRescheduleApt] = useState(null)
  const [savingReschedule, setSavingReschedule] = useState(false)
  // El rol Empleado solo ve sus citas y puede completarlas; no cobra, cancela ni mueve citas.
  const canManage = user.role !== 'EMPLOYEE'

  const todayStr = toLocalISODate()
  const [createForm, setCreateForm] = useState(() => emptyAppointmentForm(todayStr))

  const [paymentForm, setPaymentForm] = useState({ amount: '', paymentMethod: 'CASH', notes: '' })
  const [payments, setPayments] = useState([])
  const [totalPaid, setTotalPaid] = useState(0)
  const [balance, setBalance] = useState(0)
  const [savingPayment, setSavingPayment] = useState(false)

  const [paidAppointments, setPaidAppointments] = useState(new Set())
  const [referenceLoaded, setReferenceLoaded] = useState(false)
  const [searchParams, setSearchParams] = useSearchParams()

  const monthStart = startOfMonth(currentDate)
  const gridStart = startOfWeek(monthStart, { weekStartsOn: 1 })
  const gridEnd = endOfWeek(endOfMonth(currentDate), { weekStartsOn: 1 })
  const rangeFrom = format(gridStart, 'yyyy-MM-dd')
  const rangeTo = format(gridEnd, 'yyyy-MM-dd')

  // Datos que no dependen del mes: se piden una sola vez.
  useEffect(() => { loadReferenceData() }, [])
  // Citas: solo las del mes visible (incluye los días de otros meses que se ven en la grilla).
  useEffect(() => { loadAppointments() }, [rangeFrom, rangeTo])

  // Si se cambia de mes rápido, solo cuenta la última respuesta.
  const latestRequest = useRef(0)

  const loadAppointments = async () => {
    const requestId = ++latestRequest.current
    try {
      const res = await appointmentService.getRange(user.companyId, rangeFrom, rangeTo)
      const aptList = res.data || []
      const paidSet = await findPaidAppointments(aptList)
      if (requestId !== latestRequest.current) return
      setAppointments(aptList)
      setPaidAppointments(paidSet)
    } catch (e) {
      if (requestId === latestRequest.current) toast.error('Error al cargar las citas')
    } finally {
      if (requestId === latestRequest.current) setLoading(false)
    }
  }

  // El backend ya trae el saldo de cada cita; antes se pedía el saldo cita por cita.
  // Si un backend viejo no lo manda, se cae al cálculo anterior.
  const findPaidAppointments = async (aptList) => {
    const payable = aptList.filter((a) => a.status !== 'CANCELLED' && (a.totalPrice || 0) > 0)
    const paidSet = new Set()
    if (payable.every((a) => a.balance !== undefined && a.balance !== null)) {
      payable.forEach((a) => { if (a.balance <= 0) paidSet.add(a.id) })
      return paidSet
    }
    await Promise.all(payable.map(async (a) => {
      try {
        const balRes = await paymentService.getBalance(user.companyId, a.id)
        if ((balRes.data ?? 0) <= 0) paidSet.add(a.id)
      } catch {}
    }))
    return paidSet
  }

  const loadReferenceData = async () => {
    try {
      const [clientRes, empRes, catRes, compRes, cashRes] = await Promise.allSettled([
        cachedApi.clients(user.companyId),
        cachedApi.employees(user.companyId),
        cachedApi.catalog(user.companyId),
        cachedApi.company(user.companyId),
        cachedApi.cashOpen(user.companyId),
      ])
      if (clientRes.status === 'fulfilled') {
        const list = clientRes.value.data || []
        setClients(list)
        const map = {}
        list.forEach((c) => { map[c.id] = clientName(c) })
        setClientMap(map)
      }
      if (empRes.status === 'fulfilled') {
        const list = empRes.value.data || []
        setEmployees(list.filter((e) => e.status === 'ACTIVE'))
        const map = {}
        list.forEach((e) => { map[e.id] = e.name })
        setEmployeeMap(map)
      }
      if (catRes.status === 'fulfilled') setCatalog((catRes.value.data || []).filter((c) => c.status === 'ACTIVE'))
      if (compRes.status === 'fulfilled') setCompany(compRes.value.data)
      if (cashRes.status === 'fulfilled') setCashOpen(cashRes.value.data)
    } catch (e) {
      toast.error('Error al cargar datos')
    } finally {
      setReferenceLoaded(true)
    }
  }

  // Enlaces desde el Dashboard: ?fecha=YYYY-MM-DD abre ese día y ?nueva=1 abre el
  // formulario de cita (con ?hora=HH:MM y ?empleado=id lo deja prellenado, desde un
  // hueco libre de la agenda). Se aplican una vez, cuando ya hay clientes y servicios.
  useEffect(() => {
    if (!referenceLoaded) return
    const fecha = searchParams.get('fecha')
    const nueva = searchParams.get('nueva')
    if (!fecha && !nueva) return
    let day = new Date()
    if (fecha && /^\d{4}-\d{2}-\d{2}$/.test(fecha)) {
      const [y, m, d] = fecha.split('-').map(Number)
      day = new Date(y, m - 1, d)
      setSelectedDate(day)
      setCurrentDate(day)
    }
    if (nueva) {
      const hora = searchParams.get('hora')
      const empleado = searchParams.get('empleado')
      openCreateForm(day, {
        ...(hora && /^\d{2}:\d{2}$/.test(hora) ? { startTime: hora } : {}),
        ...(empleado && employees.some((e) => String(e.id) === empleado) ? { employeeId: empleado } : {}),
      })
    }
    setSearchParams({}, { replace: true })
  }, [referenceLoaded])

  const calendarDays = eachDayOfInterval({ start: gridStart, end: gridEnd })

  const getAppointmentsForDate = (date) => {
    const key = format(date, 'yyyy-MM-dd')
    return appointments
      .filter((a) => a.appointmentDate === key)
      .sort((a, b) => (a.startTime || '').localeCompare(b.startTime || ''))
  }

  const getStatusCounts = (date) => {
    const dayApts = getAppointmentsForDate(date)
    const counts = {}
    dayApts.forEach((a) => { counts[a.status] = (counts[a.status] || 0) + 1 })
    return counts
  }

  const selectedDayApts = getAppointmentsForDate(selectedDate)

  // En celular el panel del día queda debajo del calendario: lo llevamos a la vista
  const handleSelectDate = (day) => {
    setSelectedDate(day)
    if (!isSameMonth(day, currentDate)) setCurrentDate(day)
    if (typeof window !== 'undefined' && window.innerWidth < 1024) {
      requestAnimationFrame(() => document.getElementById('day-panel')?.scrollIntoView?.({ behavior: 'smooth', block: 'start' }))
    }
  }

  const openCreateForm = (date, preset = {}) => {
    const missing = missingSetupMessage({ clients, employees, catalog })
    if (missing) return toast.error(missing)
    setCreateForm({ ...emptyAppointmentForm(format(date, 'yyyy-MM-dd')), ...preset })
    setShowCreateForm(true)
  }

  const toggleService = (id) => {
    setCreateForm((f) => ({ ...f, serviceIds: toggleId(f.serviceIds, id) }))
  }

  const { selectedServices, totalPrice, totalMinutes, requiredDeposit } = summarizeServices(catalog, createForm.serviceIds)

  const handleCreate = async (e) => {
    e.preventDefault()
    const error = validateAppointmentForm(createForm, requiredDeposit)
    if (error) return toast.error(error)
    setSavingCreate(true)
    try {
      await appointmentService.create(user.companyId, buildAppointmentPayload(createForm, requiredDeposit))
      toast.success('Cita creada')
      setShowCreateForm(false)
      loadAppointments()
    } catch (err) {
      toast.error(err.response?.data?.message || 'Error al crear la cita')
    } finally { setSavingCreate(false) }
  }

  const openPaymentModal = async (apt, payFull = false) => {
    setSelectedAppointment(apt); setIsPayFull(payFull)
    setPaymentForm({ amount: '', paymentMethod: 'CASH', notes: '' }); setShowPaymentModal(true)
    try {
      const [listRes, totalRes, balanceRes] = await Promise.all([
        paymentService.getByAppointment(user.companyId, apt.id),
        paymentService.getTotalPaid(user.companyId, apt.id),
        paymentService.getBalance(user.companyId, apt.id),
      ])
      setPayments(listRes.data || []); setTotalPaid(totalRes.data ?? 0)
      const currentBalance = balanceRes.data ?? 0; setBalance(currentBalance)
      if (currentBalance <= 0) setPaidAppointments((prev) => new Set([...prev, apt.id]))
      setPaymentForm((f) => ({ ...f, amount: payFull ? formatNumberWithDots(String(currentBalance || '')) : '' }))
    } catch (e) { toast.error('Error al cargar pagos') }
  }

  const openCouponModal = async (apt) => {
    try {
      const res = await appointmentService.getById(user.companyId, apt.id)
      setSelectedAppointment(res.data); setShowCouponModal(true)
    } catch (e) { toast.error('Error al cargar la cita') }
  }

  const handleApplyCoupon = async (code) => {
    if (!selectedAppointment) return
    setSavingCoupon(true)
    try {
      const res = await appointmentService.applyCoupon(user.companyId, selectedAppointment.id, code)
      setSelectedAppointment(res.data)
      toast.success('Cupón aplicado')
      await loadAppointments()
    } catch (e) {
      toast.error(e.response?.data?.message || 'Error al aplicar el cupón')
    } finally { setSavingCoupon(false) }
  }

  const handleRemoveCoupon = async () => {
    if (!selectedAppointment) return
    setSavingCoupon(true)
    try {
      const res = await appointmentService.removeCoupon(user.companyId, selectedAppointment.id)
      setSelectedAppointment(res.data)
      toast.success('Cupón quitado')
      await loadAppointments()
    } catch (e) {
      toast.error(e.response?.data?.message || 'Error al quitar el cupón')
    } finally { setSavingCoupon(false) }
  }

  const handlePayment = async (e) => {
    e.preventDefault()
    const amountToPay = parseFloat(parseFormattedNumber(paymentForm.amount))
    if (!amountToPay || amountToPay <= 0) return toast.error('Ingresa un monto válido')
    setSavingPayment(true)
    try {
      await paymentService.create(user.companyId, selectedAppointment.id, {
        amount: amountToPay, paymentMethod: paymentForm.paymentMethod, notes: paymentForm.notes.trim() || null,
      })
      toast.success('Pago registrado')
      const [listRes, totalRes, balanceRes] = await Promise.all([
        paymentService.getByAppointment(user.companyId, selectedAppointment.id),
        paymentService.getTotalPaid(user.companyId, selectedAppointment.id),
        paymentService.getBalance(user.companyId, selectedAppointment.id),
      ])
      setPayments(listRes.data || []); setTotalPaid(totalRes.data ?? 0); setBalance(balanceRes.data ?? 0)
      setPaymentForm({ amount: '', paymentMethod: paymentForm.paymentMethod, notes: '' })
      if ((balanceRes.data ?? 0) <= 0) setPaidAppointments((prev) => new Set([...prev, selectedAppointment.id]))
      cashService.getOpen(user.companyId).then((r) => setCashOpen(r.data)).catch(() => {})
      queryClient.invalidateQueries({ queryKey: ['dashboard', user.companyId] })
      queryClient.invalidateQueries({ queryKey: ['daily', user.companyId] })
    } catch (err) {
      toast.error(err.response?.data?.message || 'Error al registrar el pago')
    } finally { setSavingPayment(false) }
  }

  const handleVoidPayment = async (payment, reason) => {
    if (!selectedAppointment) return
    const aptId = selectedAppointment.id
    try {
      await paymentService.voidPayment(user.companyId, payment.id, reason)
      toast.success('Pago anulado')
      const [listRes, totalRes, balanceRes] = await Promise.all([
        paymentService.getByAppointment(user.companyId, aptId),
        paymentService.getTotalPaid(user.companyId, aptId),
        paymentService.getBalance(user.companyId, aptId),
      ])
      setPayments(listRes.data || []); setTotalPaid(totalRes.data ?? 0); setBalance(balanceRes.data ?? 0)
      if ((balanceRes.data ?? 0) > 0) {
        setPaidAppointments((prev) => { const next = new Set(prev); next.delete(aptId); return next })
      }
      loadAppointments()
      cashService.getOpen(user.companyId).then((r) => setCashOpen(r.data)).catch(() => {})
      queryClient.invalidateQueries({ queryKey: ['dashboard', user.companyId] })
      queryClient.invalidateQueries({ queryKey: ['daily', user.companyId] })
    } catch (err) {
      toast.error(err.response?.data?.message || 'No se pudo anular el pago')
    }
  }

  const handleStatusChange = async (apt, action) => {
    try {
      await action(user.companyId, apt.id)
      toast.success('Estado actualizado')
      loadAppointments()
      queryClient.invalidateQueries({ queryKey: ['dashboard', user.companyId] })
      queryClient.invalidateQueries({ queryKey: ['daily', user.companyId] })
    } catch (e) { toast.error(e.response?.data?.message || 'Error al actualizar estado') }
  }

  const handleReschedule = async (form) => {
    if (!rescheduleApt) return
    setSavingReschedule(true)
    try {
      await appointmentService.update(user.companyId, rescheduleApt.id, buildReschedulePayload(rescheduleApt, form))
      toast.success('Cita movida')
      setRescheduleApt(null)
      loadAppointments()
      queryClient.invalidateQueries({ queryKey: ['dashboard', user.companyId] })
      queryClient.invalidateQueries({ queryKey: ['daily', user.companyId] })
    } catch (e) {
      toast.error(e.response?.data?.message || 'No se pudo mover la cita')
    } finally { setSavingReschedule(false) }
  }

  const openInvoiceModal = async (apt) => {
    setSelectedAppointment(apt); setShowInvoiceModal(true)
    if (showPaymentModal) return
    try {
      const [listRes, totalRes, balanceRes] = await Promise.all([
        paymentService.getByAppointment(user.companyId, apt.id),
        paymentService.getTotalPaid(user.companyId, apt.id),
        paymentService.getBalance(user.companyId, apt.id),
      ])
      setPayments(listRes.data || []); setTotalPaid(totalRes.data ?? 0); setBalance(balanceRes.data ?? 0)
    } catch (e) {}
  }

  if (loading) return <LoadingSpinner />

  return (
    <div>
      <div className="flex flex-wrap items-center justify-between gap-3 mb-4">
        <div>
          <h1 className="text-2xl sm:text-3xl font-bold">Calendario</h1>
          <p className="text-apple-secondary mt-1 capitalize">{format(currentDate, 'MMMM yyyy', { locale: es })}</p>
        </div>
        <div className="flex items-center gap-2">
          <button onClick={() => setCurrentDate(addMonths(currentDate, -1))} className="btn-secondary px-3 py-2" aria-label="Mes anterior" title="Mes anterior"><ChevronLeft className="w-5 h-5" /></button>
          <button onClick={() => { setCurrentDate(new Date()); setSelectedDate(new Date()) }} className="btn-secondary px-3 py-2">Hoy</button>
          <button onClick={() => setCurrentDate(addMonths(currentDate, 1))} className="btn-secondary px-3 py-2" aria-label="Mes siguiente" title="Mes siguiente"><ChevronRight className="w-5 h-5" /></button>
          {canManage && <button onClick={() => openCreateForm(selectedDate)} className="btn-primary ml-2"><Plus className="w-5 h-5" />Nueva cita</button>}
        </div>
      </div>

      <div className="flex flex-col lg:flex-row gap-4">
        <CalendarGrid calendarDays={calendarDays} currentDate={currentDate} selectedDate={selectedDate} onSelectDate={handleSelectDate} getStatusCounts={getStatusCounts} />
        <DayPanel selectedDate={selectedDate} selectedDayApts={selectedDayApts} clientMap={clientMap} onOpenCreateForm={openCreateForm} onStatusChange={handleStatusChange} onOpenPaymentModal={openPaymentModal} onOpenInvoiceModal={openInvoiceModal} onOpenCouponModal={openCouponModal} onOpenReschedule={setRescheduleApt} canManage={canManage} cashOpen={cashOpen} paidAppointments={paidAppointments} appointmentService={appointmentService} />
      </div>

      <CreateAppointmentModal isOpen={showCreateForm} onClose={() => setShowCreateForm(false)} createForm={createForm} setCreateForm={setCreateForm} clients={clients} employees={employees} catalog={catalog} selectedServices={selectedServices} totalPrice={totalPrice} totalMinutes={totalMinutes} requiredDeposit={requiredDeposit} onSave={handleCreate} saving={savingCreate} onToggleService={toggleService} />

      <PaymentModal isOpen={showPaymentModal} onClose={() => setShowPaymentModal(false)} appointment={selectedAppointment} clientMap={clientMap} payments={payments} totalPaid={totalPaid} balance={balance} paymentForm={paymentForm} setPaymentForm={setPaymentForm} onPayment={handlePayment} saving={savingPayment} cashOpen={cashOpen} isPayFull={isPayFull} onOpenInvoice={openInvoiceModal} onVoidPayment={handleVoidPayment} />

      <RescheduleModal isOpen={!!rescheduleApt} onClose={() => setRescheduleApt(null)} appointment={rescheduleApt} clientLabel={rescheduleApt ? (clientMap[rescheduleApt.clientId] || `Cliente #${rescheduleApt.clientId}`) : ''} employees={employees} onSave={handleReschedule} saving={savingReschedule} />

      <CouponModal isOpen={showCouponModal} onClose={() => setShowCouponModal(false)} appointment={selectedAppointment} onApplyCoupon={handleApplyCoupon} onRemoveCoupon={handleRemoveCoupon} saving={savingCoupon} />

      {showInvoiceModal && selectedAppointment && (
        <InvoicePDF appointment={selectedAppointment} client={clients.find((c) => c.id === selectedAppointment.clientId)} company={company} services={selectedAppointment.services || []} payments={payments} totalPaid={totalPaid} balance={balance} onClose={() => setShowInvoiceModal(false)} />
      )}
    </div>
  )
}
