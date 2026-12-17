import { useEffect, useMemo, useState } from 'react'
import type { AssistantRule, RuleTestResult, RuleType } from '../../data/api'
import { service } from '../../data/service'
import { Notice, fieldClass, primaryClass, secondaryClass } from '../AppShell'

const cardClass = 'overflow-hidden rounded-[22px] border border-[#dce9e9] bg-white shadow-sm'

const TYPES: { id: RuleType; label: string; help: string }[] = [
  { id: 'PROHIBIDO', label: 'Temas ajenos', help: 'Se rechazan sin gastar cuota, salvo que la consulta también tenga una señal de salud.' },
  { id: 'MANIPULACION', label: 'Manipulación', help: 'Intentos de cambiar las instrucciones del asistente. Se rechazan siempre.' },
  { id: 'SALUD', label: 'Señales de salud', help: 'Hacen que la consulta se atienda aunque mencione un tema ajeno («fui derivada al cardiólogo»).' },
  { id: 'EMERGENCIA', label: 'Emergencias', help: 'Muestran la alerta de urgencia de inmediato. Las iniciales no se pueden quitar.' },
]

const LANGUAGES: { id: string; label: string }[] = [
  { id: 'es', label: 'Español' }, { id: 'en', label: 'Inglés' }, { id: 'pt', label: 'Portugués' }, { id: 'qu', label: 'Quechua' },
  { id: 'fr', label: 'Francés' }, { id: 'it', label: 'Italiano' }, { id: 'de', label: 'Alemán' }, { id: 'otro', label: 'Otro' },
]
const languageLabel = (id: string) => LANGUAGES.find((item) => item.id === id)?.label ?? id

const VERDICTS: Record<RuleTestResult['veredicto'], string> = {
  SALUD: 'Consulta de salud', FUERA_DE_ALCANCE: 'Fuera de alcance', SIN_SENAL: 'Sin señales reconocidas',
}

/**
 * Editor de las reglas del asistente por tipo e idioma, con una prueba de frases que no gasta cuota.
 * Las listas son un atajo para ahorrar cuota: la barrera real es que Gemini solo responde temas de salud.
 */
