// Marcador de posición de la fase 0. La pantalla de Inicio real se construye en la fase 3
// siguiendo docs/design/design.md.
export default function App() {
  return (
    <div className="shell">
      <main>
        <h1>CFinance</h1>
        <p className="lead">
          Revisa cada compra con lo que se sabía ese día y lo que ocurrió después.
        </p>
        <p>Proyecto en construcción: fase 0, preparación.</p>
      </main>
      <footer className="legal">
        CFinance es un proyecto de portfolio con fines educativos y demostrativos. No constituye
        asesoramiento financiero ni una recomendación de compra o venta. Describe lo ocurrido con
        datos pasados; la rentabilidad pasada no garantiza resultados futuros.
      </footer>
    </div>
  )
}
