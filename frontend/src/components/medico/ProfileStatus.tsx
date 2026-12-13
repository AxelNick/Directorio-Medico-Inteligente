import type { DoctorProfileStatus } from '../../data/api'
import { StatusBadge, type BadgeTone } from '../admin/UserStatusBadge'

const statuses: Record<DoctorProfileStatus, { label: string; tone: BadgeTone; hint: string }> = {
  PENDIENTE_REVISION: { label: 'Pendiente de revisión', tone: 'warning', hint: 'Un administrador revisará tu perfil. Mientras tanto no aparece en el directorio.' },
  APROBADO: { label: 'Aprobado', tone: 'positive', hint: 'Tu perfil se muestra en el directorio mientras tu colegiatura esté verificada.' },
  SUSPENDIDO: { label: 'Suspendido', tone: 'negative', hint: 'Tu perfil está suspendido y no se muestra en el directorio. Comunícate con un administrador.' },
  DESHABILITADO: { label: 'Deshabilitado', tone: 'neutral', hint: 'Tu perfil está deshabilitado y no se muestra en el directorio.' },
}

export function ProfileStatusBadge({ estado }: { estado: DoctorProfileStatus }) {
  return <StatusBadge tone={statuses[estado].tone}>Perfil: {statuses[estado].label}</StatusBadge>
}

export const profileStatusHint = (estado: DoctorProfileStatus) => statuses[estado].hint

/** Verdadero cuando el guardado devolvió a revisión un perfil que estaba aprobado. */
export const returnedToReview = (before?: DoctorProfileStatus, after?: DoctorProfileStatus) =>
  before === 'APROBADO' && after === 'PENDIENTE_REVISION'
