import { describe, it, expect } from 'vitest'
import { scrub, beforeSend, beforeBreadcrumb } from '../monitoring'

describe('monitoring', () => {
  it('quita tokens y contraseñas del texto', () => {
    expect(scrub('Authorization: Bearer abc.def.ghi')).not.toContain('abc.def.ghi')
    expect(scrub('/api/x?token=secreto&page=2')).toBe('/api/x?token=[filtrado]&page=2')
    expect(scrub('password=1234')).toBe('password=[filtrado]')
  })

  it('no envía cookies, cabeceras ni datos del usuario salvo su id', () => {
    const event = beforeSend({
      request: { url: '/a?token=x', cookies: { s: '1' }, headers: { Authorization: 'Bearer y' } },
      user: { id: 7, email: 'a@b.co', ip_address: '1.2.3.4' },
      exception: { values: [{ value: 'fallo con Bearer zzz' }] },
    })
    expect(event.request.cookies).toBeUndefined()
    expect(event.request.headers).toBeUndefined()
    expect(event.request.url).toBe('/a?token=[filtrado]')
    expect(event.user).toEqual({ id: 7 })
    expect(event.exception.values[0].value).not.toContain('zzz')
  })

  it('limpia las URL de las migas de pan', () => {
    const crumb = beforeBreadcrumb({ category: 'xhr', data: { url: '/b?token=t', method: 'GET' } })
    expect(crumb.data).toEqual({ url: '/b?token=[filtrado]', method: 'GET' })
  })
})
