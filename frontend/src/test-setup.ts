import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach } from 'vitest'

// Vitest no activa los globales, así que Testing Library no limpia el DOM sola entre pruebas.
afterEach(cleanup)
