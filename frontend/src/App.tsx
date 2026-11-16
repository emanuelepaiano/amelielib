import { Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { Layout } from './components/layout'
import { BooksPage } from './pages/BooksPage'
import { MembersPage } from './pages/MembersPage'
import { LoansPage } from './pages/LoansPage'
import { DashboardPage } from './pages/DashboardPage'
import { LoginPage } from './pages/LoginPage'
import { getSession } from './lib/auth'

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
 * Rotte (HashRouter: nessuna configurazione di routing richiesta al backend).
 * FE9: `/login` pubblica, tutto il resto protetto da `RequireAuth`.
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
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
