import { Copy, Plus } from 'lucide-preact'
import { useState } from 'preact/hooks'
import { operation, videoId, videoUrl } from '../../api'
import type { Asset } from '../../logic/files'
import { Icon } from '../Icon'
import { Thumbnail } from '../PieceCard'
import type { Library } from './Library'

const END = '.video.json'
const SHAPES = [
  { size: '1080x1920', label: 'Vertical, for phones' },
  { size: '1920x1080', label: 'Horizontal, for YouTube' },
  { size: '1080x1080', label: 'Square' },
]

/** Which video to work on. */
export function ProjectLibrary({ project, assets }: Library) {
  const { doc, say } = project
  const videos = assets.filter((it) => it.type === 'video')
  // Without a font a video cannot have texts
  const font = typeof doc?.raw.font === 'string' ? doc.raw.font : assets.find((it) => it.type === 'font')?.path
  const open = (id: string) => location.assign(videoUrl(id, 'media'))

  const copy = (id: string) => {
    let to = `${id}-copy`
    for (let i = 2; videos.some((it) => it.path === to + END); i++) to = `${id}-copy-${i}`
    operation('duplicate', { video: id, to }).then(() => open(to), (e) => say(e.message))
  }
  return (
    <>
      <h2>Videos</h2>
      <ul class="videos">
        {videos.map((it) => {
          const id = it.path.slice(0, -END.length)
          return (
            <li key={id}>
              <a href={videoUrl(id, 'media')} aria-current={id === videoId ? 'page' : undefined}>
                <span class="piece-picture">
                  <Thumbnail path={it.path} version={id === videoId ? doc?.resolvedHash : undefined} />
                </span>
                <b>{id}</b>
                <small>{about(it)}</small>
              </a>
              <button type="button" class="icon-btn" aria-label={`Duplicate ${id}`} title="Duplicate" onClick={() => copy(id)}>
                <Icon as={Copy} />
              </button>
            </li>
          )
        })}
      </ul>
      <NewVideo ready={assets.length > 0} locales={doc?.raw.locales ?? ['en-US']} font={font} say={say} open={open} />
    </>
  )
}

function about({ size, seconds, about }: Asset) {
  if (!size) return about.join(' ')
  const languages = about[about.length - 1]
  return `${size.replace('x', ' × ')} · ${seconds} s · ${languages}`
}

function NewVideo({ ready, locales, font, say, open }: { ready: boolean; locales: string[]; font?: string; say(text: string): void; open(id: string): void }) {
  const [name, setName] = useState('')
  const [size, setSize] = useState(SHAPES[0].size)
  const [duration, setDuration] = useState(15)
  const make = (e: Event) => {
    e.preventDefault()
    // The languages are the ones the other video of the project has
    operation('create', { video: name, size, duration, locales: locales.join(), ...(font && { font }) }).then(() => open(name), (e) => say(e.message))
  }
  return (
    <form class="new-video" onSubmit={make}>
      <h2>New video</h2>
      <label class="field">Name
        <input type="text" required pattern="[A-Za-z0-9_\-]+" title="Letters, numbers, - and _" placeholder="my-video"
          value={name} onInput={(e) => setName(e.currentTarget.value)} />
      </label>
      <label class="field">Shape
        <select value={size} onChange={(e) => setSize(e.currentTarget.value)}>
          {SHAPES.map((it) => <option key={it.size} value={it.size}>{it.label} ({it.size.replace('x', ' × ')})</option>)}
        </select>
      </label>
      <label class="field">Seconds
        <input type="number" required min="1" max="600" value={duration} onInput={(e) => setDuration(Number(e.currentTarget.value))} />
      </label>
      <button type="submit" class="wide primary" disabled={!ready}><Icon as={Plus} />Create</button>
    </form>
  )
}
