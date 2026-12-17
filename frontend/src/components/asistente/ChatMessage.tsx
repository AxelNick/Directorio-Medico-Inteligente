import { Link } from 'react-router-dom'
import type { TriageResponse, TriageSource } from '../../data/api'
import { EmergencyAlert } from './EmergencyAlert'
import { TriageFallback } from './TriageFallback'

export type ChatMsg =
  | { id: number; role: 'user'; text: string }
  | { id: number; role: 'assistant'; text?: string; triage?: TriageResponse; error?: string }

const bubble = 'max-w-[85%] rounded-2xl px-4 py-3 text-sm leading-6'
const manualLink = 'mt-3 inline-flex rounded-full border border-current px-4 py-2 text-sm font-bold underline-offset-4 hover:underline focus-visible:outline-3 focus-visible:outline-[#0F8B8D]'

const isWebLink = (url: string) => /^https?:\/\//i.test(url)

/** Fuentes del modo médico: solo enlaces http(s), abiertos en otra pestaña sin dar acceso a esta página. */
function Sources({ fuentes }: { fuentes: TriageSource[] }) {
  const links = fuentes.filter((source) => isWebLink(source.url))
  if (links.length === 0) return null
  return <div className="mt-3 border-t border-[#e5eeee] pt-3">
    <p className="text-xs font-bold uppercase tracking-wide text-[#0F8B8D]">Fuentes consultadas</p>
    <ol className="mt-1 list-decimal space-y-1 pl-5">{links.map((source) => <li key={source.url}>
      <a href={source.url} target="_blank" rel="noopener noreferrer" className="break-all font-semibold text-[#0F8B8D] underline underline-offset-4">{source.titulo}</a>
    </li>)}</ol>
  </div>
}

function Recommendation({ text }: { text: string }) {
  return <p className="mt-3 rounded-xl bg-[#eaf7f6] px-3 py-2 text-[#0b5f61]"><strong>Recomendación: </strong>{text}</p>
}

/**
 * Una burbuja del chat. Solo muestra lo que el backend decidió (emergencia, fallback, especialidad y orientación):
 * el cliente no interpreta síntomas ni diagnostica. Los textos se renderizan como texto, nunca como HTML.
 */
export function ChatMessage({ message }: { message: ChatMsg }) {
  if (message.role === 'user') {
    return <li className="flex justify-end"><p className={`${bubble} whitespace-pre-wrap bg-[#1E3A5F] text-white`}><span className="sr-only">Tú: </span>{message.text}</p></li>
  }
  const { triage, error, text } = message
  return <li className="flex justify-start"><div className={`${bubble} border border-[#dce9e9] bg-white text-[#173454]`}>
    <span className="sr-only">Asistente: </span>
    {text && <p>{text}</p>}
    {error && <div role="alert"><p className="text-[#893f32]">{error}</p><Link to="/directorio" className={`${manualLink} text-[#0F8B8D]`}>Buscar manualmente</Link></div>}
    {triage?.emergencia && <EmergencyAlert orientacion={triage.orientacion} />}
    {triage && !triage.emergencia && triage.fallback && <TriageFallback orientacion={triage.orientacion} especialidad={triage.especialidad} />}
    {triage && !triage.emergencia && !triage.fallback && triage.modo === 'medico' && <div>
      {triage.orientacion && <p className="whitespace-pre-wrap">{triage.orientacion}</p>}
      <Sources fuentes={triage.fuentes ?? []} />
    </div>}
    {triage && !triage.emergencia && !triage.fallback && triage.modo !== 'medico' && <div>
      {triage.orientacion && <p>{triage.orientacion}</p>}
      {triage.especialidad
        ? <><p className="mt-3 text-xs font-bold uppercase tracking-wide text-[#0F8B8D]">Especialidad sugerida</p>
          <p className="text-base font-bold">{triage.especialidad.nombre}</p>
          <Link to={`/directorio?especialidadId=${triage.especialidad.id}`} className={`${manualLink} text-[#0F8B8D]`}>Ver médicos de {triage.especialidad.nombre}</Link></>
        : <><p className="mt-2 text-[#607785]">No pude sugerir una especialidad del directorio con esa descripción.</p><Link to="/directorio" className={`${manualLink} text-[#0F8B8D]`}>Buscar manualmente</Link></>}
    </div>}
    {triage && !triage.emergencia && triage.recomendacion && <Recommendation text={triage.recomendacion} />}
  </div></li>
}
