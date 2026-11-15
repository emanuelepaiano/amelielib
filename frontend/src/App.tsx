import { Route, Routes } from 'react-router-dom'
import { Layout } from './components/layout'
import { BooksPage } from './pages/BooksPage'
import { MembersPage } from './pages/MembersPage'
import { LoansPage } from './pages/LoansPage'
import { DashboardPage } from './pages/DashboardPage'

/**
 * Rotte (HashRouter: nessuna configurazione di routing richiesta al backend).
 */
export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<DashboardPage />} />
        <Route path="libri" element={<BooksPage />} />
        <Route path="iscritti" element={<MembersPage />} />
        <Route path="prestiti" element={<LoansPage />} />
      </Route>
    </Routes>
  )
}
