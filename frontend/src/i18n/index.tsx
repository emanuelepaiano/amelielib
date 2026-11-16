import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react'
import itDict from './it.json'
import enDict from './en.json'

/**
 * FE10 (TFE10.1): i18n leggero in-house (nessuna dipendenza aggiuntiva).
 * Dizionario in `it.json`/`en.json`; chiave = `namespace.nome` (es. `books.thTitle`).
 * Interpolazione: `t('loans.createdMsg', { title, name, date })` sostituisce
 * i `{{name}}` nel messaggio. La scelta è persistita in `localStorage`
 * (`lib-lang`), default `it`.
 */

export type Lang = 'it' | 'en'

export const LANGS: { value: Lang; label: string }[] = [
  { value: 'it', label: 'Italiano' },
  { value: 'en', label: 'English' }
]

/** Chiavi dei messaggi: derivate da `it.json` (il dizionario di riferimento). */
export type MessageKey = keyof typeof itDict

type Params = Record<string, string | number>

const DICTS: Record<Lang, Record<MessageKey, string>> = {
  it: itDict,
  en: enDict as Record<MessageKey, string>
}

/** Traduce `key` nella lingua `lang`, interpolando i parametri `{{…}}`. */
export function translate(lang: Lang, key: MessageKey, params?: Params): string {
  let text = DICTS[lang][key] ?? key
  if (params) {
    for (const [name, value] of Object.entries(params)) {
      text = text.split(`{{${name}}}`).join(String(value))
    }
  }
  return text
}

const STORAGE_KEY = 'lib-lang'

/** Lingua persistita in localStorage (default `it`). */
export function getStoredLang(): Lang {
  try {
    const stored = localStorage.getItem(STORAGE_KEY)
    if (stored === 'it' || stored === 'en') return stored
  } catch {
    /* storage non disponibile */
  }
  return 'it'
}

interface I18nContextValue {
  lang: Lang
  setLang: (l: Lang) => void
  t: (key: MessageKey, params?: Params) => string
}

// Default del contesto = italiano: i componenti renderizzati senza provider
// (es. test di singolo componente) restano in italiano.
const I18nContext = createContext<I18nContextValue>({
  lang: 'it',
  setLang: () => {},
  t: (key, params) => translate('it', key, params)
})

export function I18nProvider({ children }: { children: ReactNode }) {
  const [lang, setLangState] = useState<Lang>(getStoredLang)

  const setLang = useCallback((l: Lang) => {
    setLangState(l)
    try {
      localStorage.setItem(STORAGE_KEY, l)
    } catch {
      /* storage non disponibile */
    }
  }, [])

  const t = useCallback(
    (key: MessageKey, params?: Params) => translate(lang, key, params),
    [lang]
  )

  const value = useMemo(() => ({ lang, setLang, t }), [lang, setLang, t])
  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>
}

export function useI18n(): I18nContextValue {
  return useContext(I18nContext)
}
