import type { Video } from '../types'
import { freeId, span } from './add'
import { round } from './time'

export interface Zone {
  track: string
  name: string
  corners: [number, number][]
}

/** Reads `track|name|x,y x,y x,y x,y` lines of the canvas, largest first so small ones stay on top. */
export function zones(lines: string): Zone[] {
  const area = ({ corners }: Zone) =>
    Math.abs(corners.reduce((sum, [x, y], i) => {
      const [nx, ny] = corners[(i + 1) % corners.length]
      return sum + x * ny - nx * y
    }, 0))
  return lines.split('\n').filter(Boolean).map((line) => {
    const parts = line.split('|')
    const corners = parts[parts.length - 1].split(' ').map((it) => it.split(',').map(Number) as [number, number])
    return { track: parts[0], name: parts.slice(1, -1).join('|'), corners }
  }).sort((a, b) => area(b) - area(a))
}

/** A camera key that looks at the zone from [second] on. A key already there is changed. */
export function focus(video: Video, zone: Zone, second: number) {
  const fps = video.fps ?? 60
  const at = round(Math.round(second * fps) / fps)
  const camera = video.tracks.find((it) => it.id === zone.track)?.camera ?? []
  const values = { focus: zone.name, size: 1.4 }
  const there = camera.find((it) => Math.abs(it.at - at) < 1 / fps / 2)
  if (there) return { id: there.id, change: { name: 'set' as const, args: { id: there.id, values } } }
  const id = freeId(video, `${zone.track}-focus`)
  return { id, change: { name: 'add' as const, args: { track: zone.track, list: 'camera', item: { id, at, ...values } } } }
}

/** A lift or a tap on the zone, in the first track of that kind for its phone, made when there is none. */
export function mark(video: Video, type: 'lift' | 'tap', zone: Zone, second: number) {
  const first = video.tracks.find((it) => it.type === 'device')?.id
  const track = video.tracks.find((it) => it.type === type && ((it.device as string | undefined) ?? first) === zone.track)
  const id = freeId(video, `${type}-${zone.name}`)
  const item = { id, ...span(video, second, type === 'lift' ? 1.5 : 0.8), zone: zone.name }
  if (track) return { id, change: { name: 'add' as const, args: { track: track.id, item } } }
  const values = { device: zone.track, items: [item] }
  return { id, change: { name: 'add-track' as const, args: { id: freeId(video, `${type}s`), type, values } } }
}
