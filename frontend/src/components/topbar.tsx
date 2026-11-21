import type { ComponentType } from 'react'
import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { useTheme } from '../lib/theme'
import { useI18n } from '../i18n'
import { getSession } from '../lib/auth'
import { useMe } from '../hooks/use-me'
import { useLogout } from '../hooks/use-auth'
import { TITLES } from './sidebar'
import { LanguageSelect } from './language-select'
import { Avatar } from './avatar'
import { Popover } from './ui/popover'
import { IconHelp, IconLogout, IconMoon, IconSettings, IconSun, IconUser } from './icons'

/**
 * Topbar allineata al mockup: titolo pagina, selettore lingua (FE10), toggle tema.
 * UX1b: menu utente dall'avatar — visibile solo sotto la sidebar estesa (dove
 * il footer mostra già utente + voce Esci): Profilo, Impostazioni (solo ADMIN)
 * ed Esci. Chiude il buco mobile: sotto i 861px il footer sidebar non c'è,
 * quindi prima non c'era modo di fare logout.
 */
export function Topbar() {
  const { theme, toggle } = useTheme()
  const { t } = useI18n()
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const session = getSession()
  const { data: me } = useMe() // AV1: avatar dell'utente corrente
  const logout = useLogout()
  const [menuOpen, setMenuOpen] = useState(false)

  function go(to: string) {
    setMenuOpen(false)
    navigate(to)
  }

  function onLogout() {
    logout.mutate(undefined, {
      onSettled: () => navigate('/login', { replace: true })
    })
  }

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

      {/* UX1b: avatar → menu utente (solo sotto la sidebar estesa) */}
      <Popover
        open={menuOpen}
        onClose={() => setMenuOpen(false)}
        direction="down"
        label={session?.username ?? t('common.menu')}
        trigger={
          <button
            type="button"
            onClick={() => setMenuOpen(o => !o)}
            className="side:hidden rounded-full"
            title={session?.username ?? ''}
            aria-label={t('common.menu')}
          >
            <Avatar src={me?.avatar} name={session?.username} className="h-8 w-8 text-[13px]" />
          </button>
        }
        content={
          <div className="w-[190px]">
            <div className="px-2.5 pb-2">
              <div className="truncate text-[13px] font-semibold">{session?.username}</div>
              <div className="text-[11px] text-faint">{session?.role}</div>
            </div>
            <MenuRow icon={IconUser} label={t('nav.profile')} onClick={() => go('/profilo')} />
            {session?.role === 'ADMIN' && (
              <MenuRow icon={IconSettings} label={t('nav.settings')} onClick={() => go('/impostazioni')} />
            )}
            {/* UX2: guida — documentazione del progetto, vicino a Profilo/Impostazioni */}
            <MenuRow icon={IconHelp} label={t('nav.guide')} onClick={() => go('/guida')} />
            <div className="my-1 border-t border-line" />
            <MenuRow icon={IconLogout} label={t('common.logout')} onClick={onLogout} />
          </div>
        }
      />
    </header>
  )
}

/** Riga del menu utente: icona + etichetta, stesso stile delle voci secondarie della sidebar. */
function MenuRow({ icon: Icon, label, onClick }: { icon: ComponentType<{ className?: string }>; label: string; onClick: () => void }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex w-full items-center gap-2.5 rounded-lg px-2.5 py-1.5 text-left text-[13px] font-medium hover:bg-hover"
    >
      <Icon className="shrink-0 text-muted" />
      {label}
    </button>
  )
}
