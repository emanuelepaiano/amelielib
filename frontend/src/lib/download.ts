/**
 * TAM5.2: download client-side di dati JSON come file (Blob + anchor
 * programmatica). Il formato del nome file è `amelilib-backup-<data>.json`.
 */
export function downloadJson(filename: string, data: unknown): void {
  downloadText(filename, JSON.stringify(data, null, 2), 'application/json')
}

/**
 * Download client-side di un testo (Blob + anchor programmatica).
 * TAM5.2: JSON; AM10 (TAM10.2): export CSV.
 */
export function downloadText(filename: string, text: string, mime: string): void {
  const blob = new Blob([text], { type: mime })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}
