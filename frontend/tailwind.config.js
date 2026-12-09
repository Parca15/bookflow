import defaultColors from 'tailwindcss/colors'
import plugin from 'tailwindcss/plugin'

/*
 * Colores con tema claro/oscuro
 * ------------------------------
 * Cada paleta (gris, verde, rojo, la de marca, etc.) se define como variables CSS
 * en lugar de colores fijos. En modo claro las variables valen lo mismo que siempre;
 * en modo oscuro (clase `dark` en <html>) se reasignan a tonos que se leen bien
 * sobre fondo oscuro. Así las páginas no necesitan clases `dark:` repetidas: un
 * `text-gray-500` o `bg-red-50` se adapta solo.
 *
 * `.force-light` vuelve a los valores claros dentro de un bloque (factura y reporte,
 * que se exportan a PDF y deben verse siempre en blanco).
 */

const SHADES = [50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 950]

// Identidad BookFlow: carbón (botones y texto) con terracota como color de marca
// para acentos, enlaces y el menú activo; latón como acento secundario.
const brand = {
  50: '#FDF4EF', 100: '#FBE5D9', 200: '#F6C8B0', 300: '#EFA27E', 400: '#E2743F',
  500: '#C95A2B', 600: '#B24C22', 700: '#943E1E', 800: '#78341D', 900: '#632D1B', 950: '#36150B',
}
const accent = {
  50: '#FBF7EF', 100: '#F4EAD5', 200: '#E8D3AA', 300: '#D9B77A', 400: '#CC9F55',
  500: '#B8863A', 600: '#9A6C2E', 700: '#7B5527', 800: '#634424', 900: '#523920', 950: '#2E1F10',
}
const mint = {
  50: '#ECFDF7', 100: '#D1FAEC', 200: '#A7F3D9', 300: '#6EE7C0', 400: '#34D3A2',
  500: '#10B98A', 600: '#059670', 700: '#04785C', 800: '#065F4A', 900: '#064E3E', 950: '#022C24',
}

// Grises neutros (sin tono beige). gray y stone comparten la misma escala.
const ink = {
  50: '#FAFAFA', 100: '#F4F4F4', 200: '#E6E6E6', 300: '#D4D4D4', 400: '#A3A3A3',
  500: '#737373', 600: '#525252', 700: '#404040', 800: '#2A2A2A', 900: '#1C1C1C', 950: '#111111',
}

// Solo las paletas que usa la app, para no inflar el CSS con variables sin uso
const NEUTRALS = { gray: ink, stone: ink }
const CHROMATIC = {
  brand, accent, mint,
  red: defaultColors.red, emerald: defaultColors.emerald, green: defaultColors.green,
  amber: defaultColors.amber, yellow: defaultColors.yellow, orange: defaultColors.orange,
  blue: defaultColors.blue, purple: defaultColors.purple,
}

// Qué tono claro usa cada tono en modo oscuro
const NEUTRAL_DARK = { 50: 900, 100: 800, 200: 700, 300: 600, 400: 500, 500: 400, 600: 300, 700: 200, 800: 100, 900: 50, 950: 50 }
const CHROMATIC_DARK = { 50: 950, 100: 900, 200: 800, 300: 700, 400: 400, 500: 500, 600: 400, 700: 300, 800: 200, 900: 100, 950: 50 }
// La marca usa una escala propia en oscuro: los botones (500/600) siguen saturados
// y el texto de acento (600/700) se aclara para que tenga contraste.
const BRAND_DARK = { 50: 950, 100: 900, 200: 800, 300: 700, 400: 400, 500: 500, 600: 400, 700: 300, 800: 200, 900: 100, 950: 50 }

const toChannels = (hex) => {
  const n = parseInt(hex.slice(1), 16)
  return `${(n >> 16) & 255} ${(n >> 8) & 255} ${n & 255}`
}

function themedVars(palettes, darkMap) {
  const light = {}
  const dark = {}
  for (const [name, scale] of Object.entries(palettes)) {
    for (const s of SHADES) {
      light[`--c-${name}-${s}`] = toChannels(scale[s])
      dark[`--c-${name}-${s}`] = toChannels(scale[darkMap[s]])
    }
  }
  return { light, dark }
}

const neutralVars = themedVars(NEUTRALS, NEUTRAL_DARK)
const chromaticVars = themedVars(
  Object.fromEntries(Object.entries(CHROMATIC).filter(([k]) => k !== 'brand')),
  CHROMATIC_DARK,
)
const brandVars = themedVars({ brand }, BRAND_DARK)
const lightVars = { ...neutralVars.light, ...chromaticVars.light, ...brandVars.light }
const darkVars = { ...neutralVars.dark, ...chromaticVars.dark, ...brandVars.dark }

const themedColors = Object.fromEntries(
  Object.keys({ ...NEUTRALS, ...CHROMATIC }).map((name) => [
    name,
    Object.fromEntries(SHADES.map((s) => [s, `rgb(var(--c-${name}-${s}) / <alpha-value>)`])),
  ]),
)

/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      colors: themedColors,
      fontFamily: {
        sans: ['system-ui', '-apple-system', 'BlinkMacSystemFont', 'Segoe UI', 'Roboto', 'sans-serif'],
        // Títulos con serif editorial (Fraunces, servida desde /fonts)
        display: ['Fraunces', 'Iowan Old Style', 'Georgia', 'serif'],
      },
      letterSpacing: {
        tight: '-0.02em',
        tighter: '-0.03em',
        normal: '0em',
        wide: '0.02em',
      },
      fontSize: {
        display: ['clamp(2.5rem, 5vw, 4.5rem)', { lineHeight: '1.05', letterSpacing: '-0.02em', fontWeight: '700' }],
        h1: ['2.5rem', { lineHeight: '1.1', letterSpacing: '-0.02em' }],
        h2: ['2rem', { lineHeight: '1.15', letterSpacing: '-0.01em' }],
        h3: ['1.5rem', { lineHeight: '1.2', letterSpacing: '-0.01em' }],
        body: ['1.0625rem', { lineHeight: '1.6' }],
        small: ['1rem', { lineHeight: '1.5' }],
        caption: ['0.875rem', { lineHeight: '1.4' }],
      },
      boxShadow: {
        'apple': 'var(--apple-shadow)',
        'apple-md': 'var(--apple-shadow-md)',
        'apple-lg': 'var(--apple-shadow-lg)',
        'apple-sm': 'var(--apple-shadow-sm)',
      },
    },
  },
  plugins: [
    plugin(({ addBase }) => {
      addBase({
        ':root': lightVars,
        '.dark': darkVars,
        '.dark .force-light': lightVars,
      })
    }),
  ],
}
