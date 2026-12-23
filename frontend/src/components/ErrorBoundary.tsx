import { Component, type ReactNode } from 'react'

/**
 * Si algo falla al dibujar una pantalla, se explica y se ofrece recargar, en lugar de dejar la página en blanco.
 * El menú sigue fuera, así que también se puede ir a otra pantalla (la `key` por ruta lo reinicia).
 */
export class ErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  render() {
    if (!this.state.failed) return this.props.children
    return (
      <main className="page narrow">
        <h1 className="serif title">Algo ha fallado</h1>
        <p className="state muted" role="alert">No se ha podido dibujar esta pantalla. Tus datos no se han tocado.</p>
        <button type="button" className="action" onClick={() => window.location.reload()}>Recargar la página</button>
      </main>
    )
  }
}
