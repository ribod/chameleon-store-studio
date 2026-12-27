import { useEffect, useState } from 'preact/hooks'
import type { Piece } from '../logic/pieces'

/** What is being dragged from a library. While it is over the page, browsers do not say what it is. */
let held: Piece | undefined
const listeners = new Set<() => void>()

export function hold(piece?: Piece) {
  held = piece
  // Browsers give up a drag when the page changes while it starts
  setTimeout(() => listeners.forEach((it) => it()))
}

/** What is held right now, which may not be drawn yet. */
export const holding = () => held

export function useHeld() {
  const [, redraw] = useState(0)
  useEffect(() => {
    const listener = () => redraw((it) => it + 1)
    listeners.add(listener)
    return () => { listeners.delete(listener) }
  }, [])
  return held
}
