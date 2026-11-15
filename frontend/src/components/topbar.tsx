import { useLocation } from 'react-router-dom'
import { useTheme } from '../lib/theme'
import { pageTitle } from './sidebar'
import { IconMoon, IconSun } from './icons'

/** Topbar allineata al mockup: titolo pagina, toggle tema, utente. */
export function Topbar() {
  const { theme, toggle } = useTheme()
  const { pathname } = useLocation()

  return (
    <header className="flex h-14 shrink-0 items-center gap-3.5 border-b border-line bg-card px-3.5 mob:h-[62px] mob:px-6">
      <h1 className="text-base font-bold mob:text-[17px]">{pageTitle(pathname)}</h1>
      <div className="flex-1" />
      <button
        type="button"
        onClick={toggle}
        title={theme === 'dark' ? 'Passa al tema chiaro' : 'Passa al tema scuro'}
        className="rounded-lg p-2 text-muted hover:bg-hover"
      >
        {theme === 'dark' ? <IconSun size={16} /> : <IconMoon size={16} />}
      </button>
      <div className="flex items-center gap-2.5">
        <span className="hidden text-[13px] font-semibold mob:inline">Emanuele</span>
        <div className="flex h-8 w-8 items-center justify-center rounded-full bg-primary text-[13px] font-bold text-white">
          E
        </div>
      </div>
    </header>
  )
}
