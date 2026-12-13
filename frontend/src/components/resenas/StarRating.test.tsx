import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { StarRating, StarRatingInput } from './StarRating'

describe('StarRating', () => {
  it('describe el puntaje para lectores de pantalla', () => {
    render(<StarRating value={4} />)
    expect(screen.getByRole('img', { name: '4 de 5 estrellas' })).toBeTruthy()
  })

  it('limita los valores por encima de 5', () => {
    render(<StarRating value={9} />)
    expect(screen.getByRole('img', { name: '5 de 5 estrellas' })).toBeTruthy()
  })

  it('limita los valores negativos a 0', () => {
    render(<StarRating value={-3} />)
    expect(screen.getByRole('img', { name: '0 de 5 estrellas' })).toBeTruthy()
  })
})

describe('StarRatingInput', () => {
  function setup(value: number, onChange = vi.fn(), disabled = false) {
    render(<>
      <p id="etiqueta">Tu puntuación</p>
      <StarRatingInput value={value} onChange={onChange} disabled={disabled} labelledBy="etiqueta" />
    </>)
    return onChange
  }

  it('muestra cinco opciones dentro de un grupo', () => {
    setup(0)
    expect(screen.getByRole('radiogroup', { name: 'Tu puntuación' })).toBeTruthy()
    expect(screen.getAllByRole('radio')).toHaveLength(5)
  })

  it('marca como seleccionada la estrella actual', () => {
    setup(3)
    expect(screen.getByRole('radio', { name: '3 estrellas' }).getAttribute('aria-checked')).toBe('true')
    expect(screen.getByRole('radio', { name: '2 estrellas' }).getAttribute('aria-checked')).toBe('false')
  })

  it('usa singular en la primera estrella', () => {
    setup(0)
    expect(screen.getByRole('radio', { name: '1 estrella' })).toBeTruthy()
  })

  it('avisa la puntuación elegida al hacer clic', () => {
    const onChange = setup(0)
    fireEvent.click(screen.getByRole('radio', { name: '4 estrellas' }))
    expect(onChange).toHaveBeenCalledWith(4)
  })

  it('sube y baja la puntuación con las flechas del teclado', () => {
    const onChange = setup(2)
    const current = screen.getByRole('radio', { name: '2 estrellas' })
    fireEvent.keyDown(current, { key: 'ArrowRight' })
    fireEvent.keyDown(current, { key: 'ArrowLeft' })
    expect(onChange).toHaveBeenNthCalledWith(1, 3)
    expect(onChange).toHaveBeenNthCalledWith(2, 1)
  })

  it('no cambia más allá de 5 con las flechas', () => {
    const onChange = setup(5)
    fireEvent.keyDown(screen.getByRole('radio', { name: '5 estrellas' }), { key: 'ArrowRight' })
    expect(onChange).toHaveBeenCalledWith(5)
  })

  it('deshabilita las opciones cuando se pide', () => {
    setup(0, vi.fn(), true)
    expect((screen.getByRole('radio', { name: '1 estrella' }) as HTMLButtonElement).disabled).toBe(true)
  })
})
