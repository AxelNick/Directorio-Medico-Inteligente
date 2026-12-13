import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { StatusBadge, UserStatusBadge } from './UserStatusBadge'

describe('StatusBadge', () => {
  it('muestra el texto del estado', () => {
    render(<StatusBadge tone="positive">Aprobado</StatusBadge>)
    expect(screen.getByText('Aprobado')).toBeTruthy()
  })

  it('usa clases distintas para cada tono', () => {
    render(<>
      <StatusBadge tone="positive">Uno</StatusBadge>
      <StatusBadge tone="negative">Dos</StatusBadge>
    </>)
    expect(screen.getByText('Uno').className).not.toBe(screen.getByText('Dos').className)
  })

  it('marca como decorativo el punto de color', () => {
    const { container } = render(<StatusBadge tone="warning">Pendiente</StatusBadge>)
    expect(container.querySelector('[aria-hidden="true"]')).not.toBeNull()
  })

  it('UserStatusBadge indica cuenta habilitada', () => {
    render(<UserStatusBadge habilitado />)
    expect(screen.getByText('Habilitada')).toBeTruthy()
  })

  it('UserStatusBadge indica cuenta bloqueada', () => {
    render(<UserStatusBadge habilitado={false} />)
    expect(screen.getByText('Bloqueada')).toBeTruthy()
  })
})
