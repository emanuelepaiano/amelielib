import type { ComponentType } from 'react'
import { NavLink, useNavigate } from 'react-router-dom'
import { cn } from '../lib/cn'
import { getSession } from '../lib/auth'
import { useI18n, type MessageKey } from '../i18n'
import { useBooksTotal } from '../hooks/use-books'
import { useMembersTotal } from '../hooks/use-members'
import { useLoansTotal } from '../hooks/use-loans'
import { useLogout } from '../hooks/use-auth'
import { useMe } from '../hooks/use-me'
import { useBrand } from '../hooks/use-brand'
import { Avatar } from './avatar'
import { IconBook, IconChat, IconDashboard, IconHelp, IconLibrary, IconLogout, IconMail, IconMapPin, IconRepeat, IconSettings, IconUser, IconUsers } from './icons'

/**
 * Voci di navigazione: `label` è una chiave i18n (FE10), tradotta al render.
 * AM4 (TAM4.1): `adminOnly` restringe la voce al ruolo Administrator
 * (nessun `adminOnly` = visibile a tutti i ruoli).
 * `section` separa il menu principale dalla zona utente in basso
 * (Profilo/Impostazioni sopra il footer, con separatore in alto).
 */
export interface NavItem {
  to: string
  label: MessageKey
  icon: ComponentType<{ className?: string }>
  end: boolean
  adminOnly?: boolean
  section?: 'main' | 'user'
}

export const NAV_ITEMS: NavItem[] = [
  { to: '/', label: 'nav.dashboard', icon: IconDashboard, end: true, section: 'main' },
  { to: '/libri', label: 'nav.books', icon: IconBook, end: false, section: 'main' },
  { to: '/iscritti', label: 'nav.members', icon: IconUsers, end: false, section: 'main' },
  { to: '/prestiti', label: 'nav.loans', icon: IconRepeat, end: false, section: 'main' },
  // AM7: posizioni dei libri — visibile a entrambi i ruoli (l'OPERATOR piazza i libri in scaffale)
  { to: '/posizioni', label: 'nav.locations', icon: IconMapPin, end: false, section: 'main' },
  // AG3: assistente AI — visibile a entrambi i ruoli (disabilitato se nessun provider LLM configurato)
  { to: '/assistente', label: 'nav.assistant', icon: IconChat, end: false, section: 'main' },
  // Zona utente in basso (S36): Profilo visibile a tutti i ruoli (cambio password)
  { to: '/profilo', label: 'nav.profile', icon: IconUser, end: false, section: 'user' },
  { to: '/impostazioni', label: 'nav.settings', icon: IconSettings, end: false, adminOnly: true, section: 'user' },
  // NS3: notifiche email — client email manuale, solo Administrator
  { to: '/notifiche', label: 'nav.notifications', icon: IconMail, end: false, adminOnly: true, section: 'user' },
  // UX2: guida — documentazione del progetto (frontend/public/docs), visibile a tutti i ruoli
  { to: '/guida', label: 'nav.guide', icon: IconHelp, end: false, section: 'user' }
]

/** Voci visibili per il ruolo della sessione corrente (AM4, TAM4.1). */
export function visibleNavItems(role?: string): NavItem[] {
  return NAV_ITEMS.filter(item => !item.adminOnly || role === 'ADMIN')
}

/** Titolo di pagina per pathname (chiave i18n, tradotta nel Topbar). */
export const TITLES: Record<string, MessageKey> = {
  '/': 'nav.dashboard',
  '/libri': 'nav.books',
  '/iscritti': 'nav.members',
  '/prestiti': 'nav.loans',
  '/posizioni': 'nav.locations',
  '/assistente': 'nav.assistant',
  '/profilo': 'nav.profile',
  '/guida': 'nav.guide',
  '/impostazioni': 'nav.settings',
  '/notifiche': 'nav.notifications'
}

