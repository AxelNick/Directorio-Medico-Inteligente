import { Link } from 'react-router-dom'
import { AppShell, Notice } from '../components/AppShell'
import { AsistenteChat } from '../components/asistente/AsistenteChat'
import { isDemoMode } from '../data/service'
import { useSession } from '../session/SessionContext'
import { assistantModeOf } from '../components/asistente/AsistenteChat'

const INTRO = {
  visita: 'Describe tus molestias y el asistente te sugerirá una especialidad. Es una orientación informativa: no reemplaza una consulta médica.',
  paciente: 'Describe tus molestias y el asistente te dará una orientación y la especialidad con la que conviene sacar una cita. Es una orientación informativa: no reemplaza una consulta médica.',
  medico: 'Consulta entre colegas: respuestas breves que citan guías clínicas, manuales y estudios, con enlaces a las fuentes cuando la búsqueda los encuentra. Verifica siempre la fuente original.',
}

export function AsistentePage() {
  const { session } = useSession()
  const mode = assistantModeOf(session?.rol)
  return <AppShell eyebrow={isDemoMode ? 'ASISTENTE · DEMOSTRACIÓN' : 'ASISTENTE'} title="Asistente de orientación">
    <p className="mb-5 max-w-2xl text-sm leading-7 text-[#607785]">{INTRO[mode]}</p>
    <div className="mx-auto max-w-3xl space-y-5">
      {isDemoMode && <Notice>En el entorno de prueba las respuestas son simuladas. Escribe «simular caída» para ver el aviso de asistente no disponible.</Notice>}
      {mode === 'visita' && !isDemoMode && <Notice>Como visitante usas el asistente básico. <Link to="/ingresar" className="font-bold underline underline-offset-4">Inicia sesión como paciente</Link> para una orientación más completa.</Notice>}
      <AsistenteChat key={mode} />
      <p className="text-sm text-[#607785]">¿Prefieres buscar por tu cuenta? <Link to="/directorio" className="font-bold text-[#0F8B8D] underline underline-offset-4">Ir al directorio</Link></p>
    </div>
  </AppShell>
}
