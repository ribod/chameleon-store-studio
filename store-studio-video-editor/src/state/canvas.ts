import { api, videoId } from '../api'
import { changedFiles, PREVIEW_FPS, previewStep, rehearsal, soundSignature } from '../logic/video'
import type { Doc, Item, Json, Video } from '../types'
import { clock } from './clock'
import { file, Sound } from './sound'

/** `window.chameleonPlayer`, the Compose canvas. */
interface Player {
  mount(element: string): void
  load(text: string, locale: string): string
  addVideo(path: string, text: string): string
  seek(second: number): void
  prepare(second: number): void
  zones(second: number): string
  needs(second: number): string
  addImage(path: string, data: Int8Array): void
  addFont(path: string, data: Int8Array): void
  addShape(path: string, aspect: number): void
  addChanges(path: string, width: number, steps: string): void
  addFrame(path: string, width: number, step: number, second: number, data: Int8Array): void
  hasRoom(): boolean
  forget(path: string): void
}

const AHEAD = 4 // seconds of screen loaded before they are needed
const AT_ONCE = 8 // requests
const WHILE_PLAYING = 3 // each picture that arrives takes some time from the ones being drawn
const PATIENCE = 2500 // ms: a long recording takes a while to be cut into pictures

const bytes = async (response: Promise<Response>) => new Int8Array(await (await response).arrayBuffer())

const ready = new Promise<Player>((done) => {
  const now = () => done((window as unknown as { chameleonPlayer: Player }).chameleonPlayer)
  if ('chameleonPlayer' in window) now()
  else addEventListener('chameleon-player', now, { once: true })
})

export const sound = new Sound()
let player: Player | undefined
let mounted = false
let report = (_: string) => {}
const waiting = new Set<string>()
const sent = new Set<string>()
let knownFiles: Record<string, string> = {}
let generation = 0
let seenStep = -1
let readyStep = -1
let lastSound = ''

/** What is known of each clip, by `path` its shape and by `path|width` where its picture changes. */
const facts = new Map<string, boolean>()

function learn(name: string, url: string, use: (text: string) => void) {
  if (facts.has(name)) return facts.get(name)!
  facts.set(name, false)
  const gen = generation
  const known = () => {
    if (gen !== generation || facts.get(name)) return
    facts.set(name, true)
    if (player) loadFrames(player)
  }
  setTimeout(known, PATIENCE)
  api(url).then((it) => it.text()).then((text) => gen === generation && use(text), () => {}).finally(known)
  return false
}

/**
 * Asks for the pictures on screen and those of the next seconds. The canvas says which ones are not
 * there yet; most seconds of an app show the same picture as the one before.
 */
function loadFrames(canvas: Player) {
  const gen = generation
  const now = previewStep(clock.second)
  const last = previewStep(Math.min(clock.second + AHEAD, Math.max(0, clock.duration - 1 / PREVIEW_FPS)))
  if (now < seenStep || now > readyStep) readyStep = now
  seenStep = now
  /** Whether everything of [step] is here. */
  const ask = (step: number) => {
    const second = step / PREVIEW_FPS
    const missing = canvas.needs(second).split('\n').filter(Boolean)
    for (const name of missing) {
      const [number, width, ...rest] = name.split('|').reverse()
      const path = rest.reverse().join('|')
      const clip = encodeURIComponent(path)
      if (!learn(path, `shape?path=${clip}`, (it) => canvas.addShape(path, Number(it)))) continue
      const settled = learn(`${path}|${width}`, `changes?path=${clip}&width=${width}`, (it) => canvas.addChanges(path, Number(width), it))
      // Until it is known what repeats, only what is on screen is worth loading
      if ((!settled && step !== now) || waiting.has(name)) continue
      waiting.add(name)
      bytes(api(`frame?path=${clip}&width=${width}&step=${number}`))
        .then((data) => gen === generation && canvas.addFrame(path, Number(width), Number(number), second, data))
        .catch((e) => step === now && report(e.message))
        .finally(() => {
          if (gen !== generation) return
          waiting.delete(name)
          loadFrames(canvas)
        })
    }
    return !missing.length
  }
  ask(now)
  let whole = true
  const most = clock.playing && readyStep > now + PREVIEW_FPS ? WHILE_PLAYING : AT_ONCE
  for (let step = readyStep; step <= last && waiting.size < most && canvas.hasRoom(); step++) {
    whole = ask(step) && whole
    if (whole) readyStep = step + 1
  }
}

