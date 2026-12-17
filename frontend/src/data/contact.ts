export const MAX_CONTACT = 120

/** Misma regla que el backend: un teléfono (7 a 20 caracteres, al menos 7 dígitos) o un correo. */
export function contactError(value: string | null | undefined) {
  const text = normalizeContact(value)
  if (!text) return null
  if (text.length > MAX_CONTACT) return `El contacto admite hasta ${MAX_CONTACT} caracteres.`
  const isEmail = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(text)
  const isPhone = /^\+?[\d\s().-]{7,20}$/.test(text) && (text.match(/\d/g) ?? []).length >= 7
  return isEmail || isPhone ? null : 'El contacto debe ser un teléfono o un correo válido.'
}

export const normalizeContact = (value: string | null | undefined) => (value ?? '').trim().replace(/\s+/g, ' ') || null
