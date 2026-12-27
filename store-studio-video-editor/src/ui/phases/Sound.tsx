import { AudioLines, Bell, Drum, Guitar, Keyboard, Megaphone, Music, Piano, Waves, Zap, type LucideIcon } from 'lucide-preact'
import { useState } from 'preact/hooks'
import { INSTRUMENTS } from '../../logic/fields'
import { MELODIES } from '../../logic/melodies'
import type { Piece } from '../../logic/pieces'
import type { Obj } from '../../types'
import { Icon } from '../Icon'
import { Listen } from '../Listen'
import { PieceCard } from '../PieceCard'
import { Tabs } from '../Tabs'
import type { Library } from './Library'
import { Sounds } from './Media'
import { Mixer } from './Mixer'

const TABS = [
  { id: 'files', label: 'Sounds' },
  { id: 'notes', label: 'Melodies' },
  { id: 'mixer', label: 'Mixer' },
] as const

const ICONS: Record<string, LucideIcon> = {
  piano: Piano, mandolin: Guitar, bass: AudioLines, brass: Megaphone, strings: Music, pad: Waves, bell: Bell, lead: Zap, drums: Drum,
}

/** Everything that is heard. */
export function SoundLibrary(library: Library) {
  const [tab, setTab] = useState<(typeof TABS)[number]['id']>('files')
  return (
    <>
      <Tabs label="What to add" tabs={TABS} tab={tab} setTab={setTab} />
      {tab === 'files' && <Sounds {...library} find="" />}
      {tab === 'notes' && <Notes {...library} />}
      {tab === 'mixer' && <Mixer {...library} />}
    </>
  )
}

function Notes({ add }: Library) {
  return (
    <>
      <h2>Ready to use</h2>
      <p><small>They go well together. Change their notes in the piano roll.</small></p>
      <ul class="melodies">
        {MELODIES.map(({ label, about, instrument, length, item }) => (
          <Playable key={label} add={add} instrument={instrument} seconds={Math.min(length, 8)}
            piece={{ label, tracks: ['notes'], alone: true, length, track: { instrument }, item }} about={about} />
        ))}
      </ul>
      <h2>Write your own</h2>
      <ul class="melodies">
        {INSTRUMENTS.map((instrument) => (
          <Playable key={instrument} add={add} instrument={instrument} seconds={1}
            piece={{ label: instrument, tracks: ['notes'], alone: true, length: 4, track: { instrument }, item: { notes: [instrument === 'drums' ? '0 kick 1' : '0 C4 1'] } }} />
        ))}
      </ul>
    </>
  )
}

function Playable({ piece, about, instrument, seconds, add }: { piece: Piece; about?: string; instrument: string; seconds: number; add(piece: Piece): void }) {
  const item: Obj = piece.item
  const address = `sample?${new URLSearchParams({ type: 'notes', track: JSON.stringify(piece.track), item: JSON.stringify(item), seconds: String(seconds) })}`
  return (
    <li class="piece-holder">
      <PieceCard piece={piece} add={add} about={about}><Icon as={ICONS[instrument] ?? Keyboard} /></PieceCard>
      <Listen label={piece.label} address={address} />
    </li>
  )
}