let preparing = 0
let prepared = ''

/** Draws once, unseen and while nothing plays, the moments that would stop the video the first time. */
async function prepare(canvas: Player, video: Video) {
  const turn = ++preparing
  for (const second of rehearsal(video, clock.second)) {
    do await new Promise((done) => setTimeout(done, 20))
    while (clock.playing && turn === preparing)
    if (turn !== preparing) return
    canvas.prepare(second)
    await new Promise(requestAnimationFrame)
  }
  canvas.prepare(-1)
}

/** Up to which second everything is loaded, from the one on screen. */
export const readyUntil = () => readyStep / PREVIEW_FPS

clock.listen(() => {
  if (!player || !mounted) return
  if (clock.playing) player.prepare(-1)
  player.seek(clock.second)
  const step = previewStep(clock.second)
  if (step !== seenStep) loadFrames(player)
  sound.follow(clock.second, clock.playing, clock.jumps, () => report('Click the page to allow sound'))
})

/** The named parts of the apps on screen, as the canvas tells them. */
export const zonesNow = () => (player && mounted ? player.zones(clock.second) : '')

/** Pictures and fonts are few, so they are loaded whole; every language is ready to compare. */
async function loadFiles(canvas: Player, videos: Video[]) {
  const all = (value: Json | undefined): string[] =>
    value === undefined || value === null ? [] : typeof value === 'object' ? Object.values(value).map(String) : [String(value)]
  const items: Item[] = videos.flatMap((it) => it.tracks ?? []).flatMap((track) => track.items ?? [])
  const gen = generation
  const load = (paths: string[], add: (path: string, data: Int8Array) => void) =>
    [...new Set(paths)].filter((it) => !sent.has(it)).map(async (path) => {
      sent.add(path)
      try {
        const data = await bytes(file(path))
        if (gen === generation) add(path, data)
      } catch (e) {
        sent.delete(path)
        throw e
      }
    })
  await Promise.all([
    ...load([...videos.map((it) => it.font), ...items.map((it) => it.font)].flatMap(all), canvas.addFont),
    ...load(items.flatMap((it) => all(it.image)), canvas.addImage),
  ])
}

export async function draw(doc: Doc, locale: string, element: string, say: (text: string) => void) {
  report = say
  player = await ready
  const canvas = player
  const changed = changedFiles(knownFiles, doc.files)
  knownFiles = doc.files
  if (changed.length) {
    generation++
    waiting.clear()
    facts.clear()
    changed.forEach((path) => {
      canvas.forget(path)
      sent.delete(path)
    })
  }
  seenStep = -1
  readyStep = -1
  const broken = Object.entries(doc.inner).map(([path, text]) => canvas.addVideo(path, text)).find(Boolean)
  const problem = broken || canvas.load(doc.resolvedText, locale)
  if (problem) throw new Error(problem)
  clock.duration = doc.video.duration
  clock.fps = doc.video.fps ?? 60
  const inner = Object.values(doc.inner).map((text) => JSON.parse(text) as Video)
  // The notes may take long to make: the picture does not wait for them
  const nextSound = soundSignature(doc, locale)
  if (nextSound !== lastSound) {
    lastSound = nextSound
    sound.load(videoId, locale, doc.format, say).catch((e) => {
      if (lastSound === nextSound) lastSound = ''
      say(e.message)
    })
  }
  await loadFiles(canvas, [doc.video, ...inner])
  if (!mounted) {
    canvas.mount(element)
    mounted = true
    await new Promise((done) => setTimeout(done, 50))
  }
  // The canvas needs one drawing to know the video before it can say which frames it wants
  await new Promise(requestAnimationFrame)
  clock.seek(clock.second)
  if (prepared !== videoId + locale + doc.format) prepare(canvas, doc.video)
  prepared = videoId + locale + doc.format
}
