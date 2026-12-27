import type { Obj } from '../types'
import { useSample } from '../state/thumbnails'

interface Props {
  type: string
  item: Obj
  font?: string
  seconds: number
  /** Goes and comes back, for what never ends. */
  swing?: boolean
}

const FRAMES = 24

/** How an element really looks. It moves while the pointer or the keyboard is on its card. */
export function Sample({ type, item, font, seconds, swing }: Props) {
  const url = useSample(type, item, FRAMES, seconds, font)
  return (
    <span class={swing ? 'sample swing' : 'sample'}
      style={{ backgroundImage: url && `url(${url})`, backgroundSize: `${FRAMES * 100}% 100%`, animationDuration: `${seconds}s`, animationTimingFunction: `steps(${FRAMES - 1})` }} />
  )
}
