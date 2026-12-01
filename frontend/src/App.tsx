import { useEffect, useRef, type ReactNode } from 'react'
import { Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { Layout } from './components/layout'
import { BooksPage } from './pages/BooksPage'
import { MembersPage } from './pages/MembersPage'
import { LoansPage } from './pages/LoansPage'
import { LocationsPage } from './pages/LocationsPage'
import { DashboardPage } from './pages/DashboardPage'
import { SettingsPage } from './pages/SettingsPage'
import { NotificationsPage } from './pages/NotificationsPage'
import { ProfilePage } from './pages/ProfilePage'
import { GuidePage } from './pages/GuidePage'
import { AssistantPage } from './pages/AssistantPage'
import { LoginPage } from './pages/LoginPage'
import { getSession } from './lib/auth'
import { useToast } from './lib/toast'
import { useI18n } from './i18n'

/**
 * FE9: guard delle rotte protette — senza sessione attiva si va a `/login`
 * (memorizza la destinazione per il ritorno dopo l'accesso).
 */
function RequireAuth() {
  const location = useLocation()
  const session = getSession()
  if (!session) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  return <Layout />
}

/**
 * AM4 (TAM4.1): guard di ruolo per le sezioni amministrate — `Impostazioni`
 * (e NS3: `Notifiche`) sono riservate agli Administrator.
 * Ruoli diversi → toast 403 + redirect a `/`.
 */
function RequireAdmin({ children }: { children: ReactNode }) {
  const session = getSession()
  const { toast } = useToast()
  const { t } = useI18n()
  const navigate = useNavigate()
  const done = useRef(false)
  const forbidden = !session || session.role !== 'ADMIN'

  useEffect(() => {
    if (!forbidden || done.current) return
    done.current = true
    toast(t('settings.forbiddenTitle'), t('settings.forbiddenMsg'), 'error')
    navigate('/', { replace: true })
  }, [forbidden, navigate, toast, t])

  if (forbidden) return null
  return <>{children}</>
}

/**
 * Rotte (HashRouter: nessuna configurazione di routing richiesta al backend).
 * FE9: `/login` pubblica, tutto il resto protetto da `RequireAuth`.
 * AM4: `/impostazioni` protetto da `RequireAdmin` (solo Administrator).
 */
export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<RequireAuth />}>
        <Route index element={<DashboardPage />} />
        <Route path="libri" element={<BooksPage />} />
        <Route path="iscritti" element={<MembersPage />} />
        <Route path="prestiti" element={<LoansPage />} />
        <Route path="posizioni" element={<LocationsPage />} />
        {/* AG3: assistente AI — tutti i ruoli autenticati */}
        <Route path="assistente" element={<AssistantPage />} />
        <Route path="profilo" element={<ProfilePage />} />
        <Route path="guida" element={<GuidePage />} />
        <Route path="impostazioni" element={<RequireAdmin><SettingsPage /></RequireAdmin>} />
        {/* NS3: notifiche email — solo Administrator */}
        <Route path="notifiche" element={<RequireAdmin><NotificationsPage /></RequireAdmin>} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
