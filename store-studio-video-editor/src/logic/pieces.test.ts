import { MELODIES } from './melodies'
import { readNotes } from './notes'
import { volumeOf, withVolume } from './volume'
import { describe, expect, it } from 'vitest'
import type { Video } from '../types'
import { clipFile, readAssets, readPlatforms, readResources, recordings } from './files'
import { grouped, fieldsOf } from './fields'
import { phaseFor } from './phases'
import { place, type Piece } from './pieces'

const video = (tracks: Video['tracks'], more: Partial<Video> = {}): Video => ({
  id: 'v', size: '1080x1920', duration: 10, locales: ['en-US', 'es-MX'], tracks, ...more,
})
const back = { id: 'back', type: 'media', items: [{ id: 'sky', start: 0, end: 10 }] }
const words = { id: 'words', type: 'text', items: [{ id: 'hi', start: 0, end: 4 }] }
const title: Piece = { label: 'Title', tracks: ['text', 'subtitles'], item: { text: 'Hello' } }
const put = (it: Video, piece: Piece, second: number, where: string) => place(it, it, piece, second, where)

describe('place', () => {
  it('adds to the track it falls on', () => {
    expect(put(video([back, words]), title, 5, 'words')).toEqual({
      id: 'words-1', change: { name: 'add', args: { track: 'words', item: { id: 'words-1', start: 5, end: 8, text: 'Hello' } } },
    })
  })

  it('makes a track, in its layer, where none takes it', () => {
    const tap: Piece = { label: 'Colour', tracks: ['media'], item: { color: '#000000' }, length: Infinity, alone: true }
    const { change } = put(video([back, words]), tap, 2, 'back')
    expect(change).toEqual({
      name: 'add-track',
      args: { id: 'media', type: 'media', position: 1, values: { items: [{ id: 'media-1', start: 2, end: 10, color: '#000000' }] } },
    })
  })

  it('at the playhead uses a track with room, and another one when there is none', () => {
    expect(put(video([back, words]), title, 5, 'any').change.name).toBe('add')
    expect(put(video([back, words]), title, 1, 'any').change.name).toBe('add-track')
  })

  it('never goes past the end and is never too short to grab', () => {
    const items = (second: number) => (put(video([words]), title, second, 'words').change.args as { item: object }).item
    expect(items(9.5)).toMatchObject({ start: 9, end: 10 })
    expect(items(99)).toMatchObject({ start: 9, end: 10 })
  })

  it('brings the recording with it in the same change', () => {
    const clip: Piece = { label: 'plan', tracks: ['device', 'media'], item: { clip: 'plan' }, clip: { name: 'plan', src: 'clips/plan-{locale}.mov' } }
    const { change } = put(video([back]), clip, 0, 'new')
    expect(change).toMatchObject({
      name: 'set-video',
      args: { values: { clips: { plan: { src: 'clips/plan-{locale}.mov' } }, tracks: [back, { id: 'device', type: 'device', items: [{ clip: 'plan' }] }] } },
    })
    const known = video([back], { clips: { plan: { src: 'clips/plan-{locale}.mov' } } })
    expect(put(known, clip, 0, 'new').change.name).toBe('add-track')
  })

  it('needs a screen to show a tap', () => {
    expect(() => put(video([back]), { label: 'Tap', tracks: ['tap'], item: {} }, 0, 'any')).toThrow('device')
  })
})

