import { Play, Square } from 'lucide-preact'
import { useEffect, useState } from 'preact/hooks'
import { api } from '../api'
import { clock } from '../state/clock'
import { Icon } from './Icon'

const audio = new Audio()
let playing = '' // the address of the only one that is heard
const watchers = new Set<() => void>()

function now(address: string) {
  playing = address
  watchers.forEach((it) => it())
}
function stop() {
  audio.pause()
  if (playing) now('')
}
audio.onended = stop

async function play(address: string) {
  clock.play(false)
  audio.pause()
  now(address)
  try {
    const url = URL.createObjectURL(await (await api(address)).blob())
    // Another one was asked for while this one came
    if (playing !== address) return URL.revokeObjectURL(url)
    URL.revokeObjectURL(audio.src)
    audio.src = url
    await audio.play()
  } catch {
    if (playing === address) stop()
  }
}

/** Hears a sound before using it. One at a time, and never over the video. */
export function Listen({ label, address }: { label: string; address: string }) {
  const [, redraw] = useState(0)
  useEffect(() => {
    const watch = () => redraw((it) => it + 1)
    watchers.add(watch)
    const unlisten = clock.listen(() => clock.playing && stop())
    return () => {
      watchers.delete(watch)
      unlisten()
      if (playing === address) stop()
    }
  }, [address])
  const on = playing === address
  return (
    <button type="button" class="icon-btn" aria-label={`${on ? 'Stop' : 'Listen to'} ${label}`} title={on ? 'Stop' : 'Listen'}
      onClick={() => (on ? stop() : play(address))}>
      <Icon as={on ? Square : Play} />
    </button>
  )
}
