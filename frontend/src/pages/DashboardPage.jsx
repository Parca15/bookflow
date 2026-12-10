import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { format, subDays } from 'date-fns'
import { es } from 'date-fns/locale'
import { Plus, ArrowRight, AlertTriangle } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { reportService } from '../services/reportService'
import { appointmentService } from '../services/appointmentService'
import { employeeService } from '../services/employeeService'
import LoadingSpinner from '../components/LoadingSpinner'
import { fmt, toLocalISODate } from '../utils/format'
import TeamTimeline from './TeamTimeline'
import WhatsappHandoffs from '../components/WhatsappHandoffs'
import DayLedger from './DayLedger'
import { pendingBalance, upcomingCount, overdueAppointments } from './teamTimeline'

function greeting(date = new Date()) {
  const h = date.getHours()
  if (h < 12) return 'Buenos días'
  if (h < 19) return 'Buenas tardes'
  return 'Buenas noches'
}

function Kpi({ label, children, hint }) {
  return (
    <div className="py-4 sm:py-5 sm:px-6 first:sm:pl-0 border-b sm:border-b-0 sm:border-l first:sm:border-l-0 border-apple-border">
      <p className="text-[11px] font-medium uppercase tracking-[0.14em] text-apple-secondary">{label}</p>
      <div className="font-display text-3xl sm:text-4xl tracking-tight mt-1 tabular-nums">{children}</div>
      {hint && <p className="text-xs text-apple-secondary mt-1">{hint}</p>}
    </div>
  )
}

