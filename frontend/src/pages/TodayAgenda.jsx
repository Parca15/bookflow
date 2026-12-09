import { useNavigate } from 'react-router-dom'
import { BentoCard } from '../components/BentoCard'
import { STATUS_MAP, fmt } from './dashboardHelpers'
import { Activity } from 'lucide-react'

export default function TodayAgenda({ todayAppointments, clientMap }) {
  const navigate = useNavigate()

  return (
    <BentoCard className="h-full">
      <div className="flex items-center justify-between mb-4">
        <h3 className="font-semibold text-apple-text flex items-center gap-2">
          <Activity className="w-4 h-4 text-brand-500" />Agenda de hoy
        </h3>
        <button onClick={() => navigate('/calendar')} className="text-sm text-brand-600 hover:text-brand-700 font-medium">
          Ver calendario →
        </button>
      </div>
      <div className="space-y-2 max-h-80 overflow-y-auto pr-1">
        {todayAppointments.length === 0 && (
          <div className="text-center py-8">
            <p className="text-apple-secondary text-sm mb-3">No hay citas para hoy todavía</p>
            <button onClick={() => navigate('/calendar')} className="btn-secondary !py-2 !px-4 text-sm">Agendar una cita</button>
          </div>
        )}
        {todayAppointments.map((apt) => {
          const st = STATUS_MAP[apt.status] || STATUS_MAP.SCHEDULED
          return (
            <div
              key={apt.id}
              onClick={() => navigate('/calendar')}
              className="flex items-center justify-between bg-stone-50 dark:bg-stone-100 rounded-xl px-3 py-2.5 hover:bg-stone-100 transition-colors cursor-pointer"
            >
              <div className="flex items-center gap-3 min-w-0">
                <div className="text-center min-w-[40px] sm:min-w-[48px]">
                  <p className="text-xs text-apple-secondary">{apt.startTime?.slice(0, 5)}</p>
                </div>
                <div className="min-w-0">
                  <p className="text-sm font-medium truncate">{clientMap[apt.clientId] || `Cliente #${apt.clientId}`}</p>
                  <p className="text-xs text-apple-secondary truncate">
                    {(apt.services || []).map((s) => s.serviceName || s.name).join(', ') || 'Sin servicios'}
                  </p>
                </div>
              </div>
              <div className="flex items-center gap-2 shrink-0">
                <span className="hidden sm:inline text-sm font-medium">{fmt(apt.totalPrice)}</span>
                <span className={`px-2 py-0.5 rounded-lg text-xs font-medium ${st.color}`}>{st.label}</span>
              </div>
            </div>
          )
        })}
      </div>
    </BentoCard>
  )
}
