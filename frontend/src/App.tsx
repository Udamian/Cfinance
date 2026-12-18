import { Route, Routes, useLocation } from 'react-router-dom'
import { Shell } from './components/Shell.tsx'
import Analisis from './screens/Analisis.tsx'
import Inicio from './screens/Inicio.tsx'
import Operaciones from './screens/Operaciones.tsx'

export default function App() {
  const { pathname } = useLocation()
  return (
    <Shell tall={pathname === '/'}>
      <Routes>
        <Route path="/" element={<Inicio />} />
        <Route path="/operaciones" element={<Operaciones />} />
        <Route path="/analisis" element={<Analisis />} />
        <Route path="*" element={<main className="page"><p className="state muted">Pantalla en construcción.</p></main>} />
      </Routes>
    </Shell>
  )
}
