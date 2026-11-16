import { useLocation } from 'react-router-dom'
import { useTheme } from '../lib/theme'
import { useI18n } from '../i18n'
import { getSession } from '../lib/auth'
import { TITLES } from './sidebar'
import { LanguageSelect } from './language-select'
import { IconMoon, IconSun } from './icons'

/** Topbar allineata al mockup: titolo pagina, selettore lingua (FE10), toggle tema, utente. */
export function Topbar() {
  const { theme, toggle } = useTheme()
  const { t } = useI18n()
  const { pathname } = useLocation()
  const session = getSession()
  const name = session?.username ?? ''

  return (
    <header className="flex h-14 shrink-0 items-center gap-3.5 border-b border-line bg-card px-3.5 mob:h-[62px] mob:px-6">
      <h1 className="text-base font-bold mob:text-[17px]">{t(TITLES[pathname] ?? 'nav.dashboard')}</h1>
      <div className="flex-1" />
      <LanguageSelect />
      <button
        type="button"
        onClick={toggle}
        title={theme === 'dark' ? t('common.theme.toLight') : t('common.theme.toDark')}
        className="rounded-lg p-2 text-muted hover:bg-hover"
      >
        {theme === 'dark' ? <IconSun size={16} /> : <IconMoon size={16} />}
      </button>
      <div className="flex items-center gap-2.5">
        <span className="hidden text-[13px] font-semibold mob:inline">{name}</span>
        <div className="flex h-8 w-8 items-center justify-center rounded-full bg-primary text-[13px] font-bold text-white">
          {name.charAt(0).toUpperCase() || '?'}
        </div>
      </div>
    </header>
  )
}
