import { format, isSameMonth, isToday, isSameDay } from 'date-fns'
import { es } from 'date-fns/locale'
import { statusLabels, statusDots } from './calendarHelpers'

export default function CalendarGrid({ calendarDays, currentDate, selectedDate, onSelectDate, getStatusCounts }) {
  return (
    <div className="flex-1">
      <div className="bg-[var(--apple-card)] rounded-2xl border border-apple-border p-2 sm:p-4">
        <div className="grid grid-cols-7 gap-1 mb-1">
          {['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'].map((d) => (
            <div key={d} className="text-center text-sm sm:text-base text-apple-secondary font-medium py-2">{d}</div>
          ))}
        </div>

        <div className="grid grid-cols-7 gap-1">
          {calendarDays.map((day) => {
            const key = format(day, 'yyyy-MM-dd')
            const inMonth = isSameMonth(day, currentDate)
            const today = isToday(day)
            const selected = isSameDay(day, selectedDate)
            const counts = getStatusCounts(day)
            const totalDay = Object.values(counts).reduce((a, b) => a + b, 0)
            const dotEntries = Object.entries(counts).slice(0, 4)

            return (
              <button
                key={key}
                type="button"
                onClick={() => onSelectDate(day)}
                aria-pressed={selected}
                aria-current={today ? 'date' : undefined}
                aria-label={`${format(day, "EEEE d 'de' MMMM", { locale: es })}${totalDay > 0 ? `, ${totalDay} cita${totalDay > 1 ? 's' : ''}` : ', sin citas'}`}
                className={`relative rounded-xl flex flex-col items-center justify-center p-1 sm:p-2 min-h-[56px] sm:min-h-[72px] transition-all duration-150 ${
                  selected
                    ? 'bg-brand-500/15 ring-2 ring-brand-500'
                    : inMonth
                      ? 'bg-stone-100 hover:bg-brand-500/10'
                      : 'bg-transparent opacity-40'
                } ${today ? 'ring-2 ring-brand-500' : ''}`}
              >
                <span className={`text-base ${today ? 'text-brand-600 font-bold' : inMonth ? 'text-apple-text' : 'text-apple-secondary'}`}>
                  {format(day, 'd')}
                </span>
                {totalDay > 0 && (
                  <span className="absolute top-1 right-1 min-w-[1.1rem] h-[1.1rem] px-1 rounded-full bg-brand-500 text-white text-[10px] leading-[1.1rem] font-semibold text-center" aria-hidden="true">
                    {totalDay}
                  </span>
                )}
                {totalDay > 0 && (
                  <div className="flex gap-0.5 mt-1" aria-hidden="true">
                    {dotEntries.map(([status, count]) => (
                      <span
                        key={status}
                        className={`w-1.5 h-1.5 rounded-full ${statusDots[status]}`}
                        title={`${count} ${statusLabels[status]}`}
                      />
                    ))}
                  </div>
                )}
              </button>
            )
          })}
        </div>
        <div className="flex flex-wrap items-center gap-x-4 gap-y-1 mt-3 px-1 text-xs text-apple-secondary">
          {Object.entries(statusDots).map(([status, cls]) => (
            <span key={status} className="inline-flex items-center gap-1.5">
              <span className={`w-2 h-2 rounded-full ${cls}`} />{statusLabels[status]}
            </span>
          ))}
        </div>
      </div>
    </div>
  )
}
