import { useEffect, useState } from 'react'
import type { AssistantStatus, LlmKeyUsage } from '../../data/api'
import { service } from '../../data/service'
import { AdminSection } from '../../components/admin/AdminSection'
import { AssistantRulesEditor } from '../../components/admin/AssistantRulesEditor'
import { ConfirmActionDialog } from '../../components/admin/ConfirmActionDialog'
import { ModerationTable, rowActionClass, rowDangerActionClass, type ModerationColumn } from '../../components/admin/ModerationTable'
import { StatusBadge } from '../../components/admin/UserStatusBadge'
import { Notice, fieldClass, primaryClass, secondaryClass } from '../../components/AppShell'
import { useSession } from '../../session/SessionContext'

type State =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'ready'; data: AssistantStatus }

type Pending =
  | { kind: 'llm'; usarLlm: boolean }
  | { kind: 'delete'; key: LlmKeyUsage }

const cardClass = 'overflow-hidden rounded-[22px] border border-[#dce9e9] bg-white shadow-sm'

function keyBadge(key: LlmKeyUsage) {
  if (!key.legible) return <StatusBadge tone="negative">No legible</StatusBadge>
  if (!key.activa) return <StatusBadge tone="neutral">Apagada</StatusBadge>
  if (key.agotada || key.usadas >= key.limite) return <StatusBadge tone="warning">Agotada hoy</StatusBadge>
  return <StatusBadge tone="positive">Encendida</StatusBadge>
}

function UsageBar({ usadas, limite }: { usadas: number; limite: number }) {
  const percent = limite > 0 ? Math.min(100, Math.round((usadas / limite) * 100)) : 0
  return <div className="min-w-[140px]">
    <p className="text-xs font-bold text-[#173454]">{usadas} de {limite} consultas</p>
    <div className="mt-1.5 h-2 w-full rounded-full bg-[#e5eeee]" role="progressbar" aria-label="Cuota usada hoy"
      aria-valuemin={0} aria-valuemax={limite} aria-valuenow={usadas}>
      <div className={`h-2 rounded-full ${percent >= 100 ? 'bg-[#a93226]' : percent >= 80 ? 'bg-[#c98a00]' : 'bg-[#0F8B8D]'}`} style={{ width: `${percent}%` }} />
    </div>
  </div>
}

const columns: ModerationColumn<LlmKeyUsage>[] = [
  { id: 'clave', header: 'Clave', cell: (key) => <span><span className="break-all">{key.alias}</span>
    <span className="mt-1 block font-mono text-xs font-normal text-[#607785]">…{key.final4} · huella {key.huella}</span></span> },
  { id: 'origen', header: 'Origen', cell: (key) => key.origen === 'ENTORNO' ? 'Archivo .env del servidor' : 'Ingresada aquí' },
  { id: 'estado', header: 'Estado', cell: keyBadge },
  { id: 'uso', header: 'Uso de hoy', cell: (key) => <UsageBar usadas={key.usadas} limite={key.limite} /> },
]

/**
 * Configuración del asistente: el administrador ingresa las claves de Gemini, ve cuánto se ha usado hoy
 * y decide si apaga una clave o el LLM completo. Las claves se envían una sola vez y nunca vuelven al navegador.
 */
