import { useState } from 'preact/hooks'
import type { Piece } from '../../logic/pieces'
import { PieceCard } from '../PieceCard'
import { Tabs } from '../Tabs'
import type { Library } from './Library'
import { Titles } from './Titles'
import { useResources } from './useResources'

const TABS = [
  { id: 'titles', label: 'Titles' },
  { id: 'subtitles', label: 'Subtitles' },
  { id: 'project', label: 'Texts of the app' },
] as const

/** Everything that is read. */
export function TextLibrary(library: Library) {
  const [tab, setTab] = useState<(typeof TABS)[number]['id']>('titles')
  return (
    <>
      <Tabs label="What to add" tabs={TABS} tab={tab} setTab={setTab} />
      {tab === 'titles' && <Titles {...library} />}
      {tab === 'subtitles' && <Subtitles {...library} />}
      {tab === 'project' && <ProjectTexts {...library} />}
    </>
  )
}

const SUBTITLE: Piece = { label: 'Subtitle', tracks: ['subtitles'], length: 2.5, item: { text: 'What is happening' } }

function Subtitles({ add }: Library) {
  return (
    <>
      <div class="pieces long">
        <PieceCard piece={SUBTITLE} add={add}><b class="subtitle-sample">What is happening</b></PieceCard>
      </div>
      <p><small>They are drawn at the bottom of the video and exported as an .srt file for each language.</small></p>
    </>
  )
}

/** The texts the app already has, in every language of the video. */
function ProjectTexts({ project, add }: Library) {
  const [find, setFind] = useState('')
  const locales = project.doc!.video.locales
  return (
    <>
      <input type="search" aria-label="Search texts" placeholder="Search the texts of the app" value={find}
        onInput={(e) => setFind(e.currentTarget.value)} />
      <p><small>The video keeps the name of the text, so it follows the app when its words or translations change.</small></p>
      <Found find={find} locales={locales} add={add} />
    </>
  )
}

function Found({ find, locales, add }: { find: string; locales: string[]; add(piece: Piece): void }) {
  const found = useResources('string', find, locales)
  if (!found[0]?.length) return <p>No texts found.</p>
  return (
    <ul class="texts">
      {found[0].map((it) => (
        <li key={it.module + it.ref}>
          <PieceCard add={add} piece={{ label: it.name, tracks: ['text', 'subtitles'], item: { text: it.ref } }}
            about={locales.map((locale, i) => (
              <span key={locale}><b>{locale}</b> {found[i]?.find((other) => other.ref === it.ref)?.value}</span>
            ))} />
        </li>
      ))}
    </ul>
  )
}