export function AssistantRulesEditor({ token }: { token: string }) {
  const [rules, setRules] = useState<AssistantRule[] | null>(null)
  const [loadError, setLoadError] = useState('')
  const [type, setType] = useState<RuleType>('PROHIBIDO')
  const [topic, setTopic] = useState('')
  const [language, setLanguage] = useState('es')
  const [term, setTerm] = useState('')
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState<{ tone: 'success' | 'error'; text: string } | null>(null)
  const [phrase, setPhrase] = useState('')
  const [result, setResult] = useState<RuleTestResult | null>(null)
  const [showList, setShowList] = useState(false)

  useEffect(() => {
    let active = true
    service.listAssistantRules(token).then((data) => { if (active) setRules(data) })
      .catch((cause: unknown) => { if (active) setLoadError(cause instanceof Error ? cause.message : 'No se pudieron cargar las reglas.') })
    return () => { active = false }
  }, [token])

  const groups = useMemo(() => {
    const map = new Map<string, AssistantRule[]>()
    for (const rule of rules ?? []) {
      if (rule.tipo !== type) continue
      const key = `${rule.tema}|${rule.idioma}`
      map.set(key, [...(map.get(key) ?? []), rule])
    }
    return [...map.entries()].sort(([a], [b]) => a.localeCompare(b, 'es'))
  }, [rules, type])
  const count = (id: RuleType) => rules?.filter((rule) => rule.tipo === id).length ?? 0
  const current = TYPES.find((item) => item.id === type)!

  async function add(event: React.FormEvent) {
    event.preventDefault()
    if (term.trim().replace(/\*$/, '').length < 3) { setNotice({ tone: 'error', text: 'El término debe tener al menos 3 letras.' }); return }
    setBusy(true); setNotice(null)
    try {
      const created = await service.addAssistantRule(token, { tipo: type, tema: topic.trim(), idioma: language, termino: term.trim() })
      setRules((list) => [...(list ?? []), created])
      setTerm('')
      setNotice({ tone: 'success', text: `«${created.termino}» agregado. Rige desde la siguiente consulta.` })
    } catch (cause) {
      setNotice({ tone: 'error', text: cause instanceof Error ? cause.message : 'No se pudo agregar el término.' })
    } finally { setBusy(false) }
  }

  async function remove(rule: AssistantRule) {
    setBusy(true); setNotice(null)
    try {
      await service.deleteAssistantRule(token, rule.id)
      setRules((list) => (list ?? []).filter((item) => item.id !== rule.id))
      setNotice({ tone: 'success', text: `«${rule.termino}» quitado.` })
    } catch (cause) {
      setNotice({ tone: 'error', text: cause instanceof Error ? cause.message : 'No se pudo quitar el término.' })
    } finally { setBusy(false) }
  }

  async function test(event: React.FormEvent) {
    event.preventDefault()
    if (!phrase.trim()) return
    setBusy(true)
    try { setResult(await service.testAssistantRules(token, phrase.trim())) }
    catch (cause) { setNotice({ tone: 'error', text: cause instanceof Error ? cause.message : 'No se pudo probar la frase.' }) }
    finally { setBusy(false) }
  }

  return <section className={`${cardClass} px-5 py-6 sm:px-7`} aria-labelledby="rules-title">
    <h2 id="rules-title" className="text-lg font-bold text-[#173454]">Reglas del filtro</h2>
    <p className="mt-2 max-w-3xl text-sm leading-6 text-[#607785]">Deciden qué consultas nunca llegan a Gemini. Escríbelas en cualquier idioma: tildes, mayúsculas y disfraces como «d3r1v4da» o letras de otros alfabetos se normalizan solos. Un «*» final cuenta cualquier palabra que empiece así. Lo que el filtro no reconoce lo juzga Gemini, que solo responde temas de salud.</p>
    {notice && <div className="mt-4"><Notice tone={notice.tone}>{notice.text}</Notice></div>}
    {loadError && <div className="mt-4"><Notice tone="error">{loadError}</Notice></div>}

    <div className="mt-5 flex flex-wrap gap-2" role="tablist" aria-label="Tipo de regla">
      {TYPES.map((item) => <button key={item.id} type="button" role="tab" aria-selected={type === item.id}
        className={`rounded-full px-4 py-2 text-sm font-bold ${type === item.id ? 'bg-[#0F8B8D] text-white' : 'bg-[#eef5f5] text-[#173454]'}`}
        onClick={() => setType(item.id)}>{item.label} ({count(item.id)})</button>)}
    </div>
    <p className="mt-3 text-sm text-[#607785]">{current.help}</p>

    <form className="mt-5 grid gap-4 sm:grid-cols-[1fr_auto_1fr_auto] sm:items-end" onSubmit={(event) => void add(event)} noValidate>
      <label className="text-sm font-bold text-[#173454]">Tema
        <input className={`${fieldClass} mt-2`} value={topic} maxLength={60} placeholder="Ej.: Juegos de azar" onChange={(event) => setTopic(event.target.value)} />
      </label>
      <label className="text-sm font-bold text-[#173454]">Idioma
        <select className={`${fieldClass} mt-2`} value={language} onChange={(event) => setLanguage(event.target.value)}>
          {LANGUAGES.map((item) => <option key={item.id} value={item.id}>{item.label}</option>)}
        </select>
      </label>
      <label className="text-sm font-bold text-[#173454]">Término o frase
        <input className={`${fieldClass} mt-2`} value={term} maxLength={80} placeholder="Ej.: loterí*" onChange={(event) => setTerm(event.target.value)} />
      </label>
      <button type="submit" className={primaryClass} disabled={busy}>Agregar a «{current.label}»</button>
    </form>

    <form className="mt-6 grid gap-3 border-t border-[#e5eeee] pt-6 sm:grid-cols-[1fr_auto] sm:items-end" onSubmit={(event) => void test(event)}>
      <label className="text-sm font-bold text-[#173454]">Probar una frase <span className="font-normal text-[#78909a]">(no gasta cuota ni se guarda)</span>
        <input className={`${fieldClass} mt-2`} value={phrase} maxLength={1000} placeholder="Ej.: Solve the derivative of x squared" onChange={(event) => setPhrase(event.target.value)} />
      </label>
      <button type="submit" className={secondaryClass} disabled={busy || !phrase.trim()}>Probar</button>
    </form>
    {result && <div className="mt-4 rounded-2xl bg-[#f6fafa] p-4 text-sm text-[#173454]" aria-live="polite">
      <p className="font-bold">{result.emergencia ? 'Emergencia detectada' : VERDICTS[result.veredicto]}</p>
      <dl className="mt-2 grid gap-1 text-[#496779]">
        <div><dt className="inline font-semibold">Visitante: </dt><dd className="inline">{result.visita}</dd></div>
        <div><dt className="inline font-semibold">Paciente: </dt><dd className="inline">{result.paciente}</dd></div>
        <div><dt className="inline font-semibold">Texto normalizado: </dt><dd className="inline font-mono text-xs">{result.normalizado || '—'}</dd></div>
        {result.manipulacion.length > 0 && <div><dt className="inline font-semibold">Manipulación: </dt><dd className="inline">{result.manipulacion.join(', ')}</dd></div>}
        {result.salud.length > 0 && <div><dt className="inline font-semibold">Señales de salud: </dt><dd className="inline">{result.salud.join(', ')}</dd></div>}
        {result.prohibidos.length > 0 && <div><dt className="inline font-semibold">Temas ajenos:</dt> <dd className="inline">{result.prohibidos.join(', ')}</dd></div>}
        {result.expresionMatematica && <div><dd>Contiene una expresión matemática.</dd></div>}
      </dl>
    </div>}
    <div className="mt-6 border-t border-[#e5eeee] pt-5">
      <button type="button" className={secondaryClass} aria-expanded={showList} aria-controls="rules-list"
        onClick={() => setShowList((value) => !value)}>
        {showList ? 'Ocultar términos' : `Ver los ${count(type)} términos de «${current.label}»`}</button>
      {showList && <div id="rules-list">
    {rules === null && !loadError && <p role="status" className="mt-4 text-sm text-[#607685]">Cargando reglas…</p>}
    {rules !== null && <div className="mt-4 grid max-h-[420px] gap-4 overflow-y-auto pr-2">
      {groups.length === 0 && <p className="text-sm text-[#607685]">Aún no hay términos de este tipo.</p>}
      {groups.map(([key, items]) => <div key={key}>
        <h3 className="text-xs font-bold uppercase tracking-[.1em] text-[#708894]">{items[0].tema} · {languageLabel(items[0].idioma)}</h3>
        <ul className="mt-2 flex flex-wrap gap-2">{items.map((rule) => <li key={rule.id}
          className="inline-flex items-center gap-1 rounded-full bg-[#eef5f5] py-1 pl-3 pr-1 font-mono text-xs text-[#496779]">
          {rule.termino}
          {rule.tipo === 'EMERGENCIA' && rule.origen === 'SISTEMA'
            ? <span className="px-2" title="Señal de emergencia inicial: no se puede quitar" aria-label="Fija">🔒</span>
            : <button type="button" disabled={busy} aria-label={`Quitar ${rule.termino}`}
              className="rounded-full px-2 text-[#a93226] hover:bg-[#f7dede]" onClick={() => void remove(rule)}>×</button>}
        </li>)}</ul>
      </div>)}
    </div>}

      </div>}
    </div>
  </section>
}
