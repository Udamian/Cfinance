import { Route, Routes, useLocation } from 'react-router-dom'
import { Shell } from './components/Shell.tsx'
import Ajustes from './screens/Ajustes.tsx'
import Analisis from './screens/Analisis.tsx'
import Comparador from './screens/Comparador.tsx'
import Efectivo from './screens/Efectivo.tsx'
import Escenarios from './screens/Escenarios.tsx'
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
        <Route path="/efectivo" element={<Efectivo />} />
        <Route path="/ajustes" element={<Ajustes />} />
        <Route path="/comparador" element={<Comparador />} />
        <Route path="/escenarios" element={<Escenarios />} />
        <Route path="*" element={<main className="page"><p className="state muted">Pantalla en construcción.</p></main>} />
      </Routes>
    </Shell>
  )
}
