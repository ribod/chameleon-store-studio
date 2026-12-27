/** Times, pixels and what dragging on the timeline may do. */
export const round = (seconds: number) => Math.round(seconds * 1000) / 1000
export const clamp = (value: number, min: number, max: number) => Math.min(Math.max(value, min), Math.max(min, max))
/** A length for a style: Preact does not add the unit. */
export const px = (pixels: number) => `${pixels}px`
export const toPixels = (seconds: number, perSecond: number) => seconds * perSecond
export const toSeconds = (pixels: number, perSecond: number) => pixels / perSecond

/** The closest of [points] within [tolerance] of [time], or [time] itself. */
export function snap(time: number, points: number[], tolerance: number): number {
  let best = time
  let distance = tolerance
  for (const point of points) {
    const away = Math.abs(point - time)
    if (away <= distance) {
      best = point
      distance = away
    }
  }
  return best
}

export type Mode = 'move' | 'start' | 'end'
export interface Limits {
  duration: number
  /** The shortest an element can be: one frame. */
  min: number
  points: number[]
  tolerance: number
}

export function drag(mode: Mode, item: { start: number; end: number }, delta: number, limits: Limits) {
  const { duration, min, points, tolerance } = limits
  let { start, end } = item
  if (mode === 'start') {
    start = clamp(snap(start + delta, points, tolerance), 0, end - min)
  } else if (mode === 'end') {
    end = clamp(snap(end + delta, points, tolerance), start + min, duration)
  } else {
    const length = end - start
    const moved = start + delta
    // Either edge may snap; the one that has to travel less wins
    const shifts = [moved, moved + length]
      .map((edge) => [snap(edge, points, tolerance) - edge, edge])
      .filter(([shift, edge]) => shift !== 0 || points.includes(edge))
      .map(([shift]) => shift)
      .sort((a, b) => Math.abs(a) - Math.abs(b))
    start = clamp(moved + (shifts[0] ?? 0), 0, duration - length)
    end = start + length
  }
  return { start: round(start), end: round(end) }
}

export const dragKey = (at: number, delta: number, { duration, points, tolerance }: Limits) =>
  round(clamp(snap(at + delta, points, tolerance), 0, duration))

/** [frames] after [seconds], on the frame grid so that steps do not drift. */
export const stepFrames = (seconds: number, frames: number, fps: number) =>
  round((Math.round(seconds * fps) + frames) / fps)

/** Puts items that overlap on different lines, so every block can be seen and grabbed. */
export function lanes<T extends { id: string; start: number; end: number }>(items: T[]) {
  const ends: number[] = []
  const lane = new Map<string, number>()
  for (const item of [...items].sort((a, b) => a.start - b.start)) {
    let free = ends.findIndex((end) => end <= item.start + 1e-6)
    if (free < 0) free = ends.length
    ends[free] = item.end
    lane.set(item.id, free)
  }
  return { lane, count: Math.max(1, ends.length) }
}
