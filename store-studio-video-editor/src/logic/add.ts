import type { Item, Json, Obj, Video } from '../types'
import { round } from './time'

const ids = (video: Video) =>
  new Set(video.tracks.flatMap((track) => [track, ...track.items, ...(track.camera ?? [])]).map((it) => it.id))

/** Also what the chosen format hides, so that its ids are not given again. */
export const withHidden = (video: Video, raw: Video): Video => ({ ...video, tracks: [...video.tracks, ...raw.tracks] })

/** [prefix], or `prefix-2` and so on, not used by any track, element or camera key. */
export function freeId(video: Video, prefix: string) {
  const used = ids(video)
  let id = prefix
  for (let i = 2; used.has(id); i++) id = `${prefix}-${i}`
  return id
}

export function newTrack(video: Video, type: string, id: string) {
  const values: Obj = type === 'shape' ? { viewport: [100, 100] } : {}
  return { name: 'add-track' as const, args: { id, type, values } }
}

/** A start and end of [length] seconds from the playhead, inside the video. */
export function span(video: Video, second: number, length: number) {
  const fps = video.fps ?? 60
  const start = round(Math.max(0, Math.min(Math.round(second * fps) / fps, video.duration - length)))
  return { start, end: round(Math.min(video.duration, start + length)) }
}

/** The sound file a new audio element starts with: the one of another, when there is one. */
export const knownSound = (video: Video) =>
  video.tracks.filter((track) => track.type === 'audio').flatMap((track) => track.items)[0]?.src as Json | undefined

/** A new element for [track] that `check` accepts. Throws with the reason when it cannot. */
export function newItem(video: Video, trackId: string, second: number, sound = ''): Item {
  const track = video.tracks.find((it) => it.id === trackId)!
  const item = { id: freeId(video, `${trackId}-1`), ...span(video, second, 2) }
  const needsDevice = () => {
    if (!video.tracks.some((it) => it.type === 'device')) throw new Error('Add a device track first: there is no phone to use it on')
  }
  switch (track.type) {
    case 'media':
      return { ...item, color: '#202530' }
    case 'device': {
      const clip = Object.keys(video.clips ?? {})[0]
      if (!clip) throw new Error('Import a clip first: there is nothing to show')
      return { ...item, clip }
    }
    case 'lift':
      needsDevice()
      return { ...item, zone: [0.25, 0.4, 0.5, 0.2] }
    case 'tap':
      needsDevice()
      return { ...item, zone: [0.4, 0.45, 0.2, 0.1] }
    case 'shape': {
      const [width, height] = (track.viewport as number[] | undefined) ?? [100, 100]
      return { ...item, path: `M0 0H${width}V${height}H0Z` }
    }
    case 'effect':
      return { ...item, style: 'rings', colors: ['#FFFFFF'] }
    case 'audio': {
      const src = sound || knownSound(video)
      if (!src) throw new Error('Write the sound file, for example assets/song.m4a')
      return { ...item, src }
    }
    case 'notes':
      return { ...item, notes: [track.instrument === 'drums' ? '0 kick 1' : '0 C4 1'] }
    default:
      return { ...item, text: 'Text' }
  }
}

/** A copy of the element [id] of [raw] right after it, or in the same place when it does not fit. */
export function duplicate(raw: Video, id: string) {
  for (const track of raw.tracks) {
    const item = track.items.find((it) => it.id === id)
    const key = track.camera?.find((it) => it.id === id)
    const node = item ?? key
    if (!node) continue
    const copy: Obj = { ...node, id: freeId(raw, `${id}-copy`) }
    if (item) {
      const length = item.end - item.start
      if (item.end + length <= raw.duration) Object.assign(copy, { start: item.end, end: round(item.end + length) })
    } else copy.at = round(Math.min(raw.duration, key!.at + 0.5))
    return { name: 'add' as const, args: { track: track.id, item: copy, ...(key && { list: 'camera' }) } }
  }
  return null
}
