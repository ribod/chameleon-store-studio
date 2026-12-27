import { useState } from 'preact/hooks'
import { drag, dragKey, toSeconds, type Limits, type Mode } from '../logic/time'
import { clock } from '../state/clock'
import type { Project } from '../state/useProject'
import type { Item, Key, Video } from '../types'

export interface Ghost {
  id: string
  values: { start?: number; end?: number; at?: number }
}
export type Begin = (e: PointerEvent, id: string, mode: Mode, node: Item | Key) => void

/** Everything a dragged edge can stick to, without the dragged element itself. */
export const points = (video: Video, id = '') => [
  0,
  video.duration,
  clock.second,
  ...video.tracks.flatMap((track) => [
    ...track.items.filter((it) => it.id !== id).flatMap((it) => [it.start, it.end]),
    ...(track.camera ?? []).filter((it) => it.id !== id).map((it) => it.at),
  ]),
]

/** While the pointer moves only the page changes; the file is written once, on release. */
export function useDrag(project: Project, zoom: number, select: (id: string) => void) {
  const [ghost, setGhost] = useState<Ghost>()
  const begin: Begin = (down, id, mode, node) => {
    if (down.button !== 0) return
    down.stopPropagation()
    select(id)
    const video = project.doc!.video
    const since = project.revision.current
    const limits: Limits = { duration: video.duration, min: 1 / (video.fps ?? 60), points: points(video, id), tolerance: 0 }
    let values: Ghost['values'] | undefined
    const move = (e: PointerEvent) => {
      const pixels = e.clientX - down.clientX
      // A click that trembles is not a drag
      if (!values && Math.abs(pixels) < 3) return
      const delta = toSeconds(pixels, zoom)
      const close = { ...limits, tolerance: e.altKey ? -1 : toSeconds(8, zoom) }
      values = 'at' in node ? { at: dragKey((node as Key).at, delta, close) } : drag(mode, node as Item, delta, close)
      setGhost({ id, values })
    }
    const end = async (e: Event) => {
      removeEventListener('pointermove', move)
      removeEventListener('pointerup', end)
      removeEventListener('pointercancel', end)
      removeEventListener('keydown', escape)
      if (e.type === 'pointerup' && values) {
        const changed = values
        await project.write(() => ({ name: 'set', args: { id, values: changed } }), since)
      }
      setGhost(undefined)
    }
    const escape = (e: KeyboardEvent) => e.key === 'Escape' && end(e)
    addEventListener('pointermove', move)
    addEventListener('pointerup', end)
    addEventListener('pointercancel', end)
    addEventListener('keydown', escape)
  }
  return { ghost, begin }
}
