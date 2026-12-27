import { describe, expect, it } from 'vitest'
import type { Video } from '../types'
import { duplicate, freeId, newItem, withHidden } from './add'
import { level } from './level'
import { readNotes, withNote } from './notes'
import { focus, mark, zones } from './zones'

const video: Video = {
  id: 'v', size: '2x2', duration: 5, locales: ['en'], clips: { app: {} },
  tracks: [
    { id: 'phone', type: 'device', items: [{ id: 'walk', start: 0, end: 5, clip: 'app' }], camera: [{ id: 'k', at: 1 }] },
    { id: 'words', type: 'text', items: [{ id: 'words-1', start: 0, end: 1, text: 'a' }] },
  ],
}

describe('add', () => {
  it('proposes ids that are not used, by tracks, elements or keys', () => {
    expect([freeId(video, 'text'), freeId(video, 'k'), freeId(video, 'words-1')]).toEqual(['text', 'k-2', 'words-1-2'])
  })
  it('does not give the id of an element the format hides', () => {
    const shown = { ...video, tracks: [{ id: 'words', type: 'text', items: [] }] }
    expect(newItem(withHidden(shown, video), 'words', 0).id).toBe('words-1-2')
  })
  it('puts a new element at the playhead, inside the video', () => {
    expect(newItem(video, 'words', 4.9)).toEqual({ id: 'words-1-2', start: 3, end: 5, text: 'Text' })
  })
  it('duplicates after the element, or in place when there is no room', () => {
    expect(duplicate(video, 'words-1')!.args.item).toMatchObject({ id: 'words-1-copy', start: 1, end: 2 })
    expect(duplicate(video, 'walk')!.args.item).toMatchObject({ start: 0, end: 5 })
    expect(duplicate(video, 'k')!.args).toMatchObject({ list: 'camera', item: { at: 1.5 } })
  })
})

describe('zones', () => {
  const [big, small] = zones('phone|small|0,0 .1,0 .1,.1 0,.1\nphone|big|0,0 1,0 1,1 0,1')
  it('reads them with the small ones last, so they are on top', () => {
    expect([big.name, small.name, small.corners[2]]).toEqual(['big', 'small', [0.1, 0.1]])
  })
  it('changes the key at the playhead or adds one', () => {
    expect(focus(video, small, 1).change).toMatchObject({ name: 'set', args: { id: 'k' } })
    expect(focus(video, small, 2).change).toMatchObject({ name: 'add', args: { item: { at: 2, focus: 'small', size: 1.4 } } })
  })
  it('makes the lift track when there is none', () => {
    expect(mark(video, 'lift', small, 1).change).toMatchObject({ name: 'add-track', args: { id: 'lifts', values: { device: 'phone' } } })
    const tracks = [...video.tracks, { id: 'taps', type: 'tap', items: [] }]
    expect(mark({ ...video, tracks }, 'tap', small, 1).change).toMatchObject({ name: 'add', args: { track: 'taps' } })
  })
})

describe('notes', () => {
  const list = ['0 Bb3 1', 'nonsense', '1 kick 1 0.5']
  it('rewrites one note and keeps the spelling and what it cannot read', () => {
    const [first] = readNotes(list, false)
    expect(first).toEqual({ index: 0, beat: 0, pitch: 58, length: 1, velocity: 0.8 })
    expect(withNote(list, { ...first, beat: 0.125 }, false)).toEqual(['0.125 Bb3 1 0.8', 'nonsense', '1 kick 1 0.5'])
    expect(withNote([], { beat: 0, pitch: 60, length: 1, velocity: 1 }, false)).toEqual(['0 C4 1 1'])
    expect(readNotes(list, true).map((it) => it.pitch)).toEqual([36])
  })
})

describe('level', () => {
  const sound = { start: 0, end: 10, volume: 0.8, fadeIn: 0, fadeOut: 2 }
  it('keeps the volume and fades at the end', () => {
    expect(level(sound, 1)).toBe(0.8)
    expect(level(sound, 9)).toBeCloseTo(0.4)
  })
})
