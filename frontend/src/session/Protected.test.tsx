import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import type { Session } from '../data/api'
import { Protected } from './Protected'
import { SessionContext } from './SessionContext'

vi.mock('../data/service', () => ({ service: {}, isDemoMode: false, isDevApiMode: false }))

function renderAt(session: Session | null, restoring = false) {
  const value = { session, restoring, login: vi.fn(), logout: vi.fn() }
  render(
    <SessionContext.Provider value={value}>
      <MemoryRouter initialEntries={['/admin']}>
        <Routes>
          <Route path="/admin" element={<Protected role="ROLE_ADMIN"><p>Panel admin</p></Protected>} />
          <Route path="/ingresar" element={<p>Pantalla de ingreso</p>} />
          <Route path="/medico" element={<p>Área médica</p>} />
          <Route path="/paciente" element={<p>Área del paciente</p>} />
        </Routes>
      </MemoryRouter>
    </SessionContext.Provider>,
  )
}

const sessionOf = (rol: Session['rol']): Session => ({ token: 't', username: 'u@prueba.local', rol })

describe('Protected', () => {
  it('muestra el contenido al rol esperado', () => {
    renderAt(sessionOf('ROLE_ADMIN'))
    expect(screen.getByText('Panel admin')).toBeTruthy()
  })

  it('envía a ingresar cuando no hay sesión', () => {
    renderAt(null)
    expect(screen.getByText('Pantalla de ingreso')).toBeTruthy()
  })

  it('lleva a un médico a su propia área', () => {
    renderAt(sessionOf('ROLE_MEDICO'))
    expect(screen.getByText('Área médica')).toBeTruthy()
    expect(screen.queryByText('Panel admin')).toBeNull()
  })

  it('lleva a un paciente a su propia área', () => {
    renderAt(sessionOf('ROLE_PACIENTE'))
    expect(screen.getByText('Área del paciente')).toBeTruthy()
  })

  it('espera a restaurar la sesión antes de decidir', () => {
    renderAt(null, true)
    expect(screen.getByRole('status').textContent).toContain('Restaurando sesión')
    expect(screen.queryByText('Pantalla de ingreso')).toBeNull()
  })
})
