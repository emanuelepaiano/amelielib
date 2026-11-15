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

/** Formatta yyyy-MM-dd come gg/mm/aaaa; null/undef → "—". */
export function fmtDate(iso: string | null | undefined): string {
  if (!iso) return '—'
  const [y, m, d] = iso.split('-')
  return `${d}/${m}/${y}`
}
