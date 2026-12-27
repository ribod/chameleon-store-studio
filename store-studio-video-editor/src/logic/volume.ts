import type { Change } from '../state/useProject'
import type { Item, Track, Video } from '../types'
import { round } from './time'

const own = (it: Item | Track) => ('volume' in it && typeof it.volume === 'number' ? it.volume : 1)

/** Notes have one volume. Of several sounds, the loudest one. */
export const volumeOf = (track: Track) =>
  track.type === 'audio' ? Math.max(0, ...track.items.map(own)) : own(track)

/** One change for the whole track. Its sounds keep the difference there was between them. */
export function withVolume(raw: Video, id: string, volume: number): Change | null {
  const track = raw.tracks.find((it) => it.id === id)
  if (!track) return null
  if (track.type !== 'audio') return { name: 'set', args: { id, values: { volume } } }
  const before = volumeOf(track)
  const items = track.items.map((it): Item => ({ ...it, volume: before ? round((own(it) * volume) / before) : volume }))
  return { name: 'set-video', args: { values: { tracks: raw.tracks.map((it) => (it === track ? { ...it, items } : it)) } } }
}
