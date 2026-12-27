import type { Json, Obj } from '../types'

export type Kind = 'text' | 'number' | 'seconds' | 'colour' | 'choice' | 'yesno' | 'localized' | 'loose' | 'json' | 'code' | 'colours' | 'list'
export interface Field {
  name: string
  label: string
  kind: Kind
  choices?: string[]
}

const field = (name: string, label: string, kind: Kind, choices?: string[]): Field => ({ name, label, kind, choices })
const text = (name: string, label: string) => field(name, label, 'text')
const number = (name: string, label: string) => field(name, label, 'number')
const seconds = (name: string, label: string) => field(name, label, 'seconds')
const colour = (name: string, label: string) => field(name, label, 'colour')
const choice = (name: string, label: string, choices: string[]) => field(name, label, 'choice', choices)
const yesno = (name: string, label: string) => field(name, label, 'yesno')
const localized = (name: string, label: string) => field(name, label, 'localized')
/** A name, or a number or list written as JSON. */
const loose = (name: string, label: string) => field(name, label, 'loose')
const colours = (name: string, label: string) => field(name, label, 'colours')
const json = (name: string, label: string) => field(name, label, 'json')
/** Text of several lines, kept as typed. */
const code = (name: string, label: string) => field(name, label, 'code')

const times = [seconds('start', 'Start'), seconds('end', 'End')]
const clipPlay = [loose('from', 'Clip from (mark or second)'), number('speed', 'Speed')]
const place = [number('x', 'X (fraction)'), number('y', 'Y (fraction)')]

export const DEVICES = [
  'auto', 'phone', 'iphone', 'tablet', 'tablet-7', 'ipad', 'laptop', 'window', 'browser',
  'watch', 'watch-square', 'tv', 'car', 'xr', 'none',
]
const MOTIONS = ['still', 'folds', 'waves', 'aurora', 'dots', 'grid', 'stars', 'bubbles', 'rays']
export const INSTRUMENTS = ['piano', 'mandolin', 'bass', 'brass', 'strings', 'pad', 'bell', 'lead', 'drums']

const TRACKS: Record<string, Field[]> = {
  media: [],
  device: [
    choice('frame', 'Frame', DEVICES), number('fit', 'Fit in the canvas (0 to 1)'), number('sway', 'Sway'),
    number('beat', 'Beats per minute'), yesno('hole', 'Camera hole'), number('glare', 'Reflection on the glass (0 to 1)'), json('statusBar', 'Status bar'),
  ],
  lift: [text('device', 'Device track')],
  tap: [text('device', 'Device track')],
  text: [],
  shape: [json('viewport', 'Viewport [width, height]')],
  effect: [],
  audio: [],
  subtitles: [
    yesno('burn', 'Draw in the picture'), localized('font', 'Font'),
    number('size', 'Size (of shorter side)'), number('weight', 'Weight'), colour('color', 'Colour'),
    colour('background', 'Box colour'), number('y', 'Bottom (fraction)'),
    number('width', 'Widest line (fraction)'),
  ],
  notes: [
    choice('instrument', 'Instrument', INSTRUMENTS), number('tempo', 'Beats per minute'), number('volume', 'Volume'),
    number('pan', 'Left or right (-1 to 1)'), number('reverb', 'Reverb (0 to 1)'),
  ],
}

const ITEMS: Record<string, Field[]> = {
  media: [
    ...times, colour('color', 'Colour'), colours('colors', 'Gradient colours'), choice('motion', 'Motion', MOTIONS),
    code('shader', 'Shader (SkSL)'), localized('image', 'Image'), text('clip', 'Clip'), ...clipPlay,
    json('box', 'Box [x, y, width, height]'), number('opacity', 'Opacity'), number('drift', 'Slow zoom'),
    choice('enter', 'Enter', ['cut', 'fade', 'circle']), seconds('enterLength', 'Enter length'),
  ],
  device: [...times, text('clip', 'Clip'), ...clipPlay],
  lift: [...times, loose('zone', 'Zone'), number('scale', 'Scale'), number('radius', 'Corner radius'), number('dy', 'Move down')],
  tap: [...times, loose('zone', 'Zone'), choice('style', 'Style', ['halo', 'finger']), colour('color', 'Colour'), number('radius', 'Corner radius')],
  text: [
    ...times, localized('text', 'Text'), localized('font', 'Font'), number('size', 'Size (of width)'), number('weight', 'Weight'),
    colour('color', 'Colour'), colours('colors', 'Gradient colours'), number('outline', 'Outline only (of size)'),
    colour('highlight', 'Highlight band'), ...place, number('width', 'Widest line (fraction)'),
    choice('align', 'Align', ['center', 'left']), yesno('shadow', 'Shadow'), seconds('count', 'Count up during'),
    choice('enter', 'Enter', ['cut', 'type', 'letters', 'zoom', 'slide', 'fade', 'rise', 'word-rise']),
    choice('exit', 'Exit', ['cut', 'fade']),
  ],
  shape: [
    ...times, text('path', 'Path'), colour('color', 'Colour'), choice('enter', 'Enter', ['cut', 'fade', 'grow', 'grow-up']),
    seconds('enterLength', 'Enter length'), json('pivot', 'Pivot'),
  ],
  effect: [...times, choice('style', 'Style', ['confetti', 'rings']), colours('colors', 'Colours'), ...place, number('size', 'Size'), json('paths', 'Shapes')],
  audio: [
    ...times, localized('src', 'Sound file'), seconds('from', 'From second of the file'), number('volume', 'Volume'),
    seconds('fadeIn', 'Fade in'), seconds('fadeOut', 'Fade out'),
  ],
  subtitles: [...times, localized('text', 'Text')],
  notes: [...times, number('loop', 'Repeat every (beats)'), number('transpose', 'Semitones up or down'), json('notes', 'Notes')],
}

