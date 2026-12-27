import { useEffect, useRef, useState } from 'preact/hooks'
import type { RefObject } from 'preact'
import { shows, type PhaseId } from '../logic/phases'
import { readyUntil } from '../state/canvas'
import { clock, useClock } from '../state/clock'
import type { Video } from '../types'

interface Props {
  video: Video
  phase: PhaseId
  /** The timeline below: the part of it on screen is marked. */
  scroll: RefObject<HTMLDivElement | null>
  label: number
  zoom: number
}

const LINE = 4

/** The whole video at a glance: every track, what is ready to play and where the timeline is. */
export function Overview({ video, phase, scroll, label, zoom }: Props) {
  const [seen, setSeen] = useState({ from: 0, to: 1 })
  const [ready, setReady] = useState(0)
  const box = useRef<HTMLDivElement>(null)
  const part = (seconds: number) => `${(Math.max(0, Math.min(1, seconds / video.duration)) * 100).toFixed(3)}%`

  useEffect(() => {
    const view = scroll.current!
    const measure = () => setSeen({ from: view.scrollLeft / zoom, to: (view.scrollLeft + view.clientWidth - label) / zoom })
    measure()
    view.addEventListener('scroll', measure)
    const observer = new ResizeObserver(measure)
    observer.observe(view)
    return () => { view.removeEventListener('scroll', measure); observer.disconnect() }
  }, [zoom, video.duration])
  useEffect(() => {
    const timer = setInterval(() => setReady(readyUntil()), 250)
    return () => clearInterval(timer)
  }, [])

  const go = (e: PointerEvent) => {
    if (e.buttons !== 1) return
    const place = box.current!.getBoundingClientRect()
    box.current!.setPointerCapture(e.pointerId)
    const at = Math.max(0, Math.min(1, (e.clientX - place.left) / place.width)) * video.duration
    clock.play(false)
    clock.seek(at)
    scroll.current!.scrollLeft = at * zoom - (scroll.current!.clientWidth - label) / 2
  }
  // The transport has the same slider for the keyboard and screen readers
  return (
    <div class="overview" ref={box} aria-hidden="true" title="The whole video" onPointerDown={go} onPointerMove={go}>
      <div class="ready" style={{ width: part(ready) }} />
      <div class="overview-tracks" style={{ height: `${video.tracks.length * LINE}px` }}>
        {[...video.tracks].reverse().flatMap((track, line) => track.items.map((it) => (
          <i key={it.id} class={shows(phase, track.type) ? 'here' : ''}
            style={{ left: part(it.start), width: part(it.end - it.start), top: `${line * LINE}px` }} />
        )))}
      </div>
      <div class="window" style={{ left: part(seen.from), width: part(Math.min(seen.to, video.duration) - seen.from) }} />
      <Now duration={video.duration} />
    </div>
  )
}

function Now({ duration }: { duration: number }) {
  const { second } = useClock()
  return <div class="now" style={{ left: `${(second / duration) * 100}%` }} />
}
