import { NavLink, useNavigate } from 'react-router-dom'
import { cn } from '../lib/cn'
import { getSession } from '../lib/auth'
import { useBooksTotal } from '../hooks/use-books'
import { useMembersTotal } from '../hooks/use-members'
import { useLoansTotal } from '../hooks/use-loans'
import { useLogout } from '../hooks/use-auth'
import { Button } from './ui/button'
import { IconBook, IconDashboard, IconLibrary, IconRepeat, IconUsers } from './icons'

export const NAV_ITEMS = [
  { to: '/', label: 'Dashboard', icon: IconDashboard, end: true },
  { to: '/libri', label: 'Libri', icon: IconBook, end: false },
  { to: '/iscritti', label: 'Iscritti', icon: IconUsers, end: false },
  { to: '/prestiti', label: 'Prestiti', icon: IconRepeat, end: false }
] as const

const TITLES: Record<string, string> = {
  '/': 'Dashboard',
  '/libri': 'Libri',
  '/iscritti': 'Iscritti',
  '/prestiti': 'Prestiti'
}

export function pageTitle(pathname: string): string {
  return TITLES[pathname] ?? 'Dashboard'
}

/** Sidebar con brand, menu (contatori totali) e footer utente (FE9). */
export function Sidebar() {
  const books = useBooksTotal()
  const members = useMembersTotal()
  const loans = useLoansTotal()
  const session = getSession()
  const logout = useLogout()
  const navigate = useNavigate()
  const counts: Record<string, number | undefined> = {
    '/libri': books.data?.totalElements,
    '/iscritti': members.data?.totalElements,
    '/prestiti': loans.data?.totalElements
  }

  function onLogout() {
    logout.mutate(undefined, {
      onSettled: () => navigate('/login', { replace: true })
    })
  }

  return (
    <aside className="hidden flex-col border-r border-line bg-card mob:flex">
      <div className="flex items-center gap-2.5 border-b border-line px-4 py-[18px] mob:justify-center mob:px-2 mob:py-3.5 side:px-4 side:py-[18px]">
        <div className="flex h-[34px] w-[34px] shrink-0 items-center justify-center rounded-[9px] bg-primary text-white">
          <IconLibrary />
        </div>
        <div className="hidden side:block">
          <div className="text-[15px] font-bold">Biblioteca</div>
          <div className="text-[11.5px] text-muted">gestione prestiti</div>
        </div>
      </div>

      <nav className="flex-1 px-2.5 py-3">
        <div className="hidden side:block px-2.5 pb-2 pt-1.5 text-[11px] uppercase tracking-[0.06em] text-faint">
          Menu
        </div>
        {NAV_ITEMS.map(item => (
          <NavItem key={item.to} {...item} count={counts[item.to]} />
        ))}
      </nav>

      <div className="hidden side:block border-t border-line px-3 py-3">
        <div className="flex items-center gap-2.5">
          <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-primary-soft text-[13px] font-bold text-primary-hover">
            {(session?.username ?? '?').charAt(0).toUpperCase()}
          </div>
          <div className="min-w-0 flex-1">
            <div className="truncate text-[13px] font-semibold">{session?.username}</div>
            <div className="text-[11px] text-faint">{session?.role}</div>
          </div>
          <Button
            variant="ghost"
            size="sm"
            onClick={onLogout}
            disabled={logout.isPending}
            title="Esci"
            aria-label="EscI"
          >
            Esci
          </Button>
        </div>
        <div className="mt-2 text-[11px] text-faint">API v1.0.0 · springdoc</div>
      </div>
    </aside>
  )
}

function NavItem({
  to,
  label,
  icon: Icon,
  end,
  count
}: (typeof NAV_ITEMS)[number] & { count?: number }) {
  return (
    <NavLink
      to={to}
      end={end}
      className={({ isActive }) =>
        cn(
          'mb-0.5 flex w-full items-center justify-center gap-2.5 rounded-lg px-2.5 py-2 text-[13.5px] font-medium text-fg hover:bg-hover',
          'side:justify-start',
          isActive && 'bg-primary-soft font-semibold text-primary-hover'
        )
      }
    >
      {({ isActive }) => (
        <>
          <Icon className={cn('shrink-0', isActive ? 'text-primary' : 'text-muted')} />
          <span className="hidden side:inline">{label}</span>
          {count !== undefined && (
            <span
              className={cn(
                'hidden side:inline ml-auto rounded-full px-2 py-px text-[11.5px] font-semibold',
                isActive ? 'bg-b-blue-bg text-b-blue-fg' : 'bg-hover text-muted'
              )}
            >
              {count}
            </span>
          )}
        </>
      )}
    </NavLink>
  )
}

export { TITLES }
