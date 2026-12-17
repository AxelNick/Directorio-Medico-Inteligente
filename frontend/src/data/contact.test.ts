import { describe, expect, it } from 'vitest'
import { contactError, normalizeContact } from './contact'

describe('contactError', () => {
  it('acepta vacío, teléfono y correo', () => {
    expect(contactError(null)).toBeNull()
    expect(contactError('   ')).toBeNull()
    expect(contactError('+51 1 555 0100')).toBeNull()
    expect(contactError('(01) 555-0100')).toBeNull()
    expect(contactError('consultorio@clinica.pe')).toBeNull()
  })

  it('rechaza texto libre y teléfonos cortos', () => {
    expect(contactError('Consultorio piso 3')).toMatch(/teléfono o un correo/)
    expect(contactError('12345')).toMatch(/teléfono o un correo/)
    expect(contactError('correo@sinpunto')).toMatch(/teléfono o un correo/)
  })

  it('rechaza más de 120 caracteres', () => {
    expect(contactError(`${'a'.repeat(116)}@x.pe`)).toMatch(/120/)
  })
})

describe('normalizeContact', () => {
  it('recorta, junta espacios y devuelve null si queda vacío', () => {
    expect(normalizeContact('  +51   1 555  0100 ')).toBe('+51 1 555 0100')
    expect(normalizeContact('  ')).toBeNull()
    expect(normalizeContact(undefined)).toBeNull()
  })
})
