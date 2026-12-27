import { describe, expect, it } from 'vitest'
import type { Video } from '../types'
import { fieldsOf, TRACK_TYPES, shown, typed, withLocale } from './fields'
import { History } from './history'
import { drag, dragKey, lanes, snap, stepFrames, toPixels, toSeconds, type Limits } from './time'
import { changedFiles, find, isSoundTrack, origins, parseIds, problems, read, rehearsal, soundSignature, toggleId, written } from './video'
import { TRACK_ICONS } from '../ui/Icon'

const limits: Limits = { duration: 10, min: 0.1, points: [0, 5, 10], tolerance: 0.2 }

describe('a video', () => {
  it('can have a track without items', () => {
    const video = read('{"id":"a","tracks":[{"id":"said","type":"subtitles"},{"id":"v","type":"audio","items":[{"id":"hi","start":0,"end":1}]}]}')
    expect(find(video, 'hi')?.track.id).toBe('v')
  })
})

describe('the rehearsal', () => {
  const video = read(`{"id":"a","duration":4,"tracks":[
    {"id":"t","type":"text","items":[{"id":"x","start":0,"end":2},{"id":"y","start":3,"end":4}]},
    {"id":"n","type":"notes","items":[{"id":"z","start":2.4,"end":2.6}]}]}`)

  it('has the entrance, the middle and the end of what is seen, once', () => {
    const seconds = rehearsal(video, 0)
    expect(seconds).toEqual(expect.arrayContaining([0.6, 1, 1.9, 3.5, 3.9]))
    expect(new Set(seconds).size).toBe(seconds.length)
    expect(seconds.some((it) => it > 2 && it < 3)).toBe(false)
    expect(seconds.every((it) => it >= 0 && it < 4)).toBe(true)
  })

  it('begins with what comes next', () => expect(rehearsal(video, 2.5)[0]).toBeGreaterThan(3))
})

describe('time', () => {
  it('turns seconds into pixels and back', () => {
    expect(toPixels(2, 60)).toBe(120)
    expect(toSeconds(toPixels(1.234, 37), 37)).toBeCloseTo(1.234)
  })
  it('snaps to the closest point within the tolerance only', () => {
    expect(snap(4.9, [5, 4.85], 0.2)).toBe(4.85)
    expect(snap(4.5, [5], 0.2)).toBe(4.5)
  })
  it('moves keeping the length, snapping either edge, inside the video', () => {
    const item = { start: 1, end: 3 }
    expect(drag('move', item, 1.9, limits)).toEqual({ start: 3, end: 5 })
    expect(drag('move', item, 4.1, limits)).toEqual({ start: 5, end: 7 })
    expect(drag('move', item, -4, limits)).toEqual({ start: 0, end: 2 })
    expect(drag('move', item, 40, limits)).toEqual({ start: 8, end: 10 })
  })
  it('does not snap without tolerance', () => {
    expect(drag('move', { start: 1, end: 3 }, 1.9, { ...limits, tolerance: -1 })).toEqual({ start: 2.9, end: 4.9 })
  })
  it('trims without crossing the other edge or leaving the video', () => {
    const item = { start: 1, end: 3 }
    expect(drag('start', item, 9, limits)).toEqual({ start: 2.9, end: 3 })
    expect(drag('start', item, -9, limits)).toEqual({ start: 0, end: 3 })
    expect(drag('end', item, -9, limits)).toEqual({ start: 1, end: 1.1 })
    expect(drag('end', item, 99, limits)).toEqual({ start: 1, end: 10 })
    expect(dragKey(1, 3.9, limits)).toBe(5)
  })
  it('steps frames without drifting', () => {
    let second = 2
    for (let i = 0; i < 60; i++) second = stepFrames(second, 1, 60)
    expect(second).toBe(3)
  })
  it('gives overlapping items their own lines', () => {
    const { lane, count } = lanes([{ id: 'a', start: 0, end: 2 }, { id: 'b', start: 1, end: 3 }, { id: 'c', start: 2, end: 4 }])
    expect([count, lane.get('a'), lane.get('b'), lane.get('c')]).toEqual([2, 0, 1, 0])
  })
})

describe('fields', () => {
  it('sends what was typed with its type, and null to take a field away', () => {
    expect(typed('number', '1.5')).toBe(1.5)
    expect(typed('seconds', '')).toBeNull()
    expect(typed('yesno', 'no')).toBe(false)
    expect(typed('loose', 'notice')).toBe('notice')
    expect(typed('loose', '2')).toBe(2)
    expect(typed('loose', '[0,0,1,1]')).toEqual([0, 0, 1, 1])
    expect(() => typed('number', 'x')).toThrow()
    expect(() => typed('json', '{')).toThrow()
    expect(typed('list', 'en-US, es-MX')).toEqual(['en-US', 'es-MX'])
    expect(shown('list', ['en-US', 'es-MX'])).toBe('en-US, es-MX')
  })
  it('changes one language and drops an empty one', () => {
    expect(withLocale({ es: 'Hola', en: 'Hi' }, 'es', 'Adiós')).toEqual({ es: 'Adiós', en: 'Hi' })
    expect(withLocale({ es: 'Hola' }, 'es', '')).toBeNull()
  })
  it('hides no field that is not in the table', () => {
    const names = fieldsOf('item', 'text', { id: 'a', text: 'x', sparkle: 1 }).filter((it) => it.name === 'sparkle')
    expect(names).toEqual([{ name: 'sparkle', label: 'sparkle', kind: 'json' }])
  })
})

