import type { DoctorSummary } from '../../data/api'

export const doctorName = (doctor: Pick<DoctorSummary, 'nombres' | 'apellidos'>) => `${doctor.nombres} ${doctor.apellidos}`.trim()

/** Convierte un contacto público en enlace de correo o teléfono; si no tiene ese formato se muestra como texto. */
export function contactHref(value: string) {
  const text = value.trim()
  if (/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(text)) return `mailto:${text}`
  if (/^\+?[\d\s().-]{7,20}$/.test(text)) return `tel:${text.replace(/[^\d+]/g, '')}`
  return null
}

export function doctorInitials(doctor: Pick<DoctorSummary, 'nombres' | 'apellidos'>) {
  return `${doctor.nombres.trim()[0] ?? ''}${doctor.apellidos.trim()[0] ?? ''}`.toUpperCase()
}
