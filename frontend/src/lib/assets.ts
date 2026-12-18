/** Ruta de un fichero de `public/` respetando la base de la aplicación (la demo cuelga de /Cfinance/). */
export function assetUrl(name: string): string {
  return `${import.meta.env.BASE_URL}${name}`
}
