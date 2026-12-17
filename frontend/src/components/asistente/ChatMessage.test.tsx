import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import type { TriageResponse } from '../../data/api'
import { assistantModeOf } from './AsistenteChat'
import { ChatMessage } from './ChatMessage'

function renderTriage(triage: TriageResponse) {
  render(<MemoryRouter><ul><ChatMessage message={{ id: 1, role: 'assistant', triage }} /></ul></MemoryRouter>)
}

describe('ChatMessage', () => {
  it('cierra la orientación del paciente recomendando sacar una cita', () => {
    renderTriage({ emergencia: false, fallback: false, especialidad: { id: 7, nombre: 'Traumatología' }, modo: 'paciente',
      orientacion: 'Podría ser una lesión de ligamentos.', recomendacion: 'Para afinar esta orientación, saca una cita con un especialista en Traumatología.' })

    expect(screen.getByText('Podría ser una lesión de ligamentos.')).toBeTruthy()
    expect(screen.getByText(/saca una cita con un especialista en Traumatología/)).toBeTruthy()
    expect(screen.getByRole('link', { name: 'Ver médicos de Traumatología' })).toBeTruthy()
  })

  it('en modo médico muestra solo enlaces web seguros y sin especialidad sugerida', () => {
    renderTriage({ emergencia: false, fallback: false, especialidad: null, modo: 'medico',
      orientacion: 'De acuerdo con la guía NICE (2023), ...',
      fuentes: [{ titulo: 'nice.org.uk', url: 'https://www.nice.org.uk/guidance/ng136' }, { titulo: 'malicioso', url: 'javascript:alert(1)' }] })

    const link = screen.getByRole('link', { name: 'nice.org.uk' })
    expect(link.getAttribute('href')).toBe('https://www.nice.org.uk/guidance/ng136')
    expect(link.getAttribute('rel')).toBe('noopener noreferrer')
    expect(screen.queryByText('malicioso')).toBeNull()
    expect(screen.queryByText(/No pude sugerir/)).toBeNull()
  })

  it('el modo depende del rol de la sesión', () => {
    expect(assistantModeOf(undefined)).toBe('visita')
    expect(assistantModeOf('ROLE_PACIENTE')).toBe('paciente')
    expect(assistantModeOf('ROLE_MEDICO')).toBe('medico')
  })
})
