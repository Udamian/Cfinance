import type { ReactNode } from 'react'
import { Link, NavLink } from 'react-router-dom'
import { usePositions } from '../api/hooks.ts'
import { date } from '../lib/format.ts'
import { assetUrl } from '../lib/assets.ts'
import { usePortfolio } from '../state/portfolio.tsx'

const MENU = [
  { to: '/', label: 'Inicio', end: true },
  { to: '/operaciones', label: 'Operaciones' },
  { to: '/analisis', label: 'Análisis' },
  { to: '/comparador', label: 'Comparador' },
  { to: '/escenarios', label: 'Escenarios' },
  { to: '/efectivo', label: 'Efectivo' },
  { to: '/ajustes', label: 'Ajustes' },
]

const LEGAL =
  'CFinance es un proyecto de portfolio con fines educativos y demostrativos. No constituye asesoramiento ' +
  'financiero ni una recomendación de compra o venta. Describe lo ocurrido con datos pasados; la rentabilidad ' +
  'pasada no garantiza resultados futuros.'

/**
 * Marco común: jaspeado con las placas de marca y menú (lo único decorativo, una vez por pantalla), contenido y
 * pie legal. `tall` es la cabecera alta de Inicio, donde flota la tarjeta del patrimonio.
 */
export function Shell({ tall = false, children }: { tall?: boolean; children: ReactNode }) {
  return (
    <div className={`shell${tall ? ' shell-tall' : ''}`}>
      <header className="marble" aria-label="Cabecera">
        <div className="marble-image" style={{ backgroundImage: `url(${assetUrl('guarda.jpg')})` }} aria-hidden="true" />
        <div className="plates">
          <Link to="/" className="plate brand" aria-label="CFinance, inicio">
            <img src={assetUrl('logo.png')} width={32} height={32} alt="" />
            <span className="serif">Finance</span>
          </Link>
          <nav className="plate menu" aria-label="Principal">
            {MENU.map((item) => (
              <NavLink key={item.to} to={item.to} end={item.end} className={({ isActive }) => (isActive ? 'active' : '')}>
                {item.label}
              </NavLink>
            ))}
          </nav>
        </div>
      </header>
      {children}
      <Footer />
    </div>
  )
}

function Footer() {
  const { portfolio } = usePortfolio()
  const positions = usePositions(portfolio.id)
  const valuation = positions.data?.valuationDate ?? null
  return (
    <footer className="legal">
      <p className="legal-text">
        {LEGAL}
        {portfolio.demo ? ' La cartera mostrada es ficticia.' : ''}
      </p>
      <p className="legal-data">
        <span>Datos a {date(valuation)} · Cierre diario</span>
        {portfolio.demo && <span>Cartera ficticia</span>}
      </p>
    </footer>
  )
}
