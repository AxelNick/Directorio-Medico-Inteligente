import { fireEvent, render, screen, within } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { ModerationTable, type ModerationColumn } from './ModerationTable'

interface Row { id: number; nombre: string; estado: string }

const rows: Row[] = [
  { id: 1, nombre: 'Ana Torres', estado: 'Pendiente' },
  { id: 2, nombre: 'Luis Rojas', estado: 'Aprobado' },
]
const columns: ModerationColumn<Row>[] = [
  { id: 'nombre', header: 'Médico', cell: (row) => row.nombre },
  { id: 'estado', header: 'Estado', cell: (row) => row.estado },
]

describe('ModerationTable', () => {
  it('nombra la tabla con el texto de caption', () => {
    render(<ModerationTable caption="Médicos pendientes" columns={columns} rows={rows} rowKey={(row) => row.id} />)
    expect(screen.getByRole('table', { name: 'Médicos pendientes' })).toBeTruthy()
  })

  it('crea una fila por registro más la cabecera', () => {
    render(<ModerationTable caption="Médicos" columns={columns} rows={rows} rowKey={(row) => row.id} />)
    const table = screen.getByRole('table')
    expect(within(table).getAllByRole('row')).toHaveLength(3)
  })

  it('usa la primera columna como encabezado de fila', () => {
    render(<ModerationTable caption="Médicos" columns={columns} rows={rows} rowKey={(row) => row.id} />)
    expect(screen.getByRole('rowheader', { name: 'Ana Torres' })).toBeTruthy()
  })

  it('no agrega la columna de acciones si no se indican acciones', () => {
    render(<ModerationTable caption="Médicos" columns={columns} rows={rows} rowKey={(row) => row.id} />)
    expect(screen.queryByRole('columnheader', { name: 'Acciones' })).toBeNull()
  })

  it('ejecuta la acción con la fila correspondiente', () => {
    const onApprove = vi.fn()
    render(<ModerationTable caption="Médicos" columns={columns} rows={rows} rowKey={(row) => row.id}
      actions={(row) => <button type="button" onClick={() => onApprove(row.id)}>Aprobar {row.nombre}</button>} />)
    const table = screen.getByRole('table')
    expect(within(table).getByRole('columnheader', { name: 'Acciones' })).toBeTruthy()
    fireEvent.click(within(table).getByRole('button', { name: 'Aprobar Luis Rojas' }))
    expect(onApprove).toHaveBeenCalledWith(2)
  })

  it('ofrece también la lista para pantallas pequeñas', () => {
    render(<ModerationTable caption="Médicos" columns={columns} rows={rows} rowKey={(row) => row.id} />)
    expect(within(screen.getByRole('list', { name: 'Médicos' })).getAllByRole('listitem')).toHaveLength(2)
  })
})
