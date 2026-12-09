import { readFileSync } from 'node:fs'
import { createHash } from 'node:crypto'
import { resolve } from 'node:path'
import { describe, it, expect } from 'vitest'

// La CSP de public/_headers solo permite el <script> inline de index.html por su
// hash. Si alguien cambia ese script sin actualizar el hash, el tema oscuro deja
// de aplicarse antes de pintar. Este test lo detecta.
describe('Content-Security-Policy', () => {
  const root = resolve(__dirname, '../..')
  const html = readFileSync(resolve(root, 'index.html'), 'utf8')
  const headers = readFileSync(resolve(root, 'public/_headers'), 'utf8')

  it('incluye el hash de cada script inline de index.html', () => {
    const inline = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].map((m) => m[1])
    for (const code of inline) {
      const hash = createHash('sha256').update(code).digest('base64')
      expect(headers).toContain(`'sha256-${hash}'`)
    }
  })

  it('no permite eval ni scripts inline sin hash', () => {
    const csp = headers.split('\n').find((l) => l.includes('Content-Security-Policy:'))
    expect(csp).toBeDefined()
    expect(csp).not.toContain("'unsafe-eval'")
    expect(csp).not.toMatch(/script-src[^;]*'unsafe-inline'/)
  })

  it('deja enviar errores a Sentry', () => {
    const csp = headers.split('\n').find((l) => l.includes('Content-Security-Policy:'))
    expect(csp).toMatch(/connect-src[^;]*https:\/\/\*\.ingest\.sentry\.io/)
  })
})
