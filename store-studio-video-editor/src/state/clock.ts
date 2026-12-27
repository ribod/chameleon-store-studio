import { useEffect, useState } from 'preact/hooks'

/** The second on screen. Outside the component state because it changes sixty times a second. */
class Clock {
  second = 0
  playing = false
  duration = 0
  fps = 60
  /** Changes when the second does not follow from the one before: play, or a click on the timeline. */
  jumps = 0
  private listeners = new Set<() => void>()
  private startedAt = 0
  private startedFrom = 0

  listen(listener: () => void) {
    this.listeners.add(listener)
    return () => void this.listeners.delete(listener)
  }

  private changed() {
    this.listeners.forEach((it) => it())
  }

  seek(second: number) {
    this.second = Math.max(0, Math.min(second, this.duration - 1 / this.fps))
    this.startedFrom = this.second
    this.startedAt = performance.now()
    this.jumps++
    this.changed()
  }

  play(playing = !this.playing) {
    this.playing = playing
    if (playing) {
      this.seek(this.second >= this.duration - 0.1 ? 0 : this.second)
      requestAnimationFrame(this.tick)
    } else this.changed()
  }

  private tick = (now: number) => {
    if (!this.playing) return
    const at = this.startedFrom + Math.max(0, now - this.startedAt) / 1000
    this.second = Math.min(at, this.duration - 1 / this.fps)
    if (at >= this.duration) this.playing = false
    this.changed()
    if (this.playing) requestAnimationFrame(this.tick)
  }
}

export const clock = new Clock()

export function useClock() {
  const [, set] = useState(0)
  useEffect(() => clock.listen(() => set((it) => it + 1)), [])
  return clock
}
