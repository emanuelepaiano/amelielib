import { NavLink } from 'react-router-dom'
import { cn } from '../lib/cn'
import { useI18n } from '../i18n'
import { getSession } from '../lib/auth'
import { visibleNavItems } from './sidebar'

/** Bottom navigation per mobile (< 721px), come nel mockup. */
export function MobileNav() {
  const { t } = useI18n()
  const session = getSession()
  const items = visibleNavItems(session?.role)
  return (
    <nav className="fixed bottom-0 left-0 right-0 z-40 flex gap-0.5 border-t border-line bg-card px-1.5 pt-1 pb-safe mob:hidden">
      {items.map(item => (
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
    </nav>
  )
}
