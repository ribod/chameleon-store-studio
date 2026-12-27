import { useState } from 'preact/hooks'
import { parseIds } from '../logic/video'

/** A preference of the screen, kept by the browser. Nothing of the project is kept here. */
export function useStored(name: string, initial: number) {
  const key = `chameleon.${name}`
  const [value, setValue] = useState(() => Number(localStorage.getItem(key)) || initial)
  const set = (next: number | ((it: number) => number)) =>
    setValue((it) => {
      const result = typeof next === 'function' ? next(it) : next
      localStorage.setItem(key, String(result))
      return result
    })
  return [value, set] as const
}

/** A set of ids kept in the browser, such as tracks muted in the preview. */
export function useStoredSet(name: string) {
  const key = `chameleon.${name}`
  const [value, setValue] = useState(() => parseIds(localStorage.getItem(key)))
  const set = (next: Set<string>) => {
    if (next.size) localStorage.setItem(key, JSON.stringify([...next]))
    else localStorage.removeItem(key)
    setValue(next)
  }
  return [value, set] as const
}
