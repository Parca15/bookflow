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

// Identidad BookFlow: violeta "iris" como color principal y coral como acento
const brand = {
  50: '#F5F3FF', 100: '#ECE8FF', 200: '#DAD2FF', 300: '#BDAEFF', 400: '#9C84FB',
  500: '#7C5CF0', 600: '#6744DC', 700: '#5534B8', 800: '#462D94', 900: '#3A2877', 950: '#22164A',
}
const coral = {
  50: '#FFF4F1', 100: '#FFE6DF', 200: '#FFCDBF', 300: '#FFA994', 400: '#FF8566',
  500: '#F7653F', 600: '#E04A24', 700: '#BA3A1A', 800: '#99321A', 900: '#7E2E1B', 950: '#44140A',
}
const mint = {
  50: '#ECFDF7', 100: '#D1FAEC', 200: '#A7F3D9', 300: '#6EE7C0', 400: '#34D3A2',
  500: '#10B98A', 600: '#059670', 700: '#04785C', 800: '#065F4A', 900: '#064E3E', 950: '#022C24',
}

// Grises con un toque violeta para que combinen con la marca (antes `stone` era
// cálido y en modo oscuro se veía marrón). gray y stone comparten la misma escala.
const ink = {
  50: '#F8F7FB', 100: '#EFEEF5', 200: '#E2E0EB', 300: '#CBC8D8', 400: '#9F9BB2',
  500: '#77738C', 600: '#5C5872', 700: '#47445B', 800: '#2E2C3D', 900: '#211F2D', 950: '#16151F',
}

// Solo las paletas que usa la app, para no inflar el CSS con variables sin uso
const NEUTRALS = { gray: ink, stone: ink }
const CHROMATIC = {
  brand, coral, mint,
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
