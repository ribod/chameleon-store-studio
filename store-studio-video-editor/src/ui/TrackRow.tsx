import { Volume2, VolumeX } from 'lucide-preact'
import { lanes, px, toPixels } from '../logic/time'
import { isSoundTrack } from '../logic/video'
import { clipFile, pick, type Asset } from '../logic/files'
import { useThumbnail } from '../state/thumbnails'
import type { Item, Track, Video } from '../types'
import { Icon, trackIcon } from './Icon'
import type { Begin, Ghost } from './useDrag'

interface Props {
  track: Track
  video: Video
  locale: string
  zoom: number
  width: number
  selected: string | null
  select(id: string): void
  muted: boolean
  toggleMute(id: string): void
  ghost?: Ghost
  begin: Begin
  assets: Asset[]
  /** It does not take what is being dragged. */
  dim: boolean
  /** Where what is being dragged would go. */
  drop?: { second: number; length: number }
}

const LANE = 32

/** The seconds of the video where the marks of the clip of [item] fall. */
function marks(video: Video, locale: string, item: Item): number[] {
  const all = video.clips?.[String(item.clip)]?.marks
  if (!all) return []
  const second = (name: string) => Number(pick(all[name], locale, video.locales))
  const from = typeof item.from === 'string' ? second(item.from) || 0 : Number(item.from ?? 0)
  const speed = Number(item.speed ?? 1) || 1
  return Object.keys(all)
    .map((name) => item.start + (second(name) - from) / speed)
    .filter((at) => at > item.start && at < item.end)
}

export function TrackRow({ track, video, locale, zoom, width, selected, select, muted, toggleMute, ghost, begin, assets, dim, drop }: Props) {
  const items = track.items.map((it) => (ghost?.id === it.id ? { ...it, ...ghost.values } : it))
  const { lane, count } = lanes(items)
  const keys = track.camera ?? []
  // Many pieces at once, like those of a logo, share the height of four
  const line = count > 4 ? Math.max(5, (LANE * 4) / count) : LANE
  const type = track.type[0].toUpperCase() + track.type.slice(1)
  const sounds = isSoundTrack(track.type)
  return (
    <div class={['track', sounds && muted && 'muted', dim && 'dim'].filter(Boolean).join(' ')} data-track={track.id}>
      <div class="label">
        <button type="button" class="track-select" aria-pressed={selected === track.id}
          title={`${track.id} (${track.type})`} onClick={() => select(track.id)}>
          <Icon as={trackIcon(track.type)} />
          <span class="track-text">{track.id} <small>{track.type}</small></span>
        </button>
        {sounds && (
          <button type="button" class="icon-btn track-mute" aria-pressed={muted}
            aria-label={`Mute ${track.id}`} title="Mute in the preview" onClick={() => toggleMute(track.id)}>
            <Icon as={muted ? VolumeX : Volume2} />
          </button>
        )}
      </div>
      <div class="lane" style={{ width: px(width), height: px(count * line + (keys.length ? LANE : 0)) }}>
        {items.map((item) => (
          <button type="button" key={item.id} class="block" aria-pressed={selected === item.id}
            aria-label={`${type} ${item.id}, ${item.start.toFixed(1)} to ${item.end.toFixed(1)} s`}
            style={{ left: px(toPixels(item.start, zoom)), width: px(toPixels(item.end - item.start, zoom)), top: px(lane.get(item.id)! * line), ...(line < LANE && { height: px(line - 1), marginTop: 0 }) }}
            onFocus={() => select(item.id)} onClick={() => select(item.id)}
            onPointerDown={(e) => begin(e, item.id, 'move', item)}>
            <Art item={item} video={video} locale={locale} zoom={zoom} assets={assets} />
            <span class="handle start" onPointerDown={(e) => begin(e, item.id, 'start', item)} />
            {line >= 16 && <span class="name">{item.text ? pick(item.text, locale, video.locales) : item.id}</span>}
            {marks(video, locale, item).map((at) => <i key={at} class="mark" style={{ left: px(toPixels(at - item.start, zoom)) }} />)}
            <span class="handle end" onPointerDown={(e) => begin(e, item.id, 'end', item)} />
          </button>
        ))}
        {drop && (
          <span class="drop-place" style={{ left: px(toPixels(drop.second, zoom)), width: px(toPixels(Math.max(0.2, Math.min(drop.length, video.duration - drop.second)), zoom)) }} />
        )}
        {keys.map((key) => {
          const at = ghost?.id === key.id ? Number(ghost.values.at) : key.at
          return (
            <button type="button" key={key.id} class="diamond" aria-pressed={selected === key.id}
              aria-label={`Camera key ${key.id}, at ${at.toFixed(1)} s`} title={key.id}
              style={{ left: px(toPixels(at, zoom)), top: px(count * line) }}
              onFocus={() => select(key.id)} onClick={() => select(key.id)}
              onPointerDown={(e) => begin(e, key.id, 'move', key)} />
          )
        })}
      </div>
    </div>
  )
}

/** What a block looks like: the recording, the picture or the wave of the sound. */
function Art({ item, video, locale, zoom, assets }: { item: Item; video: Video; locale: string; zoom: number; assets: Asset[] }) {
  const sound = item.src === undefined ? undefined : pick(item.src, locale, video.locales)
  const seen = item.clip ? clipFile(video, String(item.clip), locale) : item.image ? pick(item.image, locale, video.locales) : undefined
  const url = useThumbnail(sound ?? seen, sound ? 2048 : 128)
  if (!url) return null
  if (!sound) return <span class="art" style={{ backgroundImage: `url(${url})` }} />
  const seconds = assets.find((it) => it.path === sound)?.seconds
  if (!seconds) return null
  const mask = `url(${url}) ${px(-toPixels(Number(item.from ?? 0), zoom))} 0 / ${px(toPixels(seconds, zoom))} 100% no-repeat`
  return <span class="art wave" style={{ mask }} />
}

interface Mini {
  track: Track
  zoom: number
  width: number
  /** The phase where it is changed. */
  where: string
  open(): void
}

/** A track of another phase: where its elements are, and a way to go there. */
export function MiniTrack({ track, zoom, width, where, open }: Mini) {
  return (
    <button type="button" class="track mini" onClick={open} title={`${track.id}: open in ${where}`} aria-label={`${track.id}, open in ${where}`}>
      <span class="label">{track.id}</span>
      <span class="lane" style={{ width: px(width) }}>
        {track.items.map((it) => <i key={it.id} style={{ left: px(toPixels(it.start, zoom)), width: px(toPixels(it.end - it.start, zoom)) }} />)}
      </span>
    </button>
  )
}
