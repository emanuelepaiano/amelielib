import { useState } from 'react'
import { NavLink, useLocation, useNavigate } from 'react-router-dom'
import { cn } from '../lib/cn'
import { useI18n } from '../i18n'
import { getSession } from '../lib/auth'
import { useLogout } from '../hooks/use-auth'
import { visibleNavItems } from './sidebar'
import { IconLogout, IconMore, IconX } from './icons'
import { Button } from './ui/button'

/**
 * Bottom navigation per mobile (< 721px), come nel mockup.
 * UX6 (TAG6.1): la barra mostra solo le voci main (6) + la tab "Altro";
 * le voci della zona utente (Profilo/Impostazioni/Notifiche/Guida, filtrate
 * per ruolo) sono nel bottom sheet aperto da "Altro". "Esci" resta
 * raggiungibile dal menu avatar in topbar (UX1b) ed è duplicato nel pannello.
 */
export function MobileNav() {
  const { t } = useI18n()
  const session = getSession()
  const location = useLocation()
  const navigate = useNavigate()
  const logout = useLogout()
  const [open, setOpen] = useState(false)
  const items = visibleNavItems(session?.role)
  const mainItems = items.filter(item => item.section !== 'user')
  const userItems = items.filter(item => item.section === 'user')
  const userActive = userItems.some(item =>
    item.end ? location.pathname === item.to : location.pathname.startsWith(item.to)
  )

  function onLogout() {
    logout.mutate(undefined, {
      onSettled: () => navigate('/login', { replace: true })
    })
  }

  return (
    <>
      <nav className="fixed bottom-0 left-0 right-0 z-40 flex gap-0.5 border-t border-line bg-card px-1.5 pt-1 pb-safe mob:hidden">
        {mainItems.map(item => (
          <NavLink
            key={item.to}
            to={item.to}
            end={item.end}
            className={({ isActive }) =>
              cn(
                'flex flex-1 flex-col items-center justify-center gap-[3px] rounded-lg px-0.5 py-1.5 text-[10.5px] font-medium text-fg',
                isActive && 'bg-primary-soft font-semibold text-primary-hover'
              )
            }
          >
            {({ isActive }) => (
              <>
                <item.icon className={cn(isActive ? 'text-primary' : 'text-muted')} />
                {item.to === '/' ? t('nav.home') : t(item.label)}
              </>
            )}
          </NavLink>
        ))}
        <button
          type="button"
          onClick={() => setOpen(v => !v)}
          aria-expanded={open}
          className={cn(
            'flex flex-1 flex-col items-center justify-center gap-[3px] rounded-lg px-0.5 py-1.5 text-[10.5px] font-medium text-fg',
            (userActive || open) && 'bg-primary-soft font-semibold text-primary-hover'
          )}
        >
          <IconMore className={cn(userActive || open ? 'text-primary' : 'text-muted')} />
          {t('nav.more')}
        </button>
      </nav>

      {/* UX6 (TAG6.1): bottom sheet con le voci della zona utente (filtrate per ruolo) */}
      {open && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label={t('nav.more')}
          className="fixed inset-0 z-50 bg-[rgb(15_23_42/.45)] mob:hidden"
          onMouseDown={e => {
            if (e.target === e.currentTarget) setOpen(false)
          }}
        >
          <div className="absolute bottom-0 left-0 right-0 rounded-t-2xl border-t border-line bg-card pb-safe shadow-modal-lg">
            <div className="flex items-center justify-between border-b border-line px-3 py-2.5">
              <h3 className="text-[12.5px] font-semibold text-muted">{t('nav.more')}</h3>
              <Button variant="ghost" size="sm" aria-label={t('common.close')} onClick={() => setOpen(false)}>
                <IconX size={14} />
              </Button>
            </div>
            <div className="p-2">
              {userItems.map(item => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  end={item.end}
                  onClick={() => setOpen(false)}
                  className={({ isActive }) =>
                    cn(
                      'mb-0.5 flex w-full items-center gap-2.5 rounded-lg px-2.5 py-2 text-[13.5px] font-medium text-fg hover:bg-hover',
                      isActive && 'bg-primary-soft font-semibold text-primary-hover'
                    )
                  }
                >
                  {({ isActive }) => (
                    <>
                      <item.icon className={cn('shrink-0', isActive ? 'text-primary' : 'text-muted')} />
                      {t(item.label)}
                    </>
                  )}
                </NavLink>
              ))}
              <button
                type="button"
                disabled={logout.isPending}
                onClick={onLogout}
                className="mb-0.5 flex w-full items-center gap-2.5 rounded-lg px-2.5 py-2 text-[13.5px] font-medium text-faint hover:bg-hover hover:text-fg disabled:cursor-not-allowed disabled:opacity-60"
              >
                <IconLogout className="shrink-0 text-faint" />
                {t('common.logout')}
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  )
}
