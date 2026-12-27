import { Camera, Maximize2, ZoomIn, ZoomOut } from 'lucide-preact'
import { useEffect, useLayoutEffect, useRef, useState } from 'preact/hooks'
import { freeId, withHidden } from '../logic/add'
import type { Asset } from '../logic/files'
import { PHASES, phaseFor, shows, type PhaseId } from '../logic/phases'
import { takes, type Piece } from '../logic/pieces'
import { clamp, px, round, snap, toPixels, toSeconds } from '../logic/time'
import { find, toggleId } from '../logic/video'
import { clock, useClock } from '../state/clock'
import { hold, holding, useHeld } from '../state/dragging'
import type { Project } from '../state/useProject'
import { Icon } from './Icon'
import { Overview } from './Overview'
import { MiniTrack, TrackRow } from './TrackRow'
import { points, useDrag } from './useDrag'
import { useStored } from './useStored'

export const LABEL = 168
const TICKS = [0.1, 0.5, 1, 2, 5, 10, 30, 60]

interface Props {
  project: Project
  phase: PhaseId
  assets: Asset[]
  selected: string | null
  select(id: string | null): void
  locale: string
  /** Puts a piece at a second of a track, or in a new one. */
  put(piece: Piece, second: number, track: string): void
  bring(files: FileList, second: number): void
  /** The tracks that are not heard in the preview. */
  muted: Set<string>
  setMuted(tracks: Set<string>): void
}

