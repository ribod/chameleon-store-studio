import { Pointer, SquareDashed } from 'lucide-preact'
import { useState } from 'preact/hooks'
import type { Piece } from '../../logic/pieces'
import { PieceCard } from '../PieceCard'
import { Tabs } from '../Tabs'
import { Backgrounds } from './Backgrounds'
import type { Library } from './Library'
import { Clips, Images } from './Media'

const TABS = [
  { id: 'clips', label: 'Clips' },
  { id: 'backgrounds', label: 'Backgrounds' },
  { id: 'images', label: 'Images' },
  { id: 'extras', label: 'Extras' },
] as const

/** What is seen, except the words. */
export function EditLibrary(library: Library) {
  const [tab, setTab] = useState<(typeof TABS)[number]['id']>('clips')
  return (
    <>
      <Tabs label="What to add" tabs={TABS} tab={tab} setTab={setTab} />
      {tab === 'clips' && <Clips {...library} find="" />}
      {tab === 'backgrounds' && <Backgrounds {...library} />}
      {tab === 'images' && <Images {...library} find="" />}
      {tab === 'extras' && <Extras {...library} />}
    </>
  )
}

const shape = (label: string, path: string): Piece => ({
  label,
  tracks: ['shape'],
  alone: true,
  item: { path, color: '#FFFFFF', enter: 'grow' },
  track: { viewport: [100, 100] },
})
const SHAPES = [
  shape('Rectangle', 'M0 20H100V80H0Z'),
  shape('Rounded', 'M20 20H80A20 20 0 0 1 100 40V60A20 20 0 0 1 80 80H20A20 20 0 0 1 0 60V40A20 20 0 0 1 20 20Z'),
  shape('Circle', 'M50 0A50 50 0 0 1 50 100A50 50 0 0 1 50 0Z'),
  shape('Triangle', 'M50 7L100 93H0Z'),
  shape('Arrow', 'M0 38H60V12L100 50L60 88V62H0Z'),
  shape('Star', 'M50 0L61.8 33.8L97.6 34.5L69 56.2L79.4 90.5L50 70L20.6 90.5L31 56.2L2.4 34.5L38.2 33.8Z'),
]
const EFFECTS: Piece[] = [
  { label: 'Confetti', tracks: ['effect'], length: 2.5, item: { style: 'confetti', colors: ['#7C5CFF', '#52D6FF', '#7CE7C1'] } },
  { label: 'Rings', tracks: ['effect'], length: 1.5, item: { style: 'rings', colors: ['#FFFFFF'] } },
]
const ON_SCREEN: Piece[] = [
  { label: 'Tap', tracks: ['tap'], length: 1, item: { zone: [0.4, 0.45, 0.2, 0.1] } },
  { label: 'Lift', tracks: ['lift'], length: 2, item: { zone: [0.25, 0.4, 0.5, 0.2] } },
]

function Extras({ add }: Library) {
  return (
    <>
      <h2>On the screen of the app</h2>
      <div class="pieces small">
        {ON_SCREEN.map((it) => (
          <PieceCard key={it.label} piece={it} add={add}>
            {it.label === 'Tap' ? <Pointer size={28} aria-hidden="true" /> : <SquareDashed size={28} aria-hidden="true" />}
          </PieceCard>
        ))}
      </div>
      <p><small>With Pick, under the viewer, they go on the part of the app that you choose.</small></p>
      <h2>Shapes</h2>
      <div class="pieces small">
        {SHAPES.map((it) => (
          <PieceCard key={it.label} add={add}
            piece={{ ...it, track: { ...it.track, camera: [{ id: `${it.label.toLowerCase()}-place`, at: 0, size: 0.3, x: 0.5, y: 0.5 }] } }}>
            <svg viewBox="0 0 100 100" width="40" height="40" aria-hidden="true"><path d={String(it.item.path)} fill="currentColor" /></svg>
          </PieceCard>
        ))}
      </div>
      <h2>Effects</h2>
      <div class="pieces small">
        {EFFECTS.map((it) => (
          <PieceCard key={it.label} piece={it} add={add}>
            <span class="dots">{(it.item.colors as string[]).map((color) => <i key={color} style={{ background: color }} />)}</span>
          </PieceCard>
        ))}
      </div>
    </>
  )
}