describe('files', () => {
  it('reads what assets says', () => {
    expect(readAssets('video  a.video.json  1080x1920  16 s  en-US, es-MX\nsound  assets/a.m4a  2.5 s\nNothing')).toMatchObject([
      { type: 'video', size: '1080x1920', seconds: 16 }, { type: 'sound', path: 'assets/a.m4a', seconds: 2.5, size: undefined },
    ])
  })

  it('shows the recordings of a screen as one clip', () => {
    const lines = ['plan-phone-en-US', 'plan-phone-es-MX', 'plan-watch-square-en-US', 'plan-watch-en-US', 'cards-en-US', 'mine']
    const found = recordings(readAssets(lines.map((it) => `clip  clips/${it}.mov  1x1  1 s`).join('\n')), ['en-US', 'es-MX'])
    expect(found.map((it) => [it.name, it.src, it.files.length])).toEqual([
      ['plan', 'clips/plan-{device}-{locale}.mov', 4], ['cards', 'clips/cards-{locale}.mov', 1], ['mine', 'clips/mine.mov', 1],
    ])
  })

  it('knows the file of a clip in a language and device', () => {
    const it = video([], { device: 'tablet', clips: { app: { src: 'clips/plan-{device}-{locale}.mov' } } })
    expect(clipFile(it, 'app', 'es-MX')).toBe('clips/plan-tablet-es-MX.mov')
    expect(clipFile(it, 'none', 'es-MX')).toBeUndefined()
  })

  it('writes the module of a resource only when two have it', () => {
    const answer = ':a#@string/title  One\n:b#@string/title  Two\n:a#Res.string.hello  Hi  there\\nyou\n… and 3 more'
    expect(readResources(answer).map((it) => [it.ref, it.name, it.value])).toEqual([
      [':a#@string/title', 'title', 'One'], [':b#@string/title', 'title', 'Two'], ['Res.string.hello', 'hello', 'Hi  there\nyou'],
    ])
  })
})

it('stays in the phase that already shows a track, or goes to the one that does', () => {
  expect(phaseFor('audio', 'media')).toBe('media')
  expect(phaseFor('text', 'media')).toBe('text')
  expect(phaseFor('tap', 'deliver')).toBe('edit')
})

it('leaves no field out of the groups', () => {
  for (const type of ['media', 'device', 'text', 'notes', 'audio']) {
    const fields = fieldsOf('item', type, { id: 'a', other: 1 })
    expect(grouped(fields).flatMap((it) => it.fields)).toHaveLength(fields.length)
  }
})

describe('sound', () => {
  it('changes a whole track at once and keeps the difference between its sounds', () => {
    const raw = { id: 'v', size: '1x1', duration: 9, tracks: [
      { id: 'music', type: 'audio', items: [{ id: 'a', start: 0, end: 1, volume: 0.8 }, { id: 'b', start: 1, end: 2, volume: 0.4 }] },
      { id: 'tune', type: 'notes', items: [] },
    ] } as unknown as Video
    expect(volumeOf(raw.tracks[0])).toBe(0.8)
    const change = withVolume(raw, 'music', 0.4)!
    expect(change.name).toBe('set-video')
    expect((change.args as any).values.tracks[0].items.map((it: any) => it.volume)).toEqual([0.4, 0.2])
    expect((change.args as any).values.tracks[1]).toBe(raw.tracks[1])
    expect(withVolume(raw, 'tune', 0.5)).toEqual({ name: 'set', args: { id: 'tune', values: { volume: 0.5 } } })
  })
  it('has melodies that can be read, inside their loop or their length', () => {
    for (const { label, instrument, length, item } of MELODIES) {
      const notes = readNotes(item.notes, instrument === 'drums')
      expect(notes.length, label).toBe(item.notes.length)
      const beats = (item.loop as number | undefined) ?? length * 2
      notes.forEach((it) => expect(it.beat + it.length, label).toBeLessThanOrEqual(beats))
    }
  })
})

it('reads what each place asks for', () => {
  expect(readPlatforms('youtube: YouTube, 1920x1080 or 2560x1440, 1 to 43200 s, up to 60 fps, https://a.b/c\nipad: the App Store (iPad), 1200x1600, 15 to 30 s, https://d')).toEqual([
    { id: 'youtube', name: 'YouTube', about: ['1920 × 1080 or 2560 × 1440', '1 s to 12 h', 'up to 60 frames per second'] },
    { id: 'ipad', name: 'App Store (iPad)', about: ['1200 × 1600', '15 s to 30 s'] },
  ])
})
