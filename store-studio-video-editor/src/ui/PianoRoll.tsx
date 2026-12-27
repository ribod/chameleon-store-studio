import { Plus, Trash2 } from 'lucide-preact'
import { useEffect, useRef, useState } from 'preact/hooks'
import { DRUMS, pitchName, readNotes, withNote, type Note } from '../logic/notes'
import { clamp, px } from '../logic/time'
import { find } from '../logic/video'
import { clock } from '../state/clock'
import type { Project } from '../state/useProject'
import { Icon } from './Icon'

const ROW = 16
const KEYS = 128
const SNAPS: [string, number][] = [['1', 1], ['1/2', 0.5], ['1/4', 0.25], ['1/8', 0.125]]

/** The notes of the selected phrase: click adds, drag moves, the right end stretches. */
export function PianoRoll({ project, selected }: { project: Project; selected: string | null }) {
  const found = find(project.doc!.video, selected)
  if (found?.kind !== 'item' || found.track.type !== 'notes') return null
  return <Roll key={found.node.id} project={project} id={found.node.id} />
}

function Roll({ project, id }: { project: Project; id: string }) {
  const { node, track } = find(project.doc!.video, id)!
  const drums = track.instrument === 'drums'
  const tempo = Number(track.tempo ?? 120)
  const list = node.notes as string[]
  const notes = readNotes(list, drums)
  const [snap, setSnap] = useState(0.25)
  const [active, setActive] = useState<number>()
  const [ghost, setGhost] = useState<Note>()
  const scroll = useRef<HTMLDivElement>(null)
  // The focus stays in the roll, or the next Delete would remove the whole phrase
  const section = useRef<HTMLElement>(null)
  // Short phrases are drawn wider, to fill the panel
  const [room, setRoom] = useState(0)

  // Highest first, as on a keyboard turned on its side
  const rows = drums
    ? [...new Set([...Object.values(DRUMS), ...notes.map((it) => it.pitch)])].sort((a, b) => b - a)
    : Array.from({ length: 128 }, (_, i) => 127 - i)
  const rowName = (pitch: number) =>
    drums ? Object.keys(DRUMS).find((it) => DRUMS[it] === pitch) ?? String(pitch) : pitchName(pitch)
  const beats = Math.ceil(Math.max(((node.end - node.start) * tempo) / 60, ...notes.map((it) => it.beat + it.length), 1))
  const width = clamp((room - KEYS) / beats, 56, 160)
  const chosen = notes.find((it) => it.index === active)

  useEffect(() => {
    setRoom(scroll.current!.clientWidth)
    const middle = notes.length ? notes.reduce((sum, it) => sum + it.pitch, 0) / notes.length : 60
    const row = drums ? 0 : 127 - Math.round(middle)
    scroll.current!.scrollTop = row * ROW - scroll.current!.clientHeight / 2
  }, [])

  const save = (edit: (list: string[]) => string[], since?: number) =>
    project.write(({ video }) => {
      const now = find(video, id)?.node.notes as string[] | undefined
      return now ? { name: 'set', args: { id, values: { notes: edit(now) } } } : null
    }, since)
  const change = (note: Note, since?: number) => save((now) => withNote(now, note, drums), since)
  const remove = (note: Note) => {
    setActive(undefined)
    section.current!.focus()
    save((now) => now.filter((_, i) => i !== note.index))
  }
  const add = (beat: number, pitch: number) => {
    section.current!.focus()
    setActive(list.length)
    save((now) => withNote(now, { beat, pitch, length: snap, velocity: 0.8 }, drums))
  }
  const snapped = (beat: number) => Math.max(0, Math.round(beat / snap) * snap)

  const drag = (down: PointerEvent, note: Note, stretch: boolean) => {
    if (down.button !== 0) return
    down.stopPropagation()
    // Not every browser focuses a button that is clicked
    down.preventDefault()
    ;(down.currentTarget as HTMLElement).closest('button')!.focus()
    setActive(note.index)
    const since = project.revision.current
    let next: Note | undefined
    const move = (e: PointerEvent) => {
      const [x, y] = [e.clientX - down.clientX, e.clientY - down.clientY]
      if (!next && Math.abs(x) < 3 && Math.abs(y) < 3) return
      const by = Math.round(x / width / snap) * snap
      const row = rows.indexOf(note.pitch) + Math.round(y / ROW)
      next = stretch
        ? { ...note, length: Math.max(snap, snapped(note.length + x / width)) }
        : { ...note, beat: Math.max(0, note.beat + by), pitch: rows[Math.max(0, Math.min(rows.length - 1, row))] }
      setGhost(next)
    }
    const end = async (e: Event) => {
      removeEventListener('pointermove', move)
      removeEventListener('pointerup', end)
      removeEventListener('pointercancel', end)
      if (e.type === 'pointerup' && next) await change(next, since)
      setGhost(undefined)
    }
    addEventListener('pointermove', move)
    addEventListener('pointerup', end)
    addEventListener('pointercancel', end)
  }
  const keys = (e: KeyboardEvent, note: Note) => {
    const across = e.key === 'ArrowRight' ? snap : e.key === 'ArrowLeft' ? -snap : 0
    const up = e.key === 'ArrowUp' ? -1 : e.key === 'ArrowDown' ? 1 : 0
    if (e.key === 'Delete' || e.key === 'Backspace') remove(note)
    else if (across && e.shiftKey) change({ ...note, length: Math.max(snap, note.length + across) })
    else if (across) change({ ...note, beat: Math.max(0, note.beat + across) })
    else if (up) change({ ...note, pitch: rows[Math.max(0, Math.min(rows.length - 1, rows.indexOf(note.pitch) + up))] })
    else return
    e.preventDefault()
  }
  return (
    <section class="roll" aria-label="Notes" ref={section} tabIndex={-1} onKeyDown={(e) => {
      if (e.target === e.currentTarget && chosen && (e.key === 'Delete' || e.key === 'Backspace')) remove(chosen)
    }}>
      <div class="tools">
        <b>{id}</b> <small>{String(track.instrument ?? 'piano')}, {tempo} bpm</small>
        <label>Snap
          <select value={snap} onChange={(e) => setSnap(Number(e.currentTarget.value))}>
            {SNAPS.map(([name, value]) => <option key={name} value={value}>{name} beat</option>)}
          </select>
        </label>
        <button type="button" title="At the playhead" onClick={() => {
          const beat = snapped(((clock.second - node.start) * tempo) / 60)
          add(beat, chosen?.pitch ?? (drums ? DRUMS.kick : 60))
        }}><Icon as={Plus} />Add note</button>
        <label>Velocity
          <input type="range" min="0" max="1" step="0.05" disabled={!chosen} value={chosen?.velocity ?? 0.8}
            onChange={(e) => change({ ...chosen!, velocity: Number(e.currentTarget.value) })} />
          <output>{chosen ? chosen.velocity : ''}</output>
        </label>
        <button type="button" disabled={!chosen} onClick={() => remove(chosen!)}><Icon as={Trash2} />Delete note</button>
        <small>Click to add, drag to move or stretch, double click to delete. Arrows move; Shift + arrows change the length.</small>
      </div>
      <div class="scroll" ref={scroll}>
        <div class="roll-rows" style={{ height: px(rows.length * ROW) }}>
          <div class="piano" aria-hidden="true">
            {rows.map((pitch) => (
              <span key={pitch} class={!drums && rowName(pitch).includes('#') ? 'black' : ''}>{rowName(pitch)}</span>
            ))}
          </div>
          <div class="sheet" style={{ width: px(beats * width), '--beat': px(width), '--snap': px(width * Math.max(snap, 0.25)) }}
            onPointerDown={(e) => {
              if (e.button !== 0 || e.target !== e.currentTarget) return
              e.preventDefault()
              const box = e.currentTarget.getBoundingClientRect()
              const beat = Math.floor((e.clientX - box.left) / width / snap) * snap
              add(beat, rows[Math.floor((e.clientY - box.top) / ROW)])
            }}>
            {notes.map((each) => {
              const note = ghost?.index === each.index ? ghost : each
              return (
                <button type="button" key={note.index} class="note" aria-pressed={active === note.index}
                  aria-label={`${rowName(note.pitch)} at beat ${note.beat}, ${note.length} long, velocity ${note.velocity}`}
                  style={{ left: px(note.beat * width), width: px(note.length * width), top: px(rows.indexOf(note.pitch) * ROW), '--velocity': 0.35 + note.velocity * 0.65 }}
                  onFocus={() => setActive(note.index)} onKeyDown={(e) => keys(e, note)} onDblClick={() => remove(note)}
                  onPointerDown={(e) => drag(e, note, false)}>
                  <span class="handle end" onPointerDown={(e) => drag(e, note, true)} />
                </button>
              )
            })}
          </div>
        </div>
      </div>
    </section>
  )
}
