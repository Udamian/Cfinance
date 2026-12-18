import type { ReactNode } from 'react'

/** Control de formulario con su etiqueta, una ayuda opcional y los problemas que devolvió la validación. */
export function Field({ label, problems, hint, children }: { label: string; problems?: string[]; hint?: ReactNode; children: ReactNode }) {
  return (
    <label className="field">
      <span>{label}</span>
      {children}
      {hint && <span className="hint">{hint}</span>}
      {problems?.map((p) => <span key={p} className="problem" role="alert">{p}</span>)}
    </label>
  )
}