export default function DashboardPage() {
  const { user } = useAuth()
  const companyId = user?.companyId
  const today = toLocalISODate()

  const dashboard = useQuery({
    queryKey: ['dashboard', companyId],
    queryFn: () => reportService.getDashboard(companyId),
    enabled: !!companyId,
    staleTime: 0,
    refetchInterval: 30_000,
    refetchOnWindowFocus: true,
  })
  // Citas de hoy con empleado y saldo (para la agenda del equipo y lo que falta cobrar)
  const appointments = useQuery({
    queryKey: ['appointments', companyId, today, today],
    queryFn: () => appointmentService.getRange(companyId, today, today),
    enabled: !!companyId,
    refetchInterval: 30_000,
  })
  // Citas de los últimos 60 días que quedaron "Programadas" (sin completar ni cancelar)
  const overdueFrom = toLocalISODate(subDays(new Date(), 60))
  const yesterday = toLocalISODate(subDays(new Date(), 1))
  const pastAppointments = useQuery({
    queryKey: ['appointments', companyId, overdueFrom, yesterday],
    queryFn: () => appointmentService.getRange(companyId, overdueFrom, yesterday),
    enabled: !!companyId,
    staleTime: 5 * 60_000,
  })
  const employees = useQuery({
    queryKey: ['employees', companyId],
    queryFn: () => employeeService.getAll(companyId),
    enabled: !!companyId,
    staleTime: 5 * 60_000,
  })

  const d = dashboard.data?.data

  if (dashboard.isLoading) return <LoadingSpinner />

  if (dashboard.isError || !d) {
    const error = dashboard.error
    return (
      <div className="text-center py-12">
        <p className="text-apple-secondary mb-4">
          Error al cargar el dashboard: {error?.response?.data?.message || error?.message || 'desconocido'}
        </p>
        <button onClick={() => dashboard.refetch()} className="btn-primary">Reintentar</button>
      </div>
    )
  }

  const todayList = Array.isArray(appointments.data?.data) ? appointments.data.data : null
  const employeeList = Array.isArray(employees.data?.data) ? employees.data.data : []
  const clientNames = {}
  ;(d.todayAppointmentsList || []).forEach((a) => { clientNames[a.id] = a.clientName })

  // Si la consulta de citas falla, se usa la lista resumida del dashboard (sin empleado)
  const agenda = todayList ?? (d.todayAppointmentsList || []).map((a) => ({
    ...a,
    services: a.serviceNames?.map((name) => ({ name })),
  }))
  const pending = todayList ? pendingBalance(todayList) : null
  const upcoming = upcomingCount(agenda)
  const cashOpen = d.cashRegister?.status === 'OPEN'
  const now = new Date()
  const overdue = overdueAppointments(
    Array.isArray(pastAppointments.data?.data) ? pastAppointments.data.data : [], today,
  )

  return (
    <div>
      <header className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4 pb-5 border-b-2 border-[var(--apple-text)]">
        <div>
          <h1 className="font-display !text-5xl sm:!text-6xl font-light tracking-tight leading-none">
            <span className="first-letter:uppercase inline-block">{format(now, 'EEEE', { locale: es })}</span>{' '}
            <span className="font-semibold">{format(now, 'd')}</span>
          </h1>
          <p className="text-apple-secondary mt-2">
            {format(now, "MMMM yyyy", { locale: es })} · {greeting(now)}{user?.fullName ? `, ${user.fullName.split(' ')[0]}` : ''}
          </p>
        </div>
        <Link to="/calendar?nueva=1" className="btn-primary self-start sm:self-auto">
          <Plus className="w-4 h-4" />Agendar cita
        </Link>
      </header>

      <section aria-label="Resumen del día" className="grid grid-cols-2 sm:grid-cols-4 border-b border-apple-border">
        <Kpi label="Ingresos de hoy">{fmt(d.todayPayments)}</Kpi>
        <Kpi label="Citas" hint={upcoming ? `${upcoming} por venir` : undefined}>{d.todayAppointments || 0}</Kpi>
        <Kpi label="Por cobrar">{pending == null ? '—' : fmt(pending)}</Kpi>
        <Link to={cashOpen ? '/cash' : '/cash?abrir=1'} className="block hover:opacity-80">
          <Kpi label="Caja" hint={cashOpen ? `Neto ${fmt(d.cashRegister.netResult)}` : 'Toca para abrirla'}>
            <span className={cashOpen ? 'text-emerald-600' : 'text-amber-600'}>{cashOpen ? 'Abierta' : 'Cerrada'}</span>
          </Kpi>
        </Link>
      </section>

      {user?.role !== 'EMPLOYEE' && <WhatsappHandoffs />}

      {overdue.length > 0 && (
        <Link
          to={`/calendar?fecha=${overdue[0].appointmentDate}`}
          className="mt-6 flex items-center gap-3 rounded-xl border border-amber-500/40 bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-300 hover:bg-amber-500/15"
        >
          <AlertTriangle className="w-4 h-4 shrink-0" />
          <span className="flex-1">
            {overdue.length === 1
              ? 'Hay 1 cita de días anteriores que sigue programada.'
              : `Hay ${overdue.length} citas de días anteriores que siguen programadas.`}
            {' '}Márcalas como completadas o canceladas para que la caja y los reportes cuadren.
          </span>
          <ArrowRight className="w-4 h-4 shrink-0" />
        </Link>
      )}

      <div className="mt-8 space-y-10">
        <section>
          <div className="flex items-baseline justify-between mb-3">
            <h2 className="font-display text-2xl">Agenda del equipo</h2>
            <Link to="/calendar" className="text-sm text-brand-600 hover:underline">Ver calendario</Link>
          </div>
          <TeamTimeline appointments={agenda} employees={employeeList} clientNames={clientNames} />
        </section>

        <section>
          <h2 className="font-display text-2xl mb-3">Cuentas del día</h2>
          <DayLedger day={d} pending={pending} />
          <Link to="/reports" className="mt-6 inline-flex items-center gap-1.5 text-sm text-brand-600 hover:underline">
            Resumen del mes en Reportes <ArrowRight className="w-4 h-4" />
          </Link>
        </section>
      </div>
    </div>
  )
}
