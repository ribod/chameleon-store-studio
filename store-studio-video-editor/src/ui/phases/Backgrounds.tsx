import { PaintBucket } from 'lucide-preact'
import { useState } from 'preact/hooks'
import type { Piece } from '../../logic/pieces'
import type { Item } from '../../types'
import { Colours } from '../Colours'
import { Icon } from '../Icon'
import { PieceCard } from '../PieceCard'
import { Sample } from '../Sample'
import type { Library } from './Library'

const BACKGROUNDS = [
  { label: 'Night sky', motion: 'aurora', colors: ['#0B1026', '#7C5CFF', '#2BD9C6'] },
  { label: 'Silk', motion: 'folds', colors: ['#2A0F6B', '#8B5CF6'] },
  { label: 'Hills', motion: 'waves', colors: ['#0F2A43', '#1F6F8B', '#99E1D9'] },
  { label: 'Dusk', motion: 'still', colors: ['#2B1055', '#D76D77', '#FFAF7B'] },
  { label: 'Travel in space', motion: 'stars', colors: ['#05060F', '#8EA6FF', '#FFFFFF'] },
  { label: 'City of lines', motion: 'grid', colors: ['#12062B', '#FF4FA3', '#FFB86B'] },
  { label: 'Soda', motion: 'bubbles', colors: ['#063B5C', '#3BC9DB', '#C5F6FA'] },
  { label: 'Big news', motion: 'rays', colors: ['#5B21B6', '#7C3AED', '#C4B5FD'] },
  { label: 'Pulse', motion: 'dots', colors: ['#0F172A', '#38BDF8', '#A5F3FC'] },
  { label: 'Paper', motion: 'still', colors: ['#FFFFFF', '#E8ECF4'] },
  { label: 'Morning', motion: 'aurora', colors: ['#FFF7ED', '#FDBA74', '#F9A8D4'] },
  { label: 'Linen', motion: 'folds', colors: ['#EFE6DA', '#D8C7B0'] },
  { label: 'Beach', motion: 'waves', colors: ['#E0F7FA', '#7DD3FC', '#BAE6FD'] },
  { label: 'Mint dots', motion: 'dots', colors: ['#ECFDF5', '#34D399', '#A7F3D0'] },
  { label: 'Sunrise', motion: 'rays', colors: ['#FFE8D6', '#FFB4A2', '#FFCDB2'] },
  { label: 'Forest', motion: 'aurora', colors: ['#06281E', '#22C55E', '#FACC15'] },
]

export function Backgrounds({ project, selected, add }: Library) {
  const [own, setOwn] = useState<string[]>()
  const chosen = project.doc?.video.tracks.filter((it) => it.type === 'media').flatMap((it) => it.items as Item[])
    .find((it) => it.id === selected && it.colors)
  return (
    <>
      <fieldset class="field">
        <legend>Colours</legend>
        <Colours min={2} value={own ?? BACKGROUNDS[0].colors} set={setOwn} />
      </fieldset>
      <button type="button" aria-pressed={!!own} onClick={() => setOwn(own ? undefined : BACKGROUNDS[0].colors)}>
        {own ? 'Back to their own colours' : 'Try these colours in all'}
      </button>
      <div class="pieces">
        {BACKGROUNDS.map(({ label, motion, colors }) => {
          const item = { colors: own ?? colors, motion }
          const piece: Piece = { label, tracks: ['media'], alone: true, length: Infinity, item }
          return (
            <div class="piece-holder" key={label}>
              <PieceCard piece={piece} add={add}><Sample type="media" item={item} seconds={3} swing /></PieceCard>
              {chosen && (
                <button type="button" class="icon-btn" aria-label={`Use ${label} in ${chosen.id}`} title={`Use it in ${chosen.id}`}
                  onClick={() => project.write(() => ({ name: 'set', args: { id: chosen.id, values: item } }))}>
                  <Icon as={PaintBucket} />
                </button>
              )}
            </div>
          )
        })}
      </div>
    </>
  )
}
