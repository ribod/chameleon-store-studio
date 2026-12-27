import { FileUp } from 'lucide-preact'
import { useRef, useState } from 'preact/hooks'
import { recordings, type Recording } from '../../logic/files'
import type { Piece } from '../../logic/pieces'
import type { Obj } from '../../types'
import { Icon } from '../Icon'
import { Listen } from '../Listen'
import { PieceCard, Thumbnail, Wave } from '../PieceCard'
import { Tabs } from '../Tabs'
import type { Library } from './Library'
import { useResources } from './useResources'

const TABS = [
  { id: 'clip', label: 'Clips' },
  { id: 'image', label: 'Images' },
  { id: 'sound', label: 'Sounds' },
  { id: 'font', label: 'Fonts' },
  { id: 'color', label: 'Colours' },
] as const
type Tab = (typeof TABS)[number]['id']

const name = (path: string) => path.slice(path.lastIndexOf('/') + 1)

/** Everything the project has to make videos with, by type. */
export function MediaLibrary(library: Library) {
  const { project } = library
  const [tab, setTab] = useState<Tab>('clip')
  const [find, setFind] = useState('')
  const [over, setOver] = useState(false)
  const input = useRef<HTMLInputElement>(null)

  const bring = async (files: FileList | null) => {
    for (const file of files ?? []) {
      const made = await project.bring(file)
      if (made) setTab(made.type as Tab)
    }
  }
  const enter = (e: DragEvent) => {
    if (!e.dataTransfer?.types.includes('Files')) return
    e.preventDefault()
    setOver(true)
  }
  return (
    <div class={over ? 'drop over' : 'drop'}
      onDragEnter={enter} onDragOver={enter}
      onDragLeave={() => setOver(false)}
      onDrop={(e) => {
        setOver(false)
        if (!e.dataTransfer?.files.length) return
        e.preventDefault()
        bring(e.dataTransfer.files)
      }}>
      <Tabs label="Type of file" tabs={TABS} tab={tab} setTab={setTab} />
      <div class="row">
        <input type="search" aria-label="Search" placeholder="Search" value={find} onInput={(e) => setFind(e.currentTarget.value)} />
        <button type="button" title="Copies files of your computer into the project" onClick={() => input.current!.click()}>
          <Icon as={FileUp} />Import
        </button>
        <input type="file" hidden multiple ref={input}
          onChange={(e) => { bring(e.currentTarget.files); e.currentTarget.value = '' }} />
      </div>
      {tab === 'clip' && <Clips {...library} find={find} />}
      {tab === 'image' && <Images {...library} find={find} />}
      {tab === 'sound' && <Sounds {...library} find={find} />}
      {tab === 'font' && <Fonts {...library} find={find} />}
      {tab === 'color' && <Colours {...library} find={find} />}
      <p><small>Drag files of your computer here to import them. Drag a card to the timeline to use it.</small></p>
    </div>
  )
}

type Found = Library & { find: string }
const has = (text: string, find: string) => text.toLowerCase().includes(find.toLowerCase())

export function Clips({ project, assets, locale, add, find }: Found) {
  const video = project.doc!.raw
  const found = recordings(assets, video.locales).filter((it) => has(it.name, find))
  const picture = ({ files }: Recording) => (files.find((it) => it.path.includes(`-${locale}.`)) ?? files[0]).path
  if (!found.length) return <p>No clips yet. Import a recording, or record your composables with @StoreVideoClip.</p>
  return (
    <div class="pieces">
      {found.map((it) => {
        // The name the video already gives it
        const known = Object.entries(video.clips ?? {}).find(([, clip]) => clip.src === it.src)?.[0]
        const clip = { name: known ?? unused(it.name, video.clips ?? {}), src: it.src }
        const length = it.files[0].seconds
        return (
          <PieceCard key={it.src} add={add} about={`${length ?? '?'} s${it.files.length > 1 ? ` · ${it.files.length} files` : ''}`}
            piece={{ label: it.name, tracks: ['device', 'media'], item: { clip: clip.name }, length, clip }}>
            <Thumbnail path={picture(it)} />
          </PieceCard>
        )
      })}
    </div>
  )
}

function unused(name: string, clips: object) {
  let id = name
  for (let i = 2; id in clips; i++) id = `${name}-${i}`
  return id
}

export function Images({ assets, add, find }: Found) {
  const app = [...useResources('drawable', find), ...useResources('mipmap', find)].flat()
  const piece = (label: string, image: string): Piece => ({ label, tracks: ['media'], item: { image } })
  const own = assets.filter((it) => it.type === 'image' && has(it.path, find))
  return (
    <>
      <div class="pieces">
        {own.map((it) => (
          <PieceCard key={it.path} add={add} about={it.size?.replace('x', ' × ')} piece={piece(name(it.path), it.path)}>
            <Thumbnail path={it.path} />
          </PieceCard>
        ))}
        {app.map((it) => (
          <PieceCard key={it.ref + it.module} add={add} about="from the app" piece={piece(it.name, it.ref)}>
            <Thumbnail path={it.ref} />
          </PieceCard>
        ))}
      </div>
      {!own.length && !app.length && <p>No images found.</p>}
    </>
  )
}

export function Sounds({ assets, add, find }: Found) {
  const found = assets.filter((it) => it.type === 'sound' && has(it.path, find))
  if (!found.length) return <p>No sounds yet. Import one, or write notes in the Sound phase.</p>
  return (
    <div class="pieces long">
      {found.map((it) => (
        <div class="piece-holder" key={it.path}>
          <PieceCard add={add} about={`${it.seconds ?? '?'} s`}
            piece={{ label: name(it.path), tracks: ['audio'], item: { src: it.path }, length: it.seconds }}>
            <Wave path={it.path} />
          </PieceCard>
          <Listen label={name(it.path)} address={`file?${new URLSearchParams({ path: it.path })}`} />
        </div>
      ))}
    </div>
  )
}

function Fonts({ project, assets, find }: Found) {
  const app = useResources('font', find).flat()
  const { doc, write } = project
  const files = assets.filter((it) => it.type === 'font' && has(it.path, find)).map((it) => ({ ref: it.path, label: name(it.path) }))
  const all = [...files, ...app.map((it) => ({ ref: it.ref, label: it.name }))]
  if (!all.length) return <p>No fonts found. Import a .ttf or .otf file.</p>
  const values = doc!.raw.font && typeof doc!.raw.font === 'object' ? Object.values(doc!.raw.font as Obj) : [doc!.raw.font]
  return (
    <ul class="rows-list">
      {all.map(({ ref, label }) => (
        <li key={ref}>
          <span>{label}</span>
          <button type="button" aria-pressed={values.every((it) => it === ref)}
            onClick={() => write(() => ({ name: 'set-video', args: { values: { font: ref } } }))}>
            {values.every((it) => it === ref) ? 'Font of the video' : 'Use in the video'}
          </button>
        </li>
      ))}
    </ul>
  )
}

function Colours({ add, find }: Found) {
  const found = useResources('color', find).flat()
  if (!found.length) return <p>The app has no colours in its resources.</p>
  return (
    <div class="pieces small">
      {found.map((it) => (
        <PieceCard key={it.ref + it.module} add={add} about={it.value}
          piece={{ label: it.name, tracks: ['media'], item: { color: it.ref }, length: Infinity }}>
          <span class="swatch" style={{ background: css(it.value) }} />
        </PieceCard>
      ))}
    </div>
  )
}

/** Android writes the transparency first and the browser last. */
const css = (value: string) => value.replace(/^#(..)(......)$/, '#$2$1')
