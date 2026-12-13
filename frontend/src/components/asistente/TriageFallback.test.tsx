import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { TriageFallback } from './TriageFallback'

function show(props: Parameters<typeof TriageFallback>[0]) {
  render(<MemoryRouter><TriageFallback {...props} /></MemoryRouter>)
  return screen.getByRole('link', { name: 'Buscar manualmente' }).getAttribute('href')
}

describe('TriageFallback', () => {
  it('avisa que el asistente no está disponible', () => {
    show({ orientacion: null, especialidad: null })
    expect(screen.getByRole('status').textContent).toContain('El asistente no está disponible')
  })

  it('abre el directorio sin filtro cuando no hay especialidad', () => {
    expect(show({ orientacion: null, especialidad: null })).toBe('/directorio')
  })

  it('conserva la especialidad sugerida como filtro del directorio', () => {
    expect(show({ orientacion: null, especialidad: { id: 2, nombre: 'Cardiología' } })).toBe('/directorio?especialidadId=2')
    expect(screen.getByText('Cardiología')).toBeTruthy()
  })

  it('ignora una especialidad con identificador inválido', () => {
    expect(show({ orientacion: null, especialidad: { id: 0, nombre: 'Sin id' } })).toBe('/directorio')
    expect(screen.queryByText('Sin id')).toBeNull()
  })

  it('muestra la orientación breve cuando el backend la envía', () => {
    show({ orientacion: 'Consulta a un médico general.', especialidad: null })
    expect(screen.getByText('Consulta a un médico general.')).toBeTruthy()
  })
})
