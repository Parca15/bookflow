// @vitest-environment node
import { describe, it, expect, vi, afterEach } from 'vitest'
import worker, { proxyApi } from '../../worker/index.js'

afterEach(() => vi.unstubAllGlobals())

describe('Worker de Cloudflare', () => {
  it('reenvía /api a Render con la IP del usuario y sin cabeceras falsificadas', async () => {
    const fetchMock = vi.fn(async () => new Response('{}', { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    const request = new Request('https://bookflow.example.workers.dev/api/v1/auth/login?x=1', {
      method: 'POST',
      body: '{"email":"a@b.com"}',
      headers: {
        'Content-Type': 'application/json',
        'CF-Connecting-IP': '203.0.113.9',
        'X-Bookflow-Client-IP': '1.1.1.1',
        'X-Bookflow-Proxy-Secret': 'falso',
        'X-Forwarded-For': '9.9.9.9',
        Cookie: 'bf_session=abc',
        Origin: 'https://bookflow.example.workers.dev',
      },
    })
    await proxyApi(request, { PROXY_SHARED_SECRET: 's3cret' })

    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('https://bookflow-api-ki89.onrender.com/api/v1/auth/login?x=1')
    expect(init.method).toBe('POST')
    expect(init.headers.get('X-Bookflow-Client-IP')).toBe('203.0.113.9')
    expect(init.headers.get('X-Bookflow-Proxy-Secret')).toBe('s3cret')
    expect(init.headers.get('X-Forwarded-For')).toBeNull()
    expect(init.headers.get('Cookie')).toBe('bf_session=abc')
    expect(init.headers.get('Origin')).toBeNull()
  })

  it('reenvía un Origin ajeno para que el backend lo rechace', async () => {
    const fetchMock = vi.fn(async () => new Response('{}'))
    vi.stubGlobal('fetch', fetchMock)
    const request = new Request('https://x.workers.dev/api/v1/auth/me', {
      headers: { Origin: 'https://malo.example' },
    })
    await proxyApi(request, {})
    expect(fetchMock.mock.calls[0][1].headers.get('Origin')).toBe('https://malo.example')
  })

  it('sin secreto configurado no manda la cabecera del secreto', async () => {
    const fetchMock = vi.fn(async () => new Response('{}'))
    vi.stubGlobal('fetch', fetchMock)
    const request = new Request('https://x.workers.dev/api/v1/auth/me', {
      headers: { 'X-Bookflow-Proxy-Secret': 'falso' },
    })
    await proxyApi(request, {})
    expect(fetchMock.mock.calls[0][1].headers.get('X-Bookflow-Proxy-Secret')).toBeNull()
  })

  it('sirve la app para lo que no es /api', async () => {
    const assets = { fetch: vi.fn(async () => new Response('<html>')) }
    const res = await worker.fetch(new Request('https://x.workers.dev/calendar'), { ASSETS: assets })
    expect(assets.fetch).toHaveBeenCalled()
    expect(await res.text()).toBe('<html>')
  })

  it('responde 502 si Render no contesta', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => { throw new Error('down') }))
    const res = await proxyApi(new Request('https://x.workers.dev/api/v1/auth/me'), {})
    expect(res.status).toBe(502)
  })
})
