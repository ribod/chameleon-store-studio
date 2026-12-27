import type { Doc, Element, Json, Obj, Track, Video } from '../types'

export const PREVIEW_FPS = 30
export const SOUND_TRACKS = new Set(['audio', 'notes'])
export const isSoundTrack = (type: string) => SOUND_TRACKS.has(type)

/** Reads a stored list of ids from JSON, ignoring anything broken. */
export function parseIds(text: string | null): Set<string> {
  if (!text) return new Set()
  try {
    const value = JSON.parse(text)
    return Array.isArray(value) ? new Set(value.filter((it): it is string => typeof it === 'string')) : new Set()
  } catch {
    return new Set()
  }
}

/** Returns a new set with [id] added or removed. */
export function toggleId(ids: ReadonlySet<string>, id: string): Set<string> {
  const next = new Set(ids)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  return next
}

export const previewStep = (second: number) => Math.floor(second * PREVIEW_FPS + 1e-6)

/** Paths that were known before and changed or disappeared on disk. */
export function changedFiles(before: Record<string, string>, after: Record<string, string>): string[] {
  return Object.keys(before).filter((path) => after[path] !== before[path])
}

/** Changes only when what is heard in [locale] may have changed. */
export function soundSignature(doc: Pick<Doc, 'format' | 'video' | 'files'>, locale: string): string {
  const tracks = doc.video.tracks.filter((track) => SOUND_TRACKS.has(track.type))
  const srcs = tracks.flatMap((track) => track.items ?? []).flatMap((item) => {
    const src = item.src
    if (src === undefined || src === null) return []
    return typeof src === 'object' ? Object.values(src).map(String) : [String(src)]
  })
  return JSON.stringify([
    doc.video.id, doc.format, locale, doc.video.duration, tracks,
    srcs.map((path) => [path, doc.files[path] ?? '']),
  ])
}

export interface Found {
  kind: 'track' | 'item' | 'key'
  track: Track
  node: Element
}

/** A track just made may have no items. */
export function read(text: string): Video {
  const video = JSON.parse(text) as Video
  return { ...video, tracks: (video.tracks ?? []).map((track) => ({ ...track, items: track.items ?? [] })) }
}

export function find(video: Video, id: string | null): Found | null {
  for (const track of video.tracks) {
    if (track.id === id) return { kind: 'track', track, node: track }
    const item = track.items.find((it) => it.id === id)
    if (item) return { kind: 'item', track, node: item }
    const key = track.camera?.find((it) => it.id === id)
    if (key) return { kind: 'key', track, node: key }
  }
  return null
}

/** The element as written for [format]: its own fields with what the format changes on top. */
export function written(raw: Video, id: string, format: string): Obj {
  const base = find(raw, id)?.node ?? {}
  const all: Obj = { ...base, ...(format ? raw.formats?.[format]?.changes?.[id] : undefined) }
  return Object.fromEntries(Object.entries(all).filter(([, value]) => value !== null))
}

const RESOURCE =
  /^(?::[\w.:-]*#)?(?:@(?:string|plurals|drawable|mipmap|font|color)\/[\w.]+|Res\.(?:string|plurals|drawable|font)\.\w+)$/

const isRef = (value: Json): value is string => typeof value === 'string' && RESOURCE.test(value)

/** The names of the app resources [value] takes its content from, if it does. */
export function origins(value: Json | undefined): string[] {
  if (value === undefined || value === null) return []
  if (isRef(value)) return [value]
  if (typeof value !== 'object' || Array.isArray(value)) return []
  if (typeof value.resource === 'string') return [value.resource]
  return Object.values(value).flatMap(origins)
}

export interface Problem {
  error: boolean
  text: string
  /** The element it is about and the format it happens in, when the line says so. */
  id?: string
  format?: string
}

/** Reads the answer of `check`, one `error: where: message` per line. */
export function problems(answer: string, raw: Video): Problem[] {
  return answer.split('\n').flatMap((line) => {
    const match = /^(error|warning): (.*)$/.exec(line)
    if (!match) return []
    const where = match[2].split(': ')[0]
    const slash = where.indexOf('/')
    const format = slash > 0 && raw.formats?.[where.slice(0, slash)] ? where.slice(0, slash) : ''
    const id = format ? where.slice(slash + 1) : where
    return [{ error: match[1] === 'error', text: match[2], id: find(raw, id) ? id : undefined, format }]
  })
}

const ENTERING = [0.03, 0.07, 0.1, 0.15, 0.2, 0.25, 0.3, 0.35, 0.4, 0.5, 0.6]

/**
 * The seconds where something is drawn in a way not seen before: while each element enters, when it
 * rests and before it leaves. First the ones after [from], which will be seen sooner.
 */
export function rehearsal(video: Video, from: number): number[] {
  const seconds = video.tracks.filter((it) => !isSoundTrack(it.type))
    .flatMap((track) => track.items)
    .flatMap(({ start, end }) => [...ENTERING.map((it) => start + it).filter((it) => it < end), (start + end) / 2, end - 0.1])
    .map((it) => Math.round(it * PREVIEW_FPS) / PREVIEW_FPS).filter((it) => it >= 0 && it < video.duration)
  return [...new Set(seconds)].sort((a, b) => Number(a < from) - Number(b < from) || a - b)
}
