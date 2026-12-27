import { useEffect, useRef } from 'preact/hooks'
import { clock } from '../state/clock'

interface Actions {
  remove(): void
  nudge(frames: number): void
  duplicate(): void
  step(from: 'undo' | 'redo'): void
  deselect(): void
}

export function useKeys(actions: Actions) {
  const latest = useRef(actions)
  latest.current = actions
  useEffect(() => {
    const pressed = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement
      // Fields keep their own keys, undo included
      if (target.closest('input, textarea, select, dialog')) return
      // The piano roll has its own arrows and Delete
      if (target.closest('.roll') && (e.key.startsWith('Arrow') || e.key === 'Delete' || e.key === 'Backspace')) return
      const { remove, nudge, duplicate, step, deselect } = latest.current
      const arrow = e.key === 'ArrowLeft' ? -1 : e.key === 'ArrowRight' ? 1 : 0
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'z') step(e.shiftKey ? 'redo' : 'undo')
      else if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'd') duplicate()
      else if (e.ctrlKey || e.metaKey) return
      else if (e.code === 'Space') {
        // Other buttons are pressed with Space; the blocks of the timeline select with Enter
        if (target.closest('button:not(.block, .diamond, .mini), a, summary, [role="button"]')) return
        clock.play()
      } else if (arrow && !target.closest('[role="separator"]')) {
        if (e.altKey) nudge(arrow)
        else {
          clock.play(false)
          clock.seek(clock.second + arrow / clock.fps)
        }
      } else if (e.key === 'Delete' || e.key === 'Backspace') remove()
      else if (e.key === 'Escape' && !target.closest('.menu')) deselect()
      else return
      e.preventDefault()
    }
    // Capture, so the canvas cannot swallow them
    addEventListener('keydown', pressed, true)
    return () => removeEventListener('keydown', pressed, true)
  }, [])
}
