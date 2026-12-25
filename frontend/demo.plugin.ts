import { cpSync, existsSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import type { Plugin } from 'vite'

/**
 * Compilación de la demo (`npm run build:demo`): mete en el sitio los JSON que ha generado `cfinance-demo`.
 * Los datos no están en el repositorio; `DEMO_DATA_DIR` permite cogerlos de otra carpeta.
 */
export function demoData(): Plugin {
  let out = ''
  let data = ''
  return {
    name: 'cfinance-demo-data',
    apply: 'build',
    configResolved(config) {
      out = resolve(config.root, config.build.outDir)
      data = resolve(config.root, process.env.DEMO_DATA_DIR ?? 'demo-data')
    },
    buildStart() {
      if (!existsSync(resolve(data, 'meta.json'))) {
        this.error(`No hay datos de la demo en ${data}. Genéralos antes: python -m cfinance_collector.demo`)
      }
    },
    closeBundle() {
      if (!existsSync(out)) return
      cpSync(data, resolve(out, 'data'), { recursive: true })
      // GitHub Pages: que sirva los ficheros tal cual, sin pasarlos por Jekyll.
      writeFileSync(resolve(out, '.nojekyll'), '')
    },
  }
}
