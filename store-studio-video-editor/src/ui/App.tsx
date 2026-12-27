import { Redo2, Undo2 } from 'lucide-preact'
import { useEffect, useState } from 'preact/hooks'
import { operation, params, videoId } from '../api'
import { duplicate } from '../logic/add'
import { readAssets, type Asset } from '../logic/files'
import { isPhase, phaseFor, type PhaseId } from '../logic/phases'
import { place, type Piece } from '../logic/pieces'
import { stepFrames } from '../logic/time'
import { find } from '../logic/video'
import { draw, sound } from '../state/canvas'
import { clock } from '../state/clock'
import { useProject } from '../state/useProject'
import { Icon } from './Icon'
import { PhaseBar } from './PhaseBar'
import { DeliverLibrary } from './phases/Deliver'
import { EditLibrary } from './phases/Edit'
import type { Library } from './phases/Library'
import { MediaLibrary } from './phases/Media'
import { ProjectLibrary } from './phases/Project'
import { SoundLibrary } from './phases/Sound'
import { TextLibrary } from './phases/Text'
import { PianoRoll } from './PianoRoll'
import { Problems, useProblems } from './Problems'
import { Properties } from './Properties'
import { Stage } from './Stage'
import { Timeline } from './Timeline'
import { useKeys } from './useKeys'
import { useStoredSet } from './useStored'

clock.second = Number(params.get('at') ?? 0) || 0

const LIBRARIES: Record<PhaseId, (props: Library) => preact.JSX.Element> = {
  project: ProjectLibrary,
  media: MediaLibrary,
  edit: EditLibrary,
  text: TextLibrary,
  sound: SoundLibrary,
  deliver: DeliverLibrary,
}

export function App() {
  const [format, setFormat] = useState('')
  const [chosen, setLocale] = useState(params.get('locale') ?? '')
  const [selected, setSelected] = useState<string | null>(null)
  const [phase, showPhase] = useState<PhaseId>(() => {
    const page = params.get('page')
    return isPhase(page) ? page : 'project'
  })
  const [muted, setMuted] = useStoredSet(`muted.${videoId}`)
  const [assets, setAssets] = useState<Asset[]>([])
  const project = useProject(format, () => setFormat(''))
  const { doc, message, say, write, step, history } = project
  const checked = useProblems(doc)
  const locale = doc && !doc.video.locales.includes(chosen) ? doc.video.locales[0] : chosen

  useEffect(() => {
    if (!doc) return
    document.title = `${doc.video.id} · Chameleon`
    draw(doc, locale, 'canvas', say).catch((e) => say(e.message))
  }, [doc, locale])

  useEffect(() => { sound.mutedTracks = muted }, [muted])

  // Files may also come and go outside the page
  const refresh = () => operation('assets').then((it) => setAssets(readAssets(it.text)), (e) => say(e.message))
  useEffect(() => { refresh() }, [phase])

  /** The address keeps the phase, so that the page opens again in the same one. */
  const setPhase = (id: PhaseId) => {
    const address = new URL(location.href)
    address.searchParams.set('page', id)
    window.history.replaceState(null, '', address)
    showPhase(id)
  }
  const select = (id: string | null) => {
    setSelected(id)
    const type = id && doc ? find(doc.video, id)?.track.type : undefined
    if (type) setPhase(phaseFor(type, phase))
  }

  const put = async (piece: Piece, second: number, where: string) => {
    let id = ''
    const made = await write(({ video, raw }) => {
      const result = place(video, raw, piece, second, where)
      id = result.id
      return result.change
    })
    if (made) setSelected(id)
  }
  const add = (piece: Piece) => {
    const type = doc && find(doc.raw, selected)?.track
    put(piece, clock.second, type && piece.tracks.includes(type.type) && !piece.alone ? type.id : 'any')
  }
  /** Files of the computer dropped on the timeline: copied first and used after. */
  const bring = async (files: FileList, second: number) => {
    for (const file of files) {
      const made = await project.bring(file)
      const label = file.name
      if (made?.type === 'clip') await put({ label, tracks: ['device', 'media'], item: { clip: made.clip! } }, second, 'new')
      if (made?.type === 'image') await put({ label, tracks: ['media'], item: { image: made.path } }, second, 'new')
      if (made?.type === 'sound') await put({ label, tracks: ['audio'], item: { src: made.path }, length: Infinity }, second, 'new')
    }
    refresh()
  }
  const bringOne = async (file: File) => {
    const made = await project.bring(file)
    await refresh()
    return made
  }

  const remove = () => {
    if (!doc || !find(doc.video, selected)) return
    write(() => ({ name: 'remove', args: { id: selected! } }))
    setSelected(null)
  }
  const nudge = (frames: number) =>
    write(({ video }) => {
      const found = find(video, selected)
      if (!found || found.kind === 'track') return null
      const fps = video.fps ?? 60
      const node = found.node as unknown as { at: number; start: number; end: number }
      if (found.kind === 'key') {
        const at = Math.max(0, Math.min(stepFrames(node.at, frames, fps), video.duration))
        return { name: 'set', args: { id: selected!, values: { at } } }
      }
      const length = node.end - node.start
      const start = Math.max(0, Math.min(stepFrames(node.start, frames, fps), video.duration - length))
      return { name: 'set', args: { id: selected!, values: { start, end: stepFrames(start + length, 0, fps) } } }
    })
  const copy = async () => {
    let id = ''
    const made = await write(({ raw }) => {
      const change = selected ? duplicate(raw, selected) : null
      id = String(change?.args.item.id ?? '')
      return change
    })
    if (made && id) setSelected(id)
  }
  useKeys({ remove, nudge, duplicate: copy, step, deselect: () => setSelected(null) })

  const Library = LIBRARIES[phase]
  const editing = phase !== 'project' && phase !== 'deliver'
  return (
    <div class="app" data-phase={phase}>
      <header>
        <h1>{doc?.video.id ?? 'Chameleon'}</h1>
        <p class="message" role="status">{message}</p>
        <button type="button" class="icon-btn" disabled={!history.undo.length} aria-label="Undo" title="Undo (Ctrl/⌘ Z)"
          onClick={() => step('undo')}><Icon as={Undo2} /></button>
        <button type="button" class="icon-btn" disabled={!history.redo.length} aria-label="Redo" title="Redo (Ctrl/⌘ Shift Z)"
          onClick={() => step('redo')}><Icon as={Redo2} /></button>
      </header>
      <aside class="library" aria-label="Library">
        {doc && (
          <Library project={{ ...project, bring: bringOne }} locale={locale} format={format} assets={assets}
            selected={selected} select={select} add={add} muted={muted} setMuted={setMuted} />
        )}
      </aside>
      <Stage project={project} select={select} locale={locale} setLocale={setLocale} format={format} setFormat={setFormat} />
      <aside class="right">
        {doc && phase !== 'deliver' && (
          <Properties project={project} selected={selected} settings={phase === 'project'} format={format} setFormat={setFormat} />
        )}
        {phase === 'deliver' && <Problems {...checked} select={(id, shape) => { setFormat(shape); select(id) }} />}
      </aside>
      {doc && phase === 'sound' && <PianoRoll project={project} selected={selected} />}
      {doc && editing && (
        <Timeline project={project} phase={phase} assets={assets} selected={selected} select={select} locale={locale} put={put} bring={bring}
          muted={muted} setMuted={setMuted} />
      )}
      <PhaseBar phase={phase} setPhase={setPhase} problems={checked.found?.length ?? 0} />
    </div>
  )
}
