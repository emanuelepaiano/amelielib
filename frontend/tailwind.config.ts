import type { Config } from 'tailwindcss'

// Tema: i colori sono variabili CSS definite in src/index.css (chiaro/scuro),
// allineate 1:1 al mockup preview/index.html. Tailwind le riferisce qui.
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    // Breakpoint mirati al mockup: 721px = layout desktop (sidebar icona),
    // 861px = sidebar completa, 1101px = griglie ampie.
    screens: {
      mob: '721px',
      side: '861px',
      wide: '1101px'
    },
    extend: {
      colors: {
        background: 'var(--bg)',
        card: 'var(--card)',
        line: 'var(--border)',
        'line-strong': 'var(--border-strong)',
        fg: 'var(--fg)',
        muted: 'var(--muted)',
        faint: 'var(--faint)',
        primary: 'var(--primary)',
        'primary-hover': 'var(--primary-hover)',
        'primary-soft': 'var(--primary-soft)',
        danger: 'var(--danger)',
        'danger-soft': 'var(--danger-soft)',
        'danger-border': 'var(--danger-border)',
        hover: 'var(--hover)',
        'row-hover': 'var(--row-hover)',
        thead: 'var(--thead-bg)',
        b: {
          green: { bg: 'var(--b-green-bg)', fg: 'var(--b-green-fg)' },
          amber: { bg: 'var(--b-amber-bg)', fg: 'var(--b-amber-fg)' },
          red: { bg: 'var(--b-red-bg)', fg: 'var(--b-red-fg)' },
          slate: { bg: 'var(--b-slate-bg)', fg: 'var(--b-slate-fg)' },
          blue: { bg: 'var(--b-blue-bg)', fg: 'var(--b-blue-fg)' }
        }
      },
      boxShadow: {
        card: 'var(--shadow)',
        'modal-lg': 'var(--shadow-lg)'
      },
      borderRadius: {
        card: '12px',
        modal: '14px'
      }
    }
  },
  plugins: []
} satisfies Config