export const TRACK_TYPES = Object.keys(TRACKS)

export const VIDEO_FIELDS: Field[] = [
  seconds('duration', 'Duration'), number('fps', 'Frames per second'), text('size', 'Size (width x height)'),
  choice('device', 'Device', DEVICES), field('locales', 'Languages', 'list'), localized('font', 'Font'),
]
export const FORMAT_FIELDS = [text('size', 'Size (width x height)'), seconds('duration', 'Duration'), number('fps', 'Frames per second'), choice('device', 'Device', DEVICES)]

const CAMERA: Field[] = [
  seconds('at', 'At'), choice('ease', 'Ease', ['spring', 'smooth', 'out', 'linear', 'cut']), seconds('length', 'Travel time'),
  number('size', 'Screen width'), ...place, number('yaw', 'Yaw'), number('pitch', 'Pitch'), number('roll', 'Roll'), loose('focus', 'Focus zone'),
]

const CONTENT = new Set([
  'text', 'image', 'clip', 'src', 'color', 'colors', 'shader', 'path', 'zone', 'style', 'frame', 'instrument', 'from', 'font', 'notes', 'focus', 'device',
])
const PLACE = new Set(['x', 'y', 'width', 'size', 'align', 'box', 'fit', 'scale', 'dy', 'pivot', 'yaw', 'pitch', 'roll', 'pan'])
const MOVEMENT = new Set(['start', 'end', 'enter', 'exit', 'enterLength', 'motion', 'drift', 'count', 'speed', 'sway', 'beat', 'at', 'ease', 'length', 'fadeIn', 'fadeOut', 'loop', 'tempo'])

/** The fields in the order in which people look for them. */
export function grouped(fields: Field[]): { label: string; fields: Field[] }[] {
  const groups = [
    { label: 'Content', fields: fields.filter((it) => CONTENT.has(it.name)) },
    { label: 'Position', fields: fields.filter((it) => PLACE.has(it.name)) },
    { label: 'Time and animation', fields: fields.filter((it) => MOVEMENT.has(it.name)) },
    { label: 'Advanced', fields: fields.filter((it) => !CONTENT.has(it.name) && !PLACE.has(it.name) && !MOVEMENT.has(it.name)) },
  ]
  return groups.filter((it) => it.fields.length)
}

/** The fields of the table plus, as JSON, every other one the element has. */
export function fieldsOf(kind: 'track' | 'item' | 'key', type: string, node: Obj): Field[] {
  const known = kind === 'key' ? CAMERA : ((kind === 'track' ? TRACKS : ITEMS)[type] ?? [])
  const hidden = new Set(['id', 'type', 'items', 'camera', ...known.map((it) => it.name)])
  return [...known, ...Object.keys(node).filter((name) => !hidden.has(name)).map((name) => json(name, name))]
}

/** What `set` receives for what was typed. null takes the field away. Throws on broken JSON. */
export function typed(kind: Kind, input: string): Json {
  if (input === '') return null
  switch (kind) {
    case 'number':
    case 'seconds': {
      const value = Number(input)
      if (!Number.isFinite(value)) throw new Error(`"${input}" is not a number`)
      return value
    }
    case 'yesno':
      return input === 'yes'
    case 'list':
      return input.split(/[\s,]+/).filter(Boolean)
    case 'colours':
    case 'json':
      try {
        return JSON.parse(input)
      } catch {
        throw new Error('Not valid JSON')
      }
    case 'loose':
      try {
        const value = JSON.parse(input)
        return typeof value === 'number' || Array.isArray(value) ? value : input
      } catch {
        return input
      }
    default:
      return input
  }
}

/** How a value of the file is shown in its input. */
export function shown(kind: Kind, value: Json | undefined): string {
  if (value === undefined || value === null) return ''
  if (kind === 'yesno') return value ? 'yes' : 'no'
  if (kind === 'list' && Array.isArray(value)) return value.join(', ')
  return typeof value === 'object' ? JSON.stringify(value) : String(value)
}

/** A text per language with one of them changed. An empty one is left out. */
export function withLocale(value: Obj, locale: string, input: string): Json {
  const all = { ...value, [locale]: input }
  if (input === '') delete all[locale]
  return Object.keys(all).length ? all : null
}
