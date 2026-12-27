/** Written notes, `"beat pitch length velocity"`, like `Note.kt` reads them. */
export interface Note {
  /** Its place in the list of the file. */
  index: number
  beat: number
  pitch: number
  length: number
  velocity: number
}

export const DRUMS: Record<string, number> = {
  kick: 36, snare: 38, clap: 39, hat: 42, 'open-hat': 46, shaker: 70, tom: 45, crash: 49,
}
const DRUM_OF: Record<number, string> = {
  35: 'kick', 36: 'kick', 37: 'snare', 38: 'snare', 40: 'snare', 39: 'clap', 42: 'hat', 44: 'hat', 46: 'open-hat',
  41: 'tom', 43: 'tom', 45: 'tom', 47: 'tom', 48: 'tom', 50: 'tom',
  49: 'crash', 51: 'crash', 52: 'crash', 53: 'crash', 55: 'crash', 57: 'crash', 59: 'crash',
}
export const drumName = (pitch: number) => DRUM_OF[pitch] ?? 'shaker'

const NAMES = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B']
export const pitchName = (pitch: number) => NAMES[pitch % 12] + (Math.floor(pitch / 12) - 1)

function pitchOf(text: string, drums: boolean): number | undefined {
  if (/^\d+$/.test(text)) return Number(text) <= 127 ? Number(text) : undefined
  if (drums) return DRUMS[text]
  const match = /^([A-Ga-g])([#b]?)(-1|\d)$/.exec(text)
  if (!match) return
  const [, letter, sign, octave] = match
  const pitch = (Number(octave) + 1) * 12 + NAMES.indexOf(letter.toUpperCase()) + (sign === '#' ? 1 : sign === 'b' ? -1 : 0)
  return pitch >= 0 && pitch <= 127 ? pitch : undefined
}

/** The notes that can be read. The others stay in the file as they are. */
export function readNotes(list: string[], drums: boolean): Note[] {
  return list.flatMap((text, index) => {
    const parts = text.trim().split(/\s+/)
    const [beat, length, velocity] = [Number(parts[0]), Number(parts[2]), Number(parts[3] ?? 0.8)]
    const pitch = pitchOf(parts[1] ?? '', drums)
    if (parts.length < 3 || parts.length > 4 || !(beat >= 0) || !(length > 0) || !(velocity >= 0 && velocity <= 1) || pitch === undefined) return []
    return [{ index, beat, pitch, length, velocity }]
  })
}

const short = (value: number) => Math.round(value * 10000) / 10000

/** The list with [note] written in its place, or at the end. The pitch keeps its spelling if it did not move. */
export function withNote(list: string[], note: Omit<Note, 'index'> & { index?: number }, drums: boolean): string[] {
  const before = note.index === undefined ? undefined : list[note.index]?.trim().split(/\s+/)[1]
  const pitch = before !== undefined && pitchOf(before, drums) === note.pitch ? before : drums ? drumName(note.pitch) : pitchName(note.pitch)
  const text = `${short(note.beat)} ${pitch} ${short(note.length)} ${short(note.velocity)}`
  return note.index === undefined ? [...list, text] : list.map((it, i) => (i === note.index ? text : it))
}