export function AdminAsistentePage() {
  const { session } = useSession()
  const token = session!.token
  const [attempt, setAttempt] = useState(0)
  const [state, setState] = useState<State>({ status: 'loading' })
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState<{ tone: 'success' | 'error'; text: string } | null>(null)
  const [pending, setPending] = useState<Pending | null>(null)
  const [dialogError, setDialogError] = useState('')
  const [alias, setAlias] = useState('')
  const [secret, setSecret] = useState('')
  const [formError, setFormError] = useState('')

  useEffect(() => {
    let active = true
    service.getAssistantStatus(token).then((data) => {
      if (active) setState({ status: 'ready', data })
    }).catch((cause: unknown) => {
      if (active) setState({ status: 'error', message: cause instanceof Error ? cause.message : 'No se pudo cargar la configuración del asistente.' })
    })
    return () => { active = false }
  }, [token, attempt])

  function reload() {
    setState({ status: 'loading' })
    setAttempt((value) => value + 1)
  }

  async function run(action: () => Promise<AssistantStatus | void>, success: string) {
    setBusy(true); setNotice(null)
    try {
      const data = await action()
      if (data) setState({ status: 'ready', data })
      else reload()
      setNotice({ tone: 'success', text: success })
      return true
    } catch (cause) {
      setNotice({ tone: 'error', text: cause instanceof Error ? cause.message : 'No se pudo completar la acción.' })
      return false
    } finally { setBusy(false) }
  }

  async function addKey(event: React.FormEvent) {
    event.preventDefault()
    setFormError('')
    if (secret.trim().length < 20) { setFormError('Pega la clave completa de Google AI Studio (suele empezar por «AIza» o «AQ.»).'); return }
    const ok = await run(() => service.addLlmKey(token, alias.trim(), secret.trim()), 'Clave guardada y cifrada. Ya está disponible para el asistente.')
    if (ok) { setAlias(''); setSecret('') }
  }

  async function confirm() {
    if (!pending) return
    setBusy(true); setDialogError('')
    try {
      if (pending.kind === 'llm') {
        const data = await service.setAssistantLlm(token, pending.usarLlm)
        setState({ status: 'ready', data })
        setNotice({ tone: 'success', text: pending.usarLlm ? 'Gemini quedó encendido: se consulta solo cuando el motor local no resuelve.' : 'Gemini quedó apagado: el asistente responde solo con el motor local.' })
      } else {
        await service.deleteLlmKey(token, pending.key.id)
        setNotice({ tone: 'success', text: `La clave «${pending.key.alias}» fue borrada.` })
        reload()
      }
      setPending(null)
    } catch (cause) {
      setDialogError(cause instanceof Error ? cause.message : 'No se pudo completar la acción.')
    } finally { setBusy(false) }
  }

  const data = state.status === 'ready' ? state.data : null
  const usable = data?.claves.filter((key) => key.activa && key.legible) ?? []
  const used = usable.reduce((sum, key) => sum + key.usadas, 0)
  const capacity = usable.reduce((sum, key) => sum + key.limite, 0)
  const reset = data ? new Date(data.proximoReinicio).toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' }) : ''

  return <AdminSection title="Asistente inteligente">
    <p className="mb-7 max-w-2xl text-sm leading-7 text-[#607785]">El asistente responde primero con su motor local (filtro, guía de síntomas y lo que ya aprendió). Solo consulta a Gemini cuando no puede resolver una consulta de salud, y cada clave tiene un límite diario.</p>
    {notice && <div className="mb-5"><Notice tone={notice.tone}>{notice.text}</Notice></div>}

    {state.status === 'loading' && <div role="status" className={`${cardClass} flex min-h-[220px] flex-col items-center justify-center gap-3`}><span className="h-9 w-9 animate-spin rounded-full border-3 border-[#b8dfdc] border-t-[#0F8B8D]" aria-hidden="true" /><p className="text-sm font-semibold text-[#607685]">Cargando configuración…</p></div>}
    {state.status === 'error' && <div role="alert" className={`${cardClass} flex min-h-[220px] flex-col items-center justify-center gap-4 px-6 text-center`}><div><p className="font-bold text-[#173454]">No se pudo cargar la configuración</p><p className="mt-2 text-sm text-[#893f32]">{state.message}</p></div><button type="button" className={secondaryClass} onClick={reload}>Reintentar</button></div>}

    {data && <div className="grid gap-6">
      <section className={`${cardClass} p-5 sm:p-7`} aria-labelledby="llm-title">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="max-w-xl">
            <h2 id="llm-title" className="text-lg font-bold text-[#173454]">Consultas a Gemini</h2>
            <p className="mt-2 text-sm leading-6 text-[#607785]">{data.usarLlm
              ? 'Encendido. Las consultas que el motor local no resuelve se envían a Gemini y su respuesta se aprende.'
              : 'Apagado. El asistente responde solo con el motor local y no gasta cuota.'}</p>
          </div>
          <div className="flex items-center gap-3">
            <StatusBadge tone={data.usarLlm ? 'positive' : 'neutral'}>{data.usarLlm ? 'Encendido' : 'Apagado'}</StatusBadge>
            <button type="button" className={data.usarLlm ? secondaryClass : primaryClass} disabled={busy}
              onClick={() => { setDialogError(''); setPending({ kind: 'llm', usarLlm: !data.usarLlm }) }}>{data.usarLlm ? 'Apagar Gemini' : 'Encender Gemini'}</button>
          </div>
        </div>
        {data.usarLlm && usable.length === 0 && <div className="mt-4"><Notice tone="error">No hay claves encendidas: Gemini no recibirá consultas hasta que agregues o enciendas una.</Notice></div>}
        <dl className="mt-6 grid gap-4 text-sm sm:grid-cols-4">
          <div><dt className="text-xs font-bold uppercase tracking-[.1em] text-[#708894]">Usadas hoy</dt><dd className="mt-1 text-xl font-bold text-[#173454]">{used} / {capacity}</dd></div>
          <div><dt className="text-xs font-bold uppercase tracking-[.1em] text-[#708894]">Límite por clave</dt><dd className="mt-1 text-xl font-bold text-[#173454]">{data.limiteDiarioPorClave} / día</dd>
            {data.limitePorMinuto ? <dd className="text-xs font-semibold text-[#607785]">{data.limitePorMinuto} por minuto</dd> : null}</div>
          <div><dt className="text-xs font-bold uppercase tracking-[.1em] text-[#708894]">Se reinicia</dt><dd className="mt-1 font-bold text-[#173454]">{reset}</dd></div>
          <div><dt className="text-xs font-bold uppercase tracking-[.1em] text-[#708894]">Ejemplos aprendidos</dt><dd className="mt-1 text-xl font-bold text-[#173454]">{data.ejemplosAprendidos}</dd></div>
        </dl>
        <p className="mt-4 text-xs leading-5 text-[#78909a]">Google aplica estos límites por proyecto de AI Studio, no por clave: dos claves del mismo proyecto comparten la cuota. Para sumar capacidad, crea cada clave en un proyecto distinto.</p>
        <p className="mt-2 text-xs text-[#78909a]">Modelo: <span className="font-mono">{data.modelo}</span>
          {data.modeloEmbeddings && <> · Memoria por significado: <span className="font-mono">{data.modeloEmbeddings}</span>, {data.embeddingsHoy ?? 0} llamadas hoy (cuota aparte, solo pacientes)</>}</p>
      </section>

      <section className={cardClass} aria-labelledby="keys-title">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-[#e5eeee] px-5 py-5 sm:px-7">
          <h2 id="keys-title" className="text-lg font-bold text-[#173454]">Claves de Gemini</h2>
          <button type="button" className={secondaryClass} disabled={busy} onClick={reload}>Actualizar</button>
        </div>
        {data.claves.length === 0
          ? <p className="px-6 py-10 text-center text-sm font-semibold text-[#607685]">Aún no hay claves. Agrega una abajo.</p>
          : <ModerationTable caption="Claves de Gemini y su uso de hoy" columns={columns} rows={data.claves} rowKey={(key) => key.id}
            actions={(key) => <>
              <button type="button" className={key.activa ? rowDangerActionClass : rowActionClass} disabled={busy || !key.legible}
                onClick={() => void run(() => service.setLlmKeyActive(token, key.id, !key.activa), key.activa ? `La clave «${key.alias}» quedó apagada.` : `La clave «${key.alias}» quedó encendida.`)}>
                {key.activa ? 'Apagar' : 'Encender'}</button>
              {key.origen === 'ADMIN' && <button type="button" className={rowDangerActionClass} disabled={busy}
                onClick={() => { setDialogError(''); setPending({ kind: 'delete', key }) }}>Borrar</button>}
            </>} />}

        <form className="grid gap-4 border-t border-[#e5eeee] px-5 py-6 sm:grid-cols-[1fr_2fr_auto] sm:items-end sm:px-7" onSubmit={(event) => void addKey(event)} noValidate>
          <label className="text-sm font-bold text-[#173454]">Nombre
            <input className={`${fieldClass} mt-2`} value={alias} maxLength={60} placeholder="Ej.: Cuenta de Ana" onChange={(event) => setAlias(event.target.value)} />
          </label>
          <label className="text-sm font-bold text-[#173454]">Clave de API
            <input className={`${fieldClass} mt-2 font-mono`} type="password" autoComplete="off" spellCheck={false} value={secret} maxLength={200}
              aria-invalid={formError !== ''} aria-describedby="key-help" onChange={(event) => setSecret(event.target.value)} />
          </label>
          <button type="submit" className={primaryClass} disabled={busy}>Guardar clave</button>
          <p id="key-help" className={`text-xs leading-5 sm:col-span-3 ${formError ? 'text-[#893f32]' : 'text-[#78909a]'}`}>
            {formError || 'Se guarda cifrada en el servidor y no vuelve a mostrarse; solo verás sus 4 últimos caracteres.'}</p>
        </form>
      </section>

      <AssistantRulesEditor token={token} />
    </div>}

    <ConfirmActionDialog open={pending !== null}
      title={pending?.kind === 'delete' ? '¿Borrar esta clave?' : pending?.usarLlm ? '¿Encender Gemini?' : '¿Apagar Gemini?'}
      confirmLabel={pending?.kind === 'delete' ? 'Borrar clave' : pending?.usarLlm ? 'Encender' : 'Apagar'}
      tone={pending?.kind === 'delete' || pending?.usarLlm === false ? 'danger' : 'default'} busy={busy} error={dialogError}
      onConfirm={() => void confirm()} onCancel={() => setPending(null)}>
      {pending?.kind === 'delete' && <p>Se elimina del servidor y no se puede recuperar. Para volver a usarla tendrás que ingresarla otra vez.<br /><strong className="text-[#173454]">{pending.key.alias}</strong> · …{pending.key.final4}</p>}
      {pending?.kind === 'llm' && <p>{pending.usarLlm
        ? `Las consultas de salud que el motor local no resuelva usarán la cuota de las claves encendidas (${usable.length}).`
        : 'El asistente seguirá funcionando solo con el motor local; ninguna consulta gastará cuota.'}</p>}
    </ConfirmActionDialog>
  </AdminSection>
}
