import type { Obj } from '../types'

/** Something written with notes, ready to use. All go together: C major at 120 beats per minute. */
export interface Melody {
  label: string
  about: string
  instrument: string
  /** Seconds. The ones that repeat go to the end of the video. */
  length: number
  item: Obj & { notes: string[] }
}

const again = (label: string, about: string, instrument: string, loop: number, notes: string[]): Melody =>
  ({ label, about, instrument, length: Infinity, item: { loop, notes } })
const once = (label: string, about: string, instrument: string, length: number, notes: string[]): Melody =>
  ({ label, about, instrument, length, item: { notes } })

const CHORDS = [['C4', 'E4', 'G4'], ['A3', 'C4', 'E4'], ['F3', 'A3', 'C4'], ['G3', 'B3', 'D4']]
const ROOTS = [['C2', 'G2'], ['A1', 'E2'], ['F1', 'C2'], ['G1', 'D2']]

export const MELODIES: Melody[] = [
  again('Beat', 'Drums that repeat', 'drums', 4, [
    '0 kick 0.5 0.9', '0.5 hat 0.25 0.4', '1 clap 0.5 0.6', '1.5 hat 0.25 0.4',
    '2 kick 0.5 0.9', '2.5 kick 0.5 0.6', '3 clap 0.5 0.6', '3.5 hat 0.25 0.5',
  ]),
  again('Soft beat', 'Light drums that repeat', 'drums', 4, [
    '0 kick 0.5 0.6', '0.5 shaker 0.25 0.3', '1 shaker 0.25 0.4', '1.5 shaker 0.25 0.3',
    '2 kick 0.5 0.5', '2.5 shaker 0.25 0.3', '3 shaker 0.25 0.4', '3.5 shaker 0.25 0.3',
  ]),
  again('Bass line', 'Low notes that repeat', 'bass', 16, ROOTS.flatMap(([low, high], i) => [
    `${i * 4} ${low} 1.5 0.9`, `${i * 4 + 1.5} ${low} 0.5 0.6`, `${i * 4 + 2} ${high} 1 0.7`, `${i * 4 + 3.5} ${low} 0.5 0.6`,
  ])),
  again('Soft chords', 'A calm background that repeats', 'pad', 16, CHORDS.flatMap((chord, i) => chord.map((note) => `${i * 4} ${note} 4 0.5`))),
  again('Bright strings', 'Mandolin that repeats', 'mandolin', 16, CHORDS.flatMap((chord, i) =>
    [0, 1, 2, 1, 0, 2, 1, 2].map((note, step) => `${i * 4 + step / 2} ${chord[note]} 0.5 ${step % 4 ? 0.5 : 0.7}`))),
  again('Quiet piano', 'Slow notes that repeat', 'piano', 16, CHORDS.flatMap((chord, i) => [
    `${i * 4} ${chord[0]} 2 0.5`, `${i * 4 + 1} ${chord[2]} 2 0.4`, `${i * 4 + 2.5} ${chord[1]} 1.5 0.4`,
  ])),
  once('Success', 'When something goes well', 'bell', 1.5, ['0 E5 0.5 0.6', '0.5 G5 0.5 0.6', '1 C6 2 0.8']),
  once('Pop', 'For a tap or a text', 'bell', 0.5, ['0 A5 0.25 0.6']),
  once('Rise', 'Before something important', 'strings', 2, ['0 C4 4 0.4', '1 E4 3 0.5', '2 G4 2 0.6', '3 C5 1 0.8']),
  once('Ending', 'To close the video', 'piano', 3, [
    '0 G3 1 0.6', '0 D4 1 0.6', '1 A3 1 0.6', '1 E4 1 0.6', '2 C3 4 0.8', '2 G4 4 0.7', '2 C5 4 0.8',
  ]),
]
