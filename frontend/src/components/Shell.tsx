import { useEffect, useRef, type MouseEvent, type ReactNode } from 'react'
import { Link, NavLink, useLocation } from 'react-router-dom'
import { useDemo, usePositions } from '../api/hooks.ts'
import { date } from '../lib/format.ts'
import { assetUrl } from '../lib/assets.ts'
import { LEGAL } from '../lib/legal.ts'
import { MENU } from '../lib/menu.ts'
import { usePortfolio } from '../state/portfolio.tsx'
import { ThemeToggle } from './ThemeToggle.tsx'

/**
 * Marco común: jaspeado con las placas de marca y menú (lo único decorativo, una vez por pantalla), contenido y
 * pie legal. `tall` es la cabecera alta de Inicio, donde flota la tarjeta del patrimonio.
 */
export function Shell({ tall = false, children }: { tall?: boolean; children: ReactNode }) {
  const { pathname } = useLocation()
  const menu = useRef<HTMLElement>(null)

  // En pantallas estrechas el menú se desliza: se centra la sección en la que se está.
  useEffect(() => {
    const nav = menu.current
    const active = nav?.querySelector<HTMLElement>('a.active')
    if (nav && active) nav.scrollLeft = active.offsetLeft - (nav.clientWidth - active.offsetWidth) / 2
  }, [pathname])

  function skipToContent(event: MouseEvent) {
    // Con rutas en el hash no se puede usar un ancla normal: se mueve el foco a mano.
    event.preventDefault()
    document.getElementById('contenido')?.focus()
  }

  return (
    <div className={`shell${tall ? ' shell-tall' : ''}`}>
      <a href="#contenido" className="skip-link" onClick={skipToContent}>Saltar al contenido</a>
      <DemoStrip />
      <header className="marble" aria-label="Cabecera">
        <div className="marble-image" style={{ backgroundImage: `url(${assetUrl('guarda.jpg')})` }} aria-hidden="true" />
        <div className="plates">
          <Link to="/" className="plate brand" aria-label="CFinance, inicio">
            <img src={assetUrl('logo.png')} width={32} height={32} alt="" />
            <span className="serif">Finance</span>
          </Link>
          <nav className="plate menu" aria-label="Principal" ref={menu}>
            {MENU.map((item) => (
              <NavLink key={item.to} to={item.to} end={item.to === '/'} className={({ isActive }) => (isActive ? 'active' : '')}>
                {item.label}
              </NavLink>
            ))}
          </nav>
          <ThemeToggle />
        </div>
      </header>
      <div id="contenido" className="content" tabIndex={-1}>{children}</div>
      <Footer />
    </div>
  )
}

/** En la demo pública, en todas las pantallas: qué se está viendo, de dónde salen los datos y de cuándo son. */
function DemoStrip() {
  const demo = useDemo()
  if (!demo.data) return null
  return (
    <p className="demo-strip">
      <strong>Demo con una cartera ficticia, de solo lectura.</strong>{' '}
      Datos de Yahoo Finance, uso demostrativo, hasta el {date(demo.data.cutOffDate)}.
      {import.meta.env.VITE_DEMO_HOME && (
        <>{' '}<a href={import.meta.env.VITE_DEMO_HOME}>Volver al portfolio</a></>
      )}
    </p>
  )
}

function Footer() {
  const { portfolio } = usePortfolio()
  const positions = usePositions(portfolio.id)
  const valuation = positions.data?.valuationDate ?? null
  return (
    <footer className="legal">
      <p className="legal-note">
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
