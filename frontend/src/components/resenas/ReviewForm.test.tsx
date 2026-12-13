import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../data/api'
import { service } from '../../data/service'
import { ReviewForm } from './ReviewForm'

vi.mock('../../data/service', () => ({
  service: { createReview: vi.fn() },
  isDemoMode: false,
  isDevApiMode: false,
}))

const createReview = vi.mocked(service.createReview)

function setup() {
  const onCreated = vi.fn()
  render(<ReviewForm token="token-1" medicoId={15} onCreated={onCreated} />)
  return onCreated
}

function enviar() {
  fireEvent.click(screen.getByRole('button', { name: 'Enviar opinión' }))
}

describe('ReviewForm', () => {
  beforeEach(() => { createReview.mockReset() })

  it('pide una puntuación antes de enviar', () => {
    setup()
    enviar()
    expect(screen.getByRole('alert').textContent).toContain('Elige una puntuación')
    expect(createReview).not.toHaveBeenCalled()
  })

  it('envía la puntuación y el comentario sin espacios sobrantes', async () => {
    createReview.mockResolvedValue({ id: 1, puntuacion: 4, comentario: 'Muy atento', fechaCreacion: '2026-12-01T10:00:00Z' })
    const onCreated = setup()
    fireEvent.click(screen.getByRole('radio', { name: '4 estrellas' }))
    fireEvent.change(screen.getByLabelText(/Comentario/), { target: { value: '  Muy atento  ' } })
    enviar()
    await waitFor(() => expect(onCreated).toHaveBeenCalledTimes(1))
    expect(createReview).toHaveBeenCalledWith('token-1', 15, { puntuacion: 4, comentario: 'Muy atento' })
    expect(screen.getByRole('status').textContent).toContain('Tu reseña se registró')
  })

  it('explica que solo se permite una reseña cuando el servidor responde 409', async () => {
    createReview.mockRejectedValue(new ApiError(409, 'Duplicada'))
    const onCreated = setup()
    fireEvent.click(screen.getByRole('radio', { name: '5 estrellas' }))
    enviar()
    await waitFor(() => expect(screen.getByRole('status').textContent).toContain('Ya calificaste'))
    expect(onCreated).not.toHaveBeenCalled()
  })

  it('pide ingresar de nuevo cuando la sesión venció (401)', async () => {
    createReview.mockRejectedValue(new ApiError(401, 'No autenticado'))
    setup()
    fireEvent.click(screen.getByRole('radio', { name: '3 estrellas' }))
    enviar()
    await waitFor(() => expect(screen.getByRole('alert').textContent).toContain('Tu sesión venció'))
  })

  it('muestra el mensaje del servidor ante otros errores', async () => {
    createReview.mockRejectedValue(new ApiError(400, 'Puntuación fuera de rango'))
    setup()
    fireEvent.click(screen.getByRole('radio', { name: '2 estrellas' }))
    enviar()
    await waitFor(() => expect(screen.getByRole('alert').textContent).toContain('Puntuación fuera de rango'))
  })

  it('cuenta los caracteres del comentario', () => {
    setup()
    fireEvent.change(screen.getByLabelText(/Comentario/), { target: { value: 'Excelente' } })
    expect(screen.getByText('9/500')).toBeTruthy()
  })
})
