import { LANGS, useI18n, type Lang } from '../i18n'

/** FE10: selettore di lingua IT/EN nella topbar (scelta persistita in localStorage). */
export function LanguageSelect() {
  const { lang, setLang, t } = useI18n()

  return (
    <select
      value={lang}
      onChange={e => setLang(e.target.value as Lang)}
      aria-label={t('lang.select')}
      className="rounded-lg border border-line-strong bg-card px-2 py-1.5 text-[12.5px] font-medium text-fg outline-none focus:border-primary focus:ring-[3px] focus:ring-primary/15"
    >
      {LANGS.map(l => (
        <option key={l.value} value={l.value}>
          {l.label}
        </option>
      ))}
    </select>
  )
}
