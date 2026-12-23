import type { ReactNode } from 'react'

/** Título de una pantalla y la pregunta que responde. */
export function PageHeader({ title, lead }: { title: string; lead: string }) {
  return (
    <>
      <h1 className="serif title">{title}</h1>
      <p className="lead">{lead}</p>
    </>
  )
}

/** «Lo más llamativo» (design.md, 7.8): un único hallazgo descriptivo por pantalla. */
export function Finding({ children }: { children: ReactNode }) {
  return <p className="finding finding-top"><strong>Lo más llamativo:</strong> {children}</p>
}
