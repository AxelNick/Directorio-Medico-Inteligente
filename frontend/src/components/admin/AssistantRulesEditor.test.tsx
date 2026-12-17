import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AssistantRule } from '../../data/api'
import { AssistantRulesEditor } from './AssistantRulesEditor'

const fake = vi.hoisted(() => ({
  listAssistantRules: vi.fn(),
  addAssistantRule: vi.fn(),
  deleteAssistantRule: vi.fn(),
  testAssistantRules: vi.fn(),
}))
vi.mock('../../data/service', () => ({ service: fake, isDemoMode: false, isDevApiMode: false }))

const rules: AssistantRule[] = [
  { id: 1, tipo: 'PROHIBIDO', tema: 'Matemáticas', idioma: 'en', termino: 'derivative', origen: 'SISTEMA' },
  { id: 2, tipo: 'EMERGENCIA', tema: 'Urgencias', idioma: 'es', termino: 'dolor de pecho', origen: 'SISTEMA' },
  { id: 3, tipo: 'EMERGENCIA', tema: 'Urgencias', idioma: 'qu', termino: 'sunquy nanay', origen: 'ADMIN' },
]

describe('AssistantRulesEditor', () => {
  beforeEach(() => {
    Object.values(fake).forEach((fn) => fn.mockReset())
    fake.listAssistantRules.mockResolvedValue(rules)
  })

  it('agrupa por tema e idioma y agrega un término al tipo elegido', async () => {
    fake.addAssistantRule.mockResolvedValue({ id: 9, tipo: 'PROHIBIDO', tema: 'Juegos de azar', idioma: 'es', termino: 'loterí*', origen: 'ADMIN' })
    render(<AssistantRulesEditor token="t" />)

    expect(screen.queryByText('Matemáticas · Inglés')).toBeNull()
    fireEvent.click(await screen.findByRole('button', { name: 'Ver los 1 términos de «Temas ajenos»' }))
    expect(screen.getByText('Matemáticas · Inglés')).toBeTruthy()
    fireEvent.change(screen.getByLabelText('Tema'), { target: { value: 'Juegos de azar' } })
    fireEvent.change(screen.getByLabelText('Término o frase'), { target: { value: 'loterí*' } })
    fireEvent.click(screen.getByRole('button', { name: 'Agregar a «Temas ajenos»' }))

    await waitFor(() => expect(fake.addAssistantRule).toHaveBeenCalledWith('t', { tipo: 'PROHIBIDO', tema: 'Juegos de azar', idioma: 'es', termino: 'loterí*' }))
    expect(await screen.findByText(/Rige desde la siguiente consulta/)).toBeTruthy()
  })

  it('las emergencias iniciales no se pueden quitar, las agregadas sí', async () => {
    fake.deleteAssistantRule.mockResolvedValue(undefined)
    render(<AssistantRulesEditor token="t" />)
    fireEvent.click(await screen.findByRole('tab', { name: /Emergencias \(2\)/ }))
    fireEvent.click(screen.getByRole('button', { name: /Ver los 2 términos/ }))

    expect(screen.queryByRole('button', { name: 'Quitar dolor de pecho' })).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Quitar sunquy nanay' }))

    await waitFor(() => expect(fake.deleteAssistantRule).toHaveBeenCalledWith('t', 3))
  })

  it('prueba una frase y muestra qué haría el asistente', async () => {
    fake.testAssistantRules.mockResolvedValue({
      normalizado: 'solve the derivative', emergencia: false, veredicto: 'FUERA_DE_ALCANCE', manipulacion: [], salud: [],
      prohibidos: ['derivative'], expresionMatematica: false, visita: 'Rechazada sin consultar a Gemini', paciente: 'Rechazada sin consultar a Gemini',
    })
    render(<AssistantRulesEditor token="t" />)
    await screen.findByRole('tab', { name: /Temas ajenos \(1\)/ })

    fireEvent.change(screen.getByLabelText(/Probar una frase/), { target: { value: 'Solve the d3rivative' } })
    fireEvent.click(screen.getByRole('button', { name: 'Probar' }))

    expect(await screen.findByText('Fuera de alcance')).toBeTruthy()
    expect(screen.getByText('derivative')).toBeTruthy()
  })
})
