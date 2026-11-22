import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react'
import itDict from './it.json'
import enDict from './en.json'
import frDict from './fr.json'
import esDict from './es.json'
import deDict from './de.json'
import zhDict from './zh.json'
import jaDict from './ja.json'
import arDict from './ar.json'
import ruDict from './ru.json'
import faDict from './fa.json'

/**
 * FE10 (TFE10.1): i18n leggero in-house (nessuna dipendenza aggiuntiva).
 * FE11: 8 lingue — IT/EN/FR/ES/DE/ZH/JA/AR; FE12: 10 lingue (+ RU/FA).
 * Dizionario in `it.json`/`en.json`/`fr.json`/`es.json`/`de.json`/`zh.json`/`ja.json`/`ar.json`/`ru.json`/`fa.json`;
 * chiave = `namespace.nome` (es. `books.thTitle`).
 * Interpolazione: `t('loans.createdMsg', { title, name, date })` sostituisce
 * i `{{name}}` nel messaggio. La scelta è persistita in `localStorage`
 * (`lib-lang`), default `it`.
 */

export type Lang = 'it' | 'en' | 'fr' | 'es' | 'de' | 'zh' | 'ja' | 'ar' | 'ru' | 'fa'

export const LANGS: { value: Lang; label: string }[] = [
  { value: 'it', label: 'Italiano' },
  { value: 'en', label: 'English' },
  { value: 'fr', label: 'Français' },
  { value: 'es', label: 'Español' },
  { value: 'de', label: 'Deutsch' },
  { value: 'zh', label: '中文' },
  { value: 'ja', label: '日本語' },
  { value: 'ar', label: 'العربية' },
  { value: 'ru', label: 'Русский' },
  { value: 'fa', label: 'فارسی' }
]

/** Chiavi dei messaggi: derivate da `it.json` (il dizionario di riferimento). */
export type MessageKey = keyof typeof itDict

type Params = Record<string, string | number>

const DICTS: Record<Lang, Record<MessageKey, string>> = {
  it: itDict,
  en: enDict as Record<MessageKey, string>,
  fr: frDict as Record<MessageKey, string>,
  es: esDict as Record<MessageKey, string>,
  de: deDict as Record<MessageKey, string>,
  zh: zhDict as Record<MessageKey, string>,
  ja: jaDict as Record<MessageKey, string>,
  ar: arDict as Record<MessageKey, string>,
  ru: ruDict as Record<MessageKey, string>,
  fa: faDict as Record<MessageKey, string>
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
    if (stored && (LANGS as { value: string }[]).some(l => l.value === stored)) return stored as Lang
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
