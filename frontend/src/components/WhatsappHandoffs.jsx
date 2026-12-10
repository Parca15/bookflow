import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { formatDistanceToNow } from 'date-fns'
import { es } from 'date-fns/locale'
import toast from 'react-hot-toast'
import { MessageCircle, Bot } from 'lucide-react'
import { settingsService } from '../services/settingsService'

/**
 * Clientes de WhatsApp que pidieron hablar con una persona (o a los que alguien del negocio
 * les escribió desde el celular). El bot no les responde hasta que se devuelvan al bot.
 */
export default function WhatsappHandoffs() {
  const queryClient = useQueryClient()
  const handoffs = useQuery({
    queryKey: ['whatsapp-handoffs'],
    queryFn: settingsService.getHandoffs,
    refetchInterval: 30_000,
    retry: false,
  })
  const release = useMutation({
    mutationFn: settingsService.releaseHandoff,
    onSuccess: () => {
      toast.success('El bot vuelve a atender ese chat')
      queryClient.invalidateQueries({ queryKey: ['whatsapp-handoffs'] })
    },
    onError: () => toast.error('No se pudo devolver el chat al bot'),
  })

  const list = Array.isArray(handoffs.data?.data) ? handoffs.data.data : []
  if (list.length === 0) return null

  return (
    <section aria-label="Clientes esperando un asesor" className="mt-6 rounded-xl border border-brand-500/40 bg-brand-500/5 px-4 py-3">
      <h2 className="flex items-center gap-2 font-semibold">
        <MessageCircle className="w-4 h-4 text-brand-500" />
        {list.length === 1 ? '1 chat de WhatsApp espera a una persona' : `${list.length} chats de WhatsApp esperan a una persona`}
      </h2>
      <p className="text-xs text-apple-secondary mt-0.5">El bot no les responde mientras tanto. Escríbeles desde el WhatsApp del negocio.</p>
      <ul className="mt-3 divide-y divide-[var(--apple-border)]">
        {list.map((h) => (
          <li key={h.id} className="flex flex-wrap items-center gap-x-4 gap-y-2 py-2 text-sm">
            <div className="flex-1 min-w-[12rem]">
              <p className="font-medium">{h.name || 'Sin nombre'} <span className="text-apple-secondary font-normal">+{h.phone}</span></p>
              <p className="text-xs text-apple-secondary">
                {h.requestedByClient ? 'Pidió un asesor' : 'Le escribieron desde el celular'}
                {' · '}
                {formatDistanceToNow(new Date(h.requestedAt || h.lastActivityAt), { addSuffix: true, locale: es })}
              </p>
            </div>
            <a href={`https://wa.me/${h.phone}`} target="_blank" rel="noreferrer" className="btn-secondary !py-1.5 !text-sm">
              <MessageCircle className="w-4 h-4" />Abrir chat
            </a>
            <button
              type="button"
              onClick={() => release.mutate(h.id)}
              disabled={release.isPending}
              className="btn-secondary !py-1.5 !text-sm"
            >
              <Bot className="w-4 h-4" />Devolver al bot
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}
