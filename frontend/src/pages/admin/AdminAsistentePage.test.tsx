import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AssistantStatus } from '../../data/api'
import { SessionContext } from '../../session/SessionContext'
import { AdminAsistentePage } from './AdminAsistentePage'

const fake = vi.hoisted(() => ({
  getAssistantStatus: vi.fn(),
  setAssistantLlm: vi.fn(),
  addLlmKey: vi.fn(),
  setLlmKeyActive: vi.fn(),
  deleteLlmKey: vi.fn(),
  listAssistantRules: vi.fn(),
}))
vi.mock('../../data/service', () => ({ service: fake, isDemoMode: false, isDevApiMode: false }))

const status = (overrides: Partial<AssistantStatus> = {}): AssistantStatus => ({
  usarLlm: true, modelo: 'gemini-flash-lite-latest', limiteDiarioPorClave: 500, limitePorMinuto: 15, proximoReinicio: '2026-12-17T08:00:00Z',
  ejemplosAprendidos: 3, prohibiciones: ['derivada de', 'python'],
  claves: [
    { id: 1, alias: 'Servidor (.env) 1', huella: 'aaaaaaaaaaaa', final4: 'x9Qa', origen: 'ENTORNO', activa: true, legible: true, usadas: 500, limite: 500, agotada: false },
    { id: 2, alias: 'Cuenta de Ana', huella: 'bbbbbbbbbbbb', final4: 'Zt01', origen: 'ADMIN', activa: true, legible: true, usadas: 5, limite: 500, agotada: false },
  ],
  ...overrides,
})

function renderPage() {
  render(<SessionContext.Provider value={{ session: { token: 't', username: 'admin@prueba.local', rol: 'ROLE_ADMIN' }, restoring: false, login: vi.fn(), logout: vi.fn() }}>
    <MemoryRouter><AdminAsistentePage /></MemoryRouter>
  </SessionContext.Provider>)
}

describe('AdminAsistentePage', () => {
  beforeEach(() => {
    Object.values(fake).forEach((fn) => fn.mockReset())
    fake.listAssistantRules.mockResolvedValue([])
  })

  it('muestra la cuota usada por clave sin exponer las claves', async () => {
    fake.getAssistantStatus.mockResolvedValue(status())
    renderPage()

    expect(await screen.findByText('505 / 1000')).toBeTruthy()
    expect(screen.getAllByText('Agotada hoy').length).toBeGreaterThan(0)
    expect(screen.getAllByText('5 de 500 consultas').length).toBeGreaterThan(0)
    expect(screen.getAllByText(/…Zt01/).length).toBeGreaterThan(0)
  })

  it('apagar una clave llama al backend con su id', async () => {
    fake.getAssistantStatus.mockResolvedValue(status())
    fake.setLlmKeyActive.mockResolvedValue(status())
    renderPage()
    const table = await screen.findByRole('table')

    fireEvent.click(within(table).getAllByRole('button', { name: 'Apagar' })[1])

    await waitFor(() => expect(fake.setLlmKeyActive).toHaveBeenCalledWith('t', 2, false))
  })

  it('guarda una clave nueva y limpia el campo', async () => {
    fake.getAssistantStatus.mockResolvedValue(status())
    fake.addLlmKey.mockResolvedValue(status())
    renderPage()
    const secret = await screen.findByLabelText('Clave de API')

    fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Cuenta de Luis' } })
    fireEvent.change(secret, { target: { value: 'corta' } })
    fireEvent.click(screen.getByRole('button', { name: 'Guardar clave' }))
    expect(await screen.findByText(/Pega la clave completa/)).toBeTruthy()
    expect(fake.addLlmKey).not.toHaveBeenCalled()

    fireEvent.change(secret, { target: { value: 'AIzaSyEnsayoNoRealParaPruebas000001' } })
    fireEvent.click(screen.getByRole('button', { name: 'Guardar clave' }))

    await waitFor(() => expect(fake.addLlmKey).toHaveBeenCalledWith('t', 'Cuenta de Luis', 'AIzaSyEnsayoNoRealParaPruebas000001'))
    await waitFor(() => expect((secret as HTMLInputElement).value).toBe(''))
    expect(secret.getAttribute('type')).toBe('password')
  })

  it('avisa si Gemini está encendido sin claves utilizables', async () => {
    fake.getAssistantStatus.mockResolvedValue(status({ claves: [] }))
    renderPage()

    expect(await screen.findByText(/No hay claves encendidas/)).toBeTruthy()
    expect(screen.getByText('Aún no hay claves. Agrega una abajo.')).toBeTruthy()
  })
})
