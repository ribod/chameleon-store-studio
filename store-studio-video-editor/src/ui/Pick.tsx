import { BringToFront, Camera, Copy, Pointer, X } from 'lucide-preact'
import { useEffect, useRef, useState } from 'preact/hooks'
import { withHidden } from '../logic/add'
import { focus, mark, zones, type Zone } from '../logic/zones'
import { zonesNow } from '../state/canvas'
import { clock, useClock } from '../state/clock'
import type { Change, Project } from '../state/useProject'
import type { Video } from '../types'
import { Icon } from './Icon'

/** The parts of the app drawn over the canvas, to act on one of them. */
export function Pick({ project, select }: { project: Project; select(id: string): void }) {
  const { second, playing } = useClock()
  const [found, setFound] = useState<Zone[]>([])
  const [chosen, choose] = useState<string>()
  const first = useRef<HTMLButtonElement>(null)

  // The canvas knows a changed video only once it has drawn it, so the zones are asked again for a while
  useEffect(() => {
    const ask = () => setFound(zones(zonesNow()))
    ask()
    const timers = [100, 500, 1500].map((wait) => setTimeout(ask, wait))
    return () => timers.forEach(clearTimeout)
  }, [second, project.doc])

  const zone = found.find((it) => `${it.track}|${it.name}` === chosen)
  useEffect(() => first.current?.focus(), [chosen])

  const act = async (make: (video: Video, zone: Zone, at: number) => { id: string; change: Change }) => {
    const at = clock.second
    let id = ''
    const made = await project.write(({ video, raw }) => {
      const result = make(withHidden(video, raw), zone!, at)
      id = result.id
      return result.change
    })
    if (made) {
      choose(undefined)
      select(id)
    }
  }
  return (
    <>
      <svg class="zones" viewBox="0 0 1 1" preserveAspectRatio="none" role="group" aria-label="Parts of the app">
        {!playing && found.map((it) => {
          const key = `${it.track}|${it.name}`
          return (
            <polygon key={key} points={it.corners.join(' ')} tabindex={0} role="button" aria-label={`${it.name} on ${it.track}`}
              aria-pressed={key === chosen} onClick={() => choose(key)}
              onKeyDown={(e) => {
                if (e.key !== 'Enter' && e.key !== ' ') return
                e.preventDefault()
                choose(key)
              }}>
              <title>{it.name}</title>
            </polygon>
          )
        })}
      </svg>
      {zone && !playing ? (
        <div class="menu" role="group" aria-label={`Actions for ${zone.name}`}
          onKeyDown={(e) => e.key === 'Escape' && choose(undefined)}>
          <div class="row menu-head">
            <b>{zone.name}</b>
            <button type="button" class="icon-btn" aria-label="Close" title="Close (Esc)" onClick={() => choose(undefined)}>
              <Icon as={X} />
            </button>
          </div>
          <button type="button" ref={first} onClick={() => act(focus)}><Icon as={Camera} />Focus the camera here</button>
          <button type="button" onClick={() => act((video, it, at) => mark(video, 'lift', it, at))}><Icon as={BringToFront} />Lift it</button>
          <button type="button" onClick={() => act((video, it, at) => mark(video, 'tap', it, at))}><Icon as={Pointer} />Show a tap</button>
          <button type="button" onClick={() => navigator.clipboard.writeText(zone.name).then(
            () => project.say(`Copied ${zone.name}`), (e) => project.say(e.message))}><Icon as={Copy} />Copy the name</button>
        </div>
      ) : (
        <p class="menu" role="status">{playing ? 'Pause to choose a part of the app.' : found.length ? 'Choose a part of the app.' : 'No named parts of the app at this second.'}</p>
      )}
    </>
  )
}