/** Sidebar con brand, menu (contatori totali) e footer utente (FE9). */
export function Sidebar() {
  const { t } = useI18n()
  const books = useBooksTotal()
  const members = useMembersTotal()
  const loans = useLoansTotal()
  const session = getSession()
  const logout = useLogout()
  const navigate = useNavigate()
  const { data: me } = useMe() // AV1: avatar dell'utente corrente
  const { data: brand } = useBrand() // AM13: nome/slogan/logo dall'identità dell'app
  const counts: Record<string, number | undefined> = {
    '/libri': books.data?.totalElements,
    '/iscritti': members.data?.totalElements,
    '/prestiti': loans.data?.totalElements
  }
  const items = visibleNavItems(session?.role)
  const mainItems = items.filter(item => item.section !== 'user')
  const userItems = items.filter(item => item.section === 'user')

  function onLogout() {
    logout.mutate(undefined, {
      onSettled: () => navigate('/login', { replace: true })
    })
  }

  return (
    <aside className="hidden flex-col border-r border-line bg-card mob:flex">
      {/* AM13: logo/nome/slogan dall'identità dell'app (GET /api/brand,
          configurabili in Impostazioni → Avanzate; default Amelielib). */}
      <div className="flex items-center gap-2.5 border-b border-line px-4 py-[18px] mob:justify-center mob:px-2 mob:py-3.5 side:px-4 side:py-[18px]">
        {brand?.logo ? (
          <img
            src={brand.logo}
            alt=""
            className="h-[34px] w-[34px] shrink-0 rounded-[9px] object-cover"
          />
        ) : (
          <div className="flex h-[34px] w-[34px] shrink-0 items-center justify-center rounded-[9px] bg-primary text-white">
            <IconLibrary />
          </div>
        )}
        <div className="hidden side:block">
          <div className="truncate text-[15px] font-bold">{brand?.name ?? 'Amelielib'}</div>
          <div className="truncate text-[11.5px] text-muted">{brand?.tagline ?? 'la libreria di amelie'}</div>
        </div>
      </div>

      <nav className="flex-1 px-2.5 py-3">
        <div className="hidden side:block px-2.5 pb-2 pt-1.5 text-[11px] uppercase tracking-[0.06em] text-faint">
          {t('common.menu')}
        </div>
        {mainItems.map(item => (
          <NavRow key={item.to} {...item} count={counts[item.to]} />
        ))}
      </nav>

      {/* Zona utente (S36): Profilo/Impostazioni sopra il footer, separatore in alto.
          UX: ESCI è una voce di menù con icona, sotto Impostazioni (non più nel footer). */}
      <div className="border-t border-line px-2.5 py-2 mob:px-2 mob:py-2">
        {userItems.map(item => (
          <NavRow key={item.to} {...item} secondary />
        ))}
        <LogoutRow disabled={logout.isPending} label={t('common.logout')} onLogout={onLogout} />
      </div>

      <div className="hidden side:block border-t border-line px-3 py-3">
        <div className="flex items-center gap-2.5">
          <Avatar src={me?.avatar} name={session?.username} className="h-8 w-8 shrink-0 text-[13px]" />
          <div className="min-w-0 flex-1">
            <div className="truncate text-[13px] font-semibold">{session?.username}</div>
            <div className="text-[11px] text-faint">{session?.role}</div>
          </div>
        </div>
      </div>
    </aside>
  )
}

/**
 * UX: voce di menù "Esci" (azione, non rotta) — stesso stile delle voci
 * secondarie della zona utente (icona + etichetta), sotto Impostazioni.
 */
function LogoutRow({ disabled, label, onLogout }: { disabled: boolean; label: string; onLogout: () => void }) {
  return (
    <button
      type="button"
      disabled={disabled}
      onClick={onLogout}
      title={label}
      aria-label={label}
      className="mb-0.5 flex w-full items-center justify-center gap-2.5 rounded-lg px-2.5 py-1.5 text-[12.5px] font-medium text-faint hover:bg-hover hover:text-fg side:justify-start disabled:cursor-not-allowed disabled:opacity-60"
    >
      <IconLogout className="shrink-0 text-faint" />
      <span className="hidden side:inline">{label}</span>
    </button>
  )
}

function NavRow({
  to,
  label,
  icon: Icon,
  end,
  count,
  secondary
}: NavItem & { count?: number; secondary?: boolean }) {
  const { t } = useI18n()
  return (
    <NavLink
      to={to}
      end={end}
      className={({ isActive }) =>
        cn(
          'mb-0.5 flex w-full items-center justify-center gap-2.5 rounded-lg px-2.5 py-2 text-[13.5px] font-medium text-fg hover:bg-hover',
          secondary && 'py-1.5 text-[12.5px] text-faint hover:text-fg',
          'side:justify-start',
          isActive && 'bg-primary-soft font-semibold text-primary-hover'
        )
      }
    >
      {({ isActive }) => (
        <>
          <Icon className={cn('shrink-0', secondary && !isActive ? 'text-faint' : isActive ? 'text-primary' : 'text-muted')} />
          <span className="hidden side:inline">{t(label)}</span>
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