describe('video', () => {
  const raw: Video = {
    id: 'v', size: '2x2', duration: 5, locales: ['en'],
    tracks: [{ id: 't', type: 'text', items: [{ id: 'a', start: 0, end: 1, text: '@string/x', y: 0.5 }] }],
    formats: { wide: { changes: { a: { y: 0.2, text: null } } } },
  }
  it('puts the changes of the format on what is written', () => {
    expect(written(raw, 'a', 'wide')).toEqual({ id: 'a', start: 0, end: 1, y: 0.2 })
    expect(written(raw, 'a', '').text).toBe('@string/x')
  })
  it('knows which values come from the app', () => {
    expect(origins('@string/x')).toEqual(['@string/x'])
    expect(origins({ resource: '@plurals/days', count: 3 })).toEqual(['@plurals/days'])
    expect(origins({ es: ':app#Res.string.a', en: 'Hi' })).toEqual([':app#Res.string.a'])
    expect(origins('mail@string.com')).toEqual([])
  })
  it('finds the element of each problem', () => {
    const [first, second] = problems('error: wide/a: it ends after the video\nwarning: clips/x.video.json: b: no', raw)
    expect(first).toMatchObject({ error: true, id: 'a', format: 'wide' })
    expect(second.id).toBeUndefined()
  })
  it('detects changed or removed files on disk', () => {
    const before = { 'clips/a.mov': '10-1', 'assets/logo.png': '20-1', 'assets/inter.ttf': '30-1' }
    expect(changedFiles(before, { ...before })).toEqual([])
    expect(changedFiles(before, { 'clips/a.mov': '12-2', 'assets/logo.png': '20-1' })).toEqual([
      'clips/a.mov',
      'assets/inter.ttf',
    ])
  })
  it('changes sound signature only when sound tracks, locale, format, duration or audio files change', () => {
    const base = {
      format: '',
      files: { 'assets/music.m4a': '100-1', 'assets/logo.png': '50-1' },
      video: {
        id: 'v', size: '2x2', duration: 10, locales: ['en'],
        tracks: [
          { id: 't', type: 'text', items: [{ id: 'a', start: 0, end: 1, text: 'Hi' }] },
          { id: 'm', type: 'audio', items: [{ id: 'b', start: 0, end: 5, src: 'assets/music.m4a' }] },
          { id: 'n', type: 'notes', tempo: 120, items: [{ id: 'c', start: 0, end: 4, notes: ['0 C4 1 0.8'] }] },
        ],
      } as Video,
    }
    const sig = soundSignature(base, 'en')
    const visualEdit = {
      ...base,
      files: { ...base.files, 'assets/logo.png': '60-2' },
      video: {
        ...base.video,
        tracks: [
          { id: 't', type: 'text', items: [{ id: 'a', start: 0, end: 1, text: 'Changed' }] },
          ...base.video.tracks.slice(1),
        ],
      },
    }
    expect(soundSignature(visualEdit, 'en')).toBe(sig)
    expect(soundSignature(base, 'es')).not.toBe(sig)
    expect(soundSignature({ ...base, format: 'wide' }, 'en')).not.toBe(sig)
    expect(soundSignature({ ...base, files: { ...base.files, 'assets/music.m4a': '101-2' } }, 'en')).not.toBe(sig)
    const notesEdit = {
      ...base,
      video: {
        ...base.video,
        tracks: base.video.tracks.map((tr) => (tr.id === 'n' ? { ...tr, tempo: 140 } : tr)),
      },
    }
    expect(soundSignature(notesEdit, 'en')).not.toBe(sig)
  })
  it('reads and toggles stored muted track ids safely', () => {
    expect([...parseIds(null)]).toEqual([])
    expect([...parseIds('not json')]).toEqual([])
    expect([...parseIds('{"a":1}')]).toEqual([])
    expect([...parseIds('["music", 1, "tune", "music"]')]).toEqual(['music', 'tune'])
    const added = toggleId(new Set(), 'music')
    expect([...added]).toEqual(['music'])
    expect([...toggleId(added, 'music')]).toEqual([])
  })
  it('knows which tracks sound and gives every track type an icon', () => {
    expect(TRACK_TYPES.filter(isSoundTrack).sort()).toEqual(['audio', 'notes'])
    expect(Object.keys(TRACK_ICONS).sort()).toEqual([...TRACK_TYPES].sort())
  })
})

describe('history', () => {
  it('goes back and forth, and a new change forgets the way forward', () => {
    const history = new History()
    history.push({ text: 'one', hash: '2' })
    history.done('undo', { text: 'two', hash: '1' })
    expect([history.undo, history.redo]).toEqual([[], [{ text: 'two', hash: '1' }]])
    history.done('redo', { text: 'one', hash: '2' })
    expect(history.undo).toEqual([{ text: 'one', hash: '2' }])
    history.done('undo', { text: 'two', hash: '1' })
    history.push({ text: 'one', hash: '3' })
    expect(history.redo).toEqual([])
  })
})
