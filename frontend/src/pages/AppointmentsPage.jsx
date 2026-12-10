import { useState, useEffect, useRef } from 'react'
import { useCachedServices } from '../services/useCachedServices'
import { useQueryClient } from '@tanstack/react-query'
import { useAuth } from '../context/AuthContext'
import { appointmentService } from '../services/appointmentService'
import LoadingSpinner from '../components/LoadingSpinner'
import { toLocalISODate, APPOINTMENT_STATUSES } from '../utils/format'
import WeeklyCalendar from './WeeklyCalendar'
import AppointmentDetailModal from './AppointmentDetailModal'
import CreateAppointmentModal from './CreateAppointmentModal'
import { clientName, statusLabels, statusColors, groupByDay, timeFromOffset } from './appointmentsHelpers'
import {
  emptyAppointmentForm,
  toggleId,
  summarizeServices,
  validateAppointmentForm,
  buildAppointmentPayload,
  missingSetupMessage,
} from './appointmentForm'
import { Plus, ChevronLeft, ChevronRight, RotateCcw, Calendar } from 'lucide-react'
import toast from 'react-hot-toast'
import { format, startOfWeek, addDays } from 'date-fns'
import { es } from 'date-fns/locale'

export default function AppointmentsPage() {
  const { user } = useAuth()
  const cachedApi = useCachedServices()
  const queryClient = useQueryClient()
  const [appointments, setAppointments] = useState([])
  const [clientMap, setClientMap] = useState({})
  const [employeeMap, setEmployeeMap] = useState({})
  const [clients, setClients] = useState([])
  const [employees, setEmployees] = useState([])
  const [catalog, setCatalog] = useState([])
  const [loading, setLoading] = useState(true)
  const [refLoaded, setRefLoaded] = useState(false)

  const [anchorDate, setAnchorDate] = useState(new Date())
  const [showCreate, setShowCreate] = useState(false)
  const [savingCreate, setSavingCreate] = useState(false)
  const todayStr = toLocalISODate()
  const [createForm, setCreateForm] = useState(() => emptyAppointmentForm(todayStr))

  const [selectedApt, setSelectedApt] = useState(null)

  const weekStart = startOfWeek(anchorDate, { weekStartsOn: 1 })
  const days = Array.from({ length: 7 }, (_, i) => addDays(weekStart, i))
  const dateKey = (d) => format(d, 'yyyy-MM-dd')
  const weekFrom = dateKey(weekStart)
  const weekTo = dateKey(addDays(weekStart, 6))

  // Clientes, empleados y servicios no cambian al moverse de semana: se piden una vez.
  useEffect(() => { loadReferenceData() }, [])
  // Citas: solo las de la semana visible (antes se descargaban todas las de la historia).
  useEffect(() => { loadAppointments() }, [weekFrom, weekTo])

  const latestRequest = useRef(0)

  const loadAppointments = async () => {
    const requestId = ++latestRequest.current
    try {
      const res = await appointmentService.getRange(user.companyId, weekFrom, weekTo)
      if (requestId === latestRequest.current) setAppointments(res.data || [])
    } catch (e) {
      if (requestId === latestRequest.current) toast.error('Error al cargar citas')
    } finally {
      if (requestId === latestRequest.current) setLoading(false)
    }
  }

  const loadReferenceData = async () => {
    const [clientRes, empRes, catRes] = await Promise.allSettled([
      cachedApi.clients(user.companyId),
      cachedApi.employees(user.companyId),
      cachedApi.catalog(user.companyId),
    ])
    if (empRes.status === 'fulfilled') {
      const list = empRes.value.data || []
      setEmployees(list.filter((e) => e.status === 'ACTIVE'))
      const map = {}; list.forEach((e) => { map[e.id] = e.name }); setEmployeeMap(map)
    }
    if (catRes.status === 'fulfilled') setCatalog((catRes.value.data || []).filter((c) => c.status === 'ACTIVE'))
    if (clientRes.status === 'fulfilled') {
      const list = clientRes.value.data || []; setClients(list)
      const map = {}; list.forEach((c) => { map[c.id] = clientName(c) }); setClientMap(map)
    }
    setRefLoaded(true)
  }

  const byDay = groupByDay(appointments)

  const handleDayClick = (day, e) => {
    const rect = e.currentTarget.getBoundingClientRect()
    openCreate(dateKey(day), timeFromOffset(e.clientY - rect.top))
  }

  const openCreate = (prefillDate = todayStr, prefillTime = '09:00') => {
    const missing = missingSetupMessage({ clients, employees, catalog })
    if (missing) return toast.error(missing)
    setCreateForm(emptyAppointmentForm(prefillDate, prefillTime))
    setShowCreate(true)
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
      toast.success('Cita creada'); setShowCreate(false); loadAppointments()
      queryClient.invalidateQueries({ queryKey: ['dashboard', user.companyId] })
      queryClient.invalidateQueries({ queryKey: ['daily', user.companyId] })
    } catch (err) { toast.error(err.response?.data?.message || 'Error al crear la cita') } finally { setSavingCreate(false) }
  }

  const handleAction = async (id, action) => {
    try {
      const actionMap = { complete: appointmentService.complete, cancel: appointmentService.cancel }
      await actionMap[action](user.companyId, id)
      toast.success('Cita actualizada'); setSelectedApt(null); loadAppointments()
      queryClient.invalidateQueries({ queryKey: ['dashboard', user.companyId] })
      queryClient.invalidateQueries({ queryKey: ['daily', user.companyId] })
    } catch (e) { toast.error('Error al actualizar cita') }
  }

  if (loading || !refLoaded) return <LoadingSpinner />

  return (
    <div>
      <div className="flex flex-wrap items-center justify-between gap-3 mb-4">
        <div>
          <h1 className="text-3xl font-bold">Citas</h1>
          <p className="text-apple-secondary mt-1">
            {format(weekStart, "d 'de' MMMM", { locale: es })} – {format(addDays(weekStart, 6), "d 'de' MMMM, yyyy", { locale: es })}
          </p>
        </div>
        <div className="flex items-center gap-2">
          <button onClick={() => setAnchorDate(addDays(anchorDate, -7))} className="btn-secondary px-3 py-2"><ChevronLeft className="w-5 h-5" /></button>
          <button onClick={() => setAnchorDate(new Date())} className="btn-secondary px-3 py-2"><RotateCcw className="w-5 h-5" />Hoy</button>
          <button onClick={() => setAnchorDate(addDays(anchorDate, 7))} className="btn-secondary px-3 py-2"><ChevronRight className="w-5 h-5" /></button>
          <button onClick={() => openCreate()} className="btn-primary ml-2"><Plus className="w-5 h-5" />Nueva cita</button>
        </div>
      </div>

      <div className="flex flex-wrap gap-3 mb-4 text-base">
        {APPOINTMENT_STATUSES.map((k) => (
          <span key={k} className={`px-2 py-1 rounded-lg border ${statusColors[k]}`}>{statusLabels[k]}</span>
        ))}
      </div>

      <WeeklyCalendar days={days} byDay={byDay} clientMap={clientMap} employeeMap={employeeMap} onSelectApt={setSelectedApt} onDayClick={handleDayClick} />

      {appointments.length === 0 && (
        <div className="text-center py-12 text-apple-secondary">
          <Calendar className="w-12 h-12 mx-auto mb-4 opacity-50" />
          <p>No hay citas. Haz clic en un horario del calendario para agendar.</p>
        </div>
      )}

      <CreateAppointmentModal isOpen={showCreate} onClose={() => setShowCreate(false)} createForm={createForm} setCreateForm={setCreateForm} clients={clients} employees={employees} catalog={catalog} selectedServices={selectedServices} totalPrice={totalPrice} totalMinutes={totalMinutes} requiredDeposit={requiredDeposit} onSave={handleCreate} saving={savingCreate} onToggleService={toggleService} />

      <AppointmentDetailModal appointment={selectedApt} clientMap={clientMap} employeeMap={employeeMap} onClose={() => setSelectedApt(null)} onAction={handleAction} />
    </div>
  )
}
