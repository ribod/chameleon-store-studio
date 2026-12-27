import { api } from '../api'
import { level, type Level } from '../logic/level'

export const file = async (path: string) => api('file?path=' + encodeURIComponent(path))

/** One file of `GET /api/sounds`: audio or written notes. */
interface Heard extends Level {
  name: string
  track: string
  from: number
}

/** What is being heard since [second] of the video, at [at] of the audio clock. */
interface Run {
  jumps: number
  second: number
  at: number
  out: GainNode
  tracks: Map<string, GainNode>
  sources: AudioBufferSourceNode[]
}

const KEPT = 12
const SOFT = 0.015 // seconds: a sound cut at once makes a click
const STEP = 0.02 // seconds between two values of a volume that changes
const LOST = 1 // seconds: the computer slept. Less may only be a browser that tells the time late

/**
 * Everything is given to the audio clock once, when it starts playing. Correcting the position of
 * each sound while it plays, as `<audio>` elements need, is heard as noise.
 * shortcut: whole sounds in memory, 23 MB a minute; stream them if videos get long.
 */
export class Sound {
  muted = false
  /** Tracks that are not heard in the preview. */
  mutedTracks = new Set<string>()
  private context?: AudioContext
  private limiter?: AudioNode
  private asked = 0
  private sounds: { heard: Heard; buffer: AudioBuffer }[] = []
  private buffers = new Map<string, Promise<AudioBuffer>>()
  private latest = 0
  private run?: Run

  async load(video: string, locale: string, format: string, say: (text: string) => void) {
    const turn = ++this.latest
    const context = (this.context ??= new AudioContext({ sampleRate: 48000 }))
    const reply = await (await api(`sounds?${new URLSearchParams({ id: video, locale, format })}`)).json() as
      { sounds: Heard[]; problems: string[] }
    const sounds = await Promise.all(reply.sounds.map(async (heard) => {
      let buffer = this.buffers.get(heard.name)
      if (!buffer) {
        buffer = api('sound?name=' + encodeURIComponent(heard.name))
          .then(async (it) => context.decodeAudioData(await it.arrayBuffer()))
        this.buffers.set(heard.name, buffer)
        buffer.catch(() => this.buffers.delete(heard.name))
      }
      return { heard, buffer: await buffer }
    }))
    if (turn !== this.latest) return
    this.stop()
    this.sounds = sounds
    this.forget(new Set(reply.sounds.map((it) => it.name)))
    if (reply.problems.length) say(reply.problems.join('\n'))
  }

  /** Every change of the notes makes another file: only the latest ones are kept. */
  private forget(used: Set<string>) {
    for (const name of this.buffers.keys()) {
      if (this.buffers.size <= KEPT) break
      if (!used.has(name)) this.buffers.delete(name)
    }
  }

  /** Called with every picture. Only a jump of the video, or a stop, touches what is playing. */
  follow(second: number, playing: boolean, jumps: number, blocked: () => void) {
    const context = this.context
    if (!context || !playing) return this.stop()
    if (context.state !== 'running') {
      // It opens a moment later, or never if the person has not clicked the page
      if (!this.asked) {
        this.asked = window.setTimeout(blocked, 800)
        context.resume().catch(() => {})
      }
      return
    }
    clearTimeout(this.asked)
    this.asked = 0
    const now = this.run && this.run.second + context.currentTime - this.run.at
    if (now === undefined || this.run!.jumps !== jumps || Math.abs(now - second) > LOST) this.start(context, second, jumps)
    this.run!.tracks.forEach((gain, track) => {
      const volume = this.muted || this.mutedTracks.has(track) ? 0 : 1
      if (gain.gain.value !== volume) gain.gain.setTargetAtTime(volume, context.currentTime, SOFT / 3)
    })
  }

  private start(context: AudioContext, second: number, jumps: number) {
    this.stop()
    const at = context.currentTime
    const out = context.createGain()
    out.gain.setValueAtTime(0, at)
    out.gain.linearRampToValueAtTime(1, at + SOFT)
    if (!this.limiter) {
      // The export has one too: loud parts must not break
      this.limiter = new DynamicsCompressorNode(context, { threshold: -1, knee: 0, ratio: 20, attack: 0.002, release: 0.1 })
      this.limiter.connect(context.destination)
    }
    out.connect(this.limiter)
    const tracks = new Map<string, GainNode>()
    const sources = this.sounds.filter(({ heard }) => heard.end > second).map(({ heard, buffer }) => {
      let track = tracks.get(heard.track)
      if (!track) {
        track = context.createGain()
        track.gain.value = this.muted || this.mutedTracks.has(heard.track) ? 0 : 1
        track.connect(out)
        tracks.set(heard.track, track)
      }
      const from = Math.max(second, heard.start)
      const length = heard.end - from
      const steps = Math.max(2, Math.ceil(length / STEP) + 1)
      const levels = Float32Array.from({ length: steps }, (_, i) => level(heard, from + (length * i) / (steps - 1)))
      const volume = context.createGain()
      volume.gain.setValueCurveAtTime(levels, at + from - second, length)
      const source = new AudioBufferSourceNode(context, { buffer })
      source.connect(volume).connect(track)
      source.start(at + from - second, heard.from + from - heard.start, length)
      return source
    })
    this.run = { jumps, second, at, out, tracks, sources }
  }

  private stop() {
    clearTimeout(this.asked)
    this.asked = 0
    if (!this.run || !this.context) return
    const { out, sources } = this.run
    const now = this.context.currentTime
    out.gain.cancelScheduledValues(now)
    out.gain.setTargetAtTime(0, now, SOFT / 3)
    sources.forEach((it) => it.stop(now + SOFT * 2))
    this.run = undefined
  }
}
