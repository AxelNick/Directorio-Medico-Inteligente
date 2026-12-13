import { Navigate } from 'react-router-dom'
import type { Role } from '../data/api'
import { useSession } from './SessionContext'
import { rolePath } from './roles'

export function Protected({ role, children }: { role: Role; children: React.ReactNode }) {
  const { session, restoring } = useSession()
  if (restoring) return <main className="grid min-h-screen place-items-center bg-[#f4f9f9] text-[#173454]" role="status">Restaurando sesión…</main>
  if (!session) return <Navigate to="/ingresar" replace />
  if (session.rol !== role) return <Navigate to={rolePath(session.rol)} replace />
  return children
}
