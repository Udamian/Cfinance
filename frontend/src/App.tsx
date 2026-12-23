import { useEffect } from 'react'
import { Link, Route, Routes, useLocation } from 'react-router-dom'
import { ErrorBoundary } from './components/ErrorBoundary.tsx'
import { Shell } from './components/Shell.tsx'
import { MENU } from './lib/menu.ts'
import Ajustes from './screens/Ajustes.tsx'
import Analisis from './screens/Analisis.tsx'
import Comparador from './screens/Comparador.tsx'
import Efectivo from './screens/Efectivo.tsx'
import Escenarios from './screens/Escenarios.tsx'
import Inicio from './screens/Inicio.tsx'
import Operaciones from './screens/Operaciones.tsx'

export default function App() {
  const { pathname } = useLocation()

  useEffect(() => {
    const section = MENU.find((item) => item.to === pathname)
    document.title = section && pathname !== '/' ? `${section.label} · CFinance` : 'CFinance'
    window.scrollTo(0, 0)
  }, [pathname])

  return (
    <Shell tall={pathname === '/'}>
      <ErrorBoundary key={pathname}>
        <Routes>
          <Route path="/" element={<Inicio />} />
          <Route path="/operaciones" element={<Operaciones />} />
          <Route path="/analisis" element={<Analisis />} />
          <Route path="/comparador" element={<Comparador />} />
          <Route path="/escenarios" element={<Escenarios />} />
          <Route path="/efectivo" element={<Efectivo />} />
          <Route path="/ajustes" element={<Ajustes />} />
          <Route path="*" element={<NotFound />} />
        </Routes>
      </ErrorBoundary>
    </Shell>
  )
}

function NotFound() {
  return (
    <main className="page narrow">
      <h1 className="serif title">Esta pantalla no existe</h1>
      <p className="state muted">La dirección no corresponde a ninguna sección.</p>
      <Link to="/" className="action">Volver a Inicio</Link>
    </main>
  )
}