export function Timeline({ project, phase, assets, selected, select, locale, put, bring, muted, setMuted }: Props) {
  const video = project.doc!.video
  const [zoom, setZoom] = useStored('zoom', 60)
  const [height, setHeight] = useStored('timeline', 260)
  const scroll = useRef<HTMLDivElement>(null)
  const anchor = useRef<{ second: number; x: number }>(undefined)
  const { ghost, begin } = useDrag(project, zoom, select)
  const held = useHeld()
  const [over, setOver] = useState<{ track: string; second: number }>()

  /** Zooms keeping the second under [x], a place of the visible lanes, where it is. */
  const zoomBy = (factor: number, x?: number) => {
    const box = scroll.current!
    const at = x ?? (box.clientWidth - LABEL) / 2
    anchor.current = { second: toSeconds(box.scrollLeft + at, zoom), x: at }
    setZoom((it) => clamp(it * factor, 8, 600))
  }
  const latest = useRef(zoomBy)
  latest.current = zoomBy
  useLayoutEffect(() => {
    if (anchor.current) scroll.current!.scrollLeft = toPixels(anchor.current.second, zoom) - anchor.current.x
    anchor.current = undefined
  }, [zoom])
  useEffect(() => {
    const box = scroll.current!
    const wheel = (e: WheelEvent) => {
      if (!e.ctrlKey && !e.metaKey) return
      e.preventDefault()
      latest.current(Math.exp(-e.deltaY / 300), e.clientX - box.getBoundingClientRect().left - LABEL)
    }
    box.addEventListener('wheel', wheel, { passive: false })
    return () => box.removeEventListener('wheel', wheel)
  }, [])

  const width = toPixels(video.duration, zoom)
  const every = TICKS.find((it) => it * zoom >= 56) ?? 60
  const scrub = (e: PointerEvent) => {
    if (e.buttons !== 1) return
    const ruler = e.currentTarget as HTMLElement
    ruler.setPointerCapture(e.pointerId)
    clock.play(false)
    clock.seek(toSeconds(e.clientX - ruler.getBoundingClientRect().left, zoom))
  }

  // The first track is at the back, so the list is shown from the front
  const tracks = [...video.tracks].reverse()
  const here = tracks.filter((it) => shows(phase, it.type))
  const others = tracks.filter((it) => !shows(phase, it.type))
  const track = find(video, selected)?.track

  const target = (e: DragEvent) => {
    const x = e.clientX - scroll.current!.getBoundingClientRect().left + scroll.current!.scrollLeft - LABEL
    const near = e.altKey ? -1 : toSeconds(8, zoom)
    const second = clamp(snap(toSeconds(x, zoom), points(video), near), 0, video.duration)
    const id = (e.target as HTMLElement).closest<HTMLElement>('[data-track]')?.dataset.track
    const piece = holding()
    const into = piece && here.find((it) => it.id === id && takes(it, piece))
    return { track: into?.id ?? 'new', second: round(second) }
  }
  const drag = (e: DragEvent) => {
    if (!holding() && !e.dataTransfer?.types.includes('Files')) return
    e.preventDefault()
    e.dataTransfer!.dropEffect = 'copy'
    const next = target(e)
    if (next.track !== over?.track || next.second !== over.second) setOver(next)
  }
  const dropping = {
    onDragEnter: drag,
    onDragOver: drag,
    onDragLeave: (e: DragEvent) => {
      if (!(e.currentTarget as HTMLElement).contains(e.relatedTarget as Node | null)) setOver(undefined)
    },
    onDrop: (e: DragEvent) => {
      e.preventDefault()
      const at = target(e)
      setOver(undefined)
      const piece = holding()
      if (piece) put(piece, at.second, at.track)
      else if (e.dataTransfer?.files.length) bring(e.dataTransfer.files, at.second)
      hold(undefined)
    },
  }
  const addKey = async () => {
    let id = ''
    const at = round(clock.second)
    const made = await project.write(({ video, raw }) => {
      id = freeId(withHidden(video, raw), `${track!.id}-key`)
      return { name: 'add', args: { track: track!.id, list: 'camera', item: { id, at } } }
    })
    if (made) select(id)
  }
  const name = PHASES.find((it) => it.id === phase)!.label.toLowerCase()
  const preview = (id: string) => (over?.track === id ? { second: over.second, length: held?.length ?? 3 } : undefined)
  return (
    <section class="timeline" aria-label="Timeline" style={{ height: px(height) }}>
      <div class="separator" role="separator" aria-orientation="horizontal" aria-label="Timeline height" tabIndex={0}
        aria-valuenow={height} aria-valuemin={120} aria-valuemax={700}
        onPointerDown={(e) => e.currentTarget.setPointerCapture(e.pointerId)}
        onPointerMove={(e) => e.buttons === 1 && setHeight(clamp(innerHeight - e.clientY, 120, 700))}
        onKeyDown={(e) => {
          const by = e.key === 'ArrowUp' ? 20 : e.key === 'ArrowDown' ? -20 : 0
          if (by) { e.preventDefault(); setHeight((it) => clamp(it + by, 120, 700)) }
        }} />
      <div class="zoom">
        <button type="button" class="icon-btn" aria-label="Zoom out" title="Zoom out (Ctrl/⌘ wheel)" onClick={() => zoomBy(1 / 1.4)}>
          <Icon as={ZoomOut} />
        </button>
        <button type="button" class="icon-btn" aria-label="Zoom in" title="Zoom in (Ctrl/⌘ wheel)" onClick={() => zoomBy(1.4)}>
          <Icon as={ZoomIn} />
        </button>
        <button type="button" title="Fit the whole video in view"
          onClick={() => setZoom(clamp((scroll.current!.clientWidth - LABEL - 24) / video.duration, 8, 600))}>
          <Icon as={Maximize2} />Fit
        </button>
        {(track?.type === 'device' || track?.type === 'shape') && shows(phase, track.type) && (
          <button type="button" title="A place for the camera, at the playhead" onClick={addKey}><Icon as={Camera} />Add camera key</button>
        )}
        <Overview video={video} phase={phase} scroll={scroll} label={LABEL} zoom={zoom} />
      </div>
      <div class="scroll" ref={scroll} {...dropping}
        onClick={(e) => (e.target as HTMLElement).matches('.lane, .rows, .scroll') && select(null)}>
        <div class="rows" style={{ width: px(LABEL + width + 24) }}>
          <div class="track ruler">
            <span class="label" />
            <div class="lane" style={{ width: px(width) }} onPointerDown={scrub} onPointerMove={scrub}>
              {Array.from({ length: Math.floor(video.duration / every) + 1 }, (_, i) => (
                <span key={i} class="tick" style={{ left: px(toPixels(i * every, zoom)) }}>{Math.round(i * every * 10) / 10}</span>
              ))}
            </div>
          </div>
          {here.map((it) => (
            <TrackRow key={it.id} track={it} video={video} assets={assets} locale={locale} zoom={zoom} width={width}
              selected={selected} select={select} muted={muted.has(it.id)} toggleMute={(id) => setMuted(toggleId(muted, id))}
              ghost={ghost} begin={begin} dim={!!held && !takes(it, held)} drop={preview(it.id)} />
          ))}
          {!here.length && !over && <p class="empty">Nothing here yet: drag something from the {name} library.</p>}
          {(held || over) && (
            <div class="track new-track">
              <span class="label">New {held?.tracks[0] ?? ''} track</span>
              <div class="lane" style={{ width: px(width), height: px(32) }}>
                {over?.track === 'new' && <span class="drop-place" style={{ left: px(toPixels(over.second, zoom)), width: px(toPixels(Math.max(0.2, Math.min(held?.length ?? 3, video.duration - over.second)), zoom)) }} />}
              </div>
            </div>
          )}
          {others.length > 0 && (
            <div class="others" role="group" aria-label="Tracks of other phases">
              {others.map((it) => (
                <MiniTrack key={it.id} track={it} zoom={zoom} width={width} where={PHASES.find((p) => p.id === phaseFor(it.type, phase))!.label}
                  open={() => select(it.id)} />
              ))}
            </div>
          )}
          <Playhead zoom={zoom} />
        </div>
      </div>
    </section>
  )
}

function Playhead({ zoom }: { zoom: number }) {
  const { second } = useClock()
  return <div class="playhead" style={{ left: px(LABEL + toPixels(second, zoom)) }} />
}
