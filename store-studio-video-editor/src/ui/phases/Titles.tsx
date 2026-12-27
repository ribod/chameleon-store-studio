import type { Piece } from '../../logic/pieces'
import type { Obj } from '../../types'
import { PieceCard } from '../PieceCard'
import { Sample } from '../Sample'
import type { Library } from './Library'

const TITLES: { label: string; item: Obj }[] = [
  { label: 'Word by word', item: { enter: 'word-rise' } },
  { label: 'Letter by letter', item: { enter: 'letters' } },
  { label: 'Typed', item: { enter: 'type' } },
  { label: 'Come closer', item: { enter: 'zoom' } },
  { label: 'From the side', item: { enter: 'slide' } },
  { label: 'From below', item: { enter: 'rise' } },
  { label: 'Appear', item: { enter: 'fade' } },
  { label: 'All at once', item: { enter: 'cut' } },
  { label: 'Big title', item: { enter: 'word-rise', size: 0.13, weight: 900 } },
  { label: 'Two colours', item: { enter: 'letters', colors: ['#7C5CFF', '#52D6FF'] } },
  { label: 'Highlighted', item: { enter: 'rise', highlight: '#7C5CFF' } },
  { label: 'Counter', item: { enter: 'fade', text: '12,480', size: 0.13, weight: 900, count: 1.2 } },
]

export function Titles({ project, locale, assets, add }: Library) {
  const own = project.doc?.video.font as string | Record<string, string> | undefined
  const font = (typeof own === 'object' ? own[locale] ?? Object.values(own)[0] : own) ?? assets.find((it) => it.type === 'font')?.path
  return (
    <div class="pieces">
      {TITLES.map(({ label, item }) => {
        const title = { text: 'Your title', size: 0.08, weight: 800, color: '#FFFFFF', ...item }
        const piece: Piece = { label, tracks: ['text'], item: { ...title, exit: 'fade' } }
        return (
          <PieceCard key={label} piece={piece} add={add}>
            {/* Larger than in the video, so it can be read on a card */}
            <Sample type="text" item={{ ...title, size: title.size * 1.7, y: 0.5, exit: 'cut' }} font={font} seconds={1.8} />
          </PieceCard>
        )
      })}
    </div>
  )
}
