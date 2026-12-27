import type { Change } from '../state/useProject'
import type { Item, Json, Obj, Track, Video } from '../types'
import { freeId, withHidden } from './add'
import { round } from './time'

/** Something of a library that can be put in the video. */
export interface Piece {
  /** What people read while they drag it. */
  label: string
  /** The types of track that take it. The first one is made when it falls where there is none. */
  tracks: string[]
  /** The fields of the new element. */
  item: Obj
  /** Seconds. 3 by default; Infinity goes to the end of the video. */
  length?: number
  /** The fields of the track, when one is made for it. */
  track?: Obj
  /** It always gets a track of its own. */
  alone?: boolean
  /** The recording it shows, when the video may not have it yet. */
  clip?: { name: string; src: Json }
}

/** What is drawn over what. The first tracks of a video are at the back. */
const LAYERS = ['media', 'device', 'lift', 'tap', 'shape', 'effect', 'text', 'subtitles', 'audio', 'notes']

export const takes = (track: Pick<Track, 'type'>, piece: Piece) => !piece.alone && piece.tracks.includes(track.type)

/** Where a new track of [type] goes: in front of the last one that is drawn under it. */
export const layerFor = (video: Video, type: string) =>
  video.tracks.findLastIndex((it) => LAYERS.indexOf(it.type) <= LAYERS.indexOf(type)) + 1

const free = (track: Track, start: number, end: number) => track.items.every((it) => it.end <= start || it.start >= end)

/**
 * Puts [piece] at [second], in the track [where], in a new one, or in any one that has room.
 * Everything is one change, so one undo takes it back.
 */
export function place(video: Video, raw: Video, piece: Piece, second: number, where: string | 'new' | 'any'): { id: string; change: Change } {
  if ((piece.tracks[0] === 'lift' || piece.tracks[0] === 'tap') && !raw.tracks.some((it) => it.type === 'device')) {
    throw new Error('Put a clip in a device first: there is no screen to use this on')
  }
  const fps = video.fps ?? 60
  const start = round(Math.max(0, Math.min(Math.round(second * fps) / fps, video.duration - Math.min(1, video.duration))))
  const end = round(Math.min(video.duration, start + (piece.length ?? 3)))
  const all = withHidden(video, raw)
  const named = raw.tracks.find((it) => it.id === where)
  const track = named && takes(named, piece)
    ? named
    : where === 'any' ? raw.tracks.findLast((it) => takes(it, piece) && it.type === piece.tracks[0] && free(it, start, end)) : undefined

  const type = track?.type ?? piece.tracks[0]
  const id = freeId(all, `${track?.id ?? type}-1`)
  const item: Item = { id, start, end, ...piece.item }
  const clip = piece.clip
  const position = layerFor(raw, type)
  const trackId = track?.id ?? freeId(all, type)
  if (clip && !raw.clips?.[clip.name]) {
    const tracks = track
      ? raw.tracks.map((it) => (it === track ? { ...it, items: [...it.items, item] } : it))
      : raw.tracks.toSpliced(position, 0, { id: trackId, type, ...piece.track, items: [item] })
    const clips = { ...raw.clips, [clip.name]: { src: clip.src } }
    return { id, change: { name: 'set-video', args: { values: { clips, tracks } } } }
  }
  if (track) return { id, change: { name: 'add', args: { track: track.id, item } } }
  return { id, change: { name: 'add-track', args: { id: trackId, type, position, values: { ...piece.track, items: [item] } } } }
}
