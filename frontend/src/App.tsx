import { Route, Routes } from 'react-router-dom'
import { Layout } from './components/layout'
import { BooksPage } from './pages/BooksPage'
import { PlaceholderPage } from './pages/PlaceholderPage'

/**
 * Rotte (HashRouter: nessuna configurazione di routing richiesta al backend).
 * Dashboard/Iscritti/Prestiti arrivano in FE2.
 */
export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<PlaceholderPage title="Dashboard" note="In arrivo in FE2" />} />
        <Route path="libri" element={<BooksPage />} />
        <Route path="iscritti" element={<PlaceholderPage title="Iscritti" note="In arrivo in FE2" />} />
        <Route path="prestiti" element={<PlaceholderPage title="Prestiti" note="In arrivo in FE2" />} />
      </Route>
    </Routes>
  )
}
