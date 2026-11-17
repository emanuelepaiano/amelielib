/** Helper per date ISO-8601 (yyyy-MM-dd), come usate dall'API v1.0.0. */

/** Serializza una Data in ISO locale (fuso dell'utente), senza sorprese UTC. */
function toISO(d: Date): string {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

export function todayISO(): string {
  return toISO(new Date())
}

/** ISO di oggi + n giorni (n negativo = passato). */
export function addDaysISO(days: number): string {
  const d = new Date()
  d.setDate(d.getDate() + days)
  return toISO(d)
}

/**
 * Formatta una data ISO-8601 (yyyy-MM-dd) secondo la locale UI (FE10):
 * `it` → gg/mm/aaaa, `en` → gg/mm/aaaa (en-GB, day-first per coerenza).
 * Null/undef → "—".
 */
export function fmtDate(iso: string | null | undefined, locale: 'it' | 'en' = 'it'): string {
  if (!iso) return '—'
  const [y, m, d] = iso.split('-').map(Number)
  const date = new Date(Date.UTC(y, m - 1, d))
  return new Intl.DateTimeFormat(locale === 'it' ? 'it-IT' : 'en-GB', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric'
  }).format(date)
}
