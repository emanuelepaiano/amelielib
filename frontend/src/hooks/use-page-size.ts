import { useState } from 'react'

/**
 * Dimensione di pagina condivisa da tutte le tabelle (selettore nella barra
 * di paginazione). La scelta è persistita in `localStorage` e condivisa tra
 * le pagine; valore assente/non valido → default 5.
 */
export const PAGE_SIZES = [5, 10, 25, 50]
export const DEFAULT_PAGE_SIZE = 5
const PAGE_SIZE_KEY = 'lib-page-size'

export function usePageSize() {
  const [size, setSize] = useState<number>(() => {
    const stored = Number(window.localStorage.getItem(PAGE_SIZE_KEY))
    return PAGE_SIZES.includes(stored) ? stored : DEFAULT_PAGE_SIZE
  })

  const changeSize = (next: number) => {
    if (!PAGE_SIZES.includes(next)) return
    setSize(next)
    window.localStorage.setItem(PAGE_SIZE_KEY, String(next))
  }

  return { size, changeSize }
}
