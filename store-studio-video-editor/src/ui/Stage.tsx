import { Crosshair, Pause, Play, Volume2, VolumeX } from 'lucide-preact'
import { useEffect, useState } from 'preact/hooks'
import { sound } from '../state/canvas'
import { clock, useClock } from '../state/clock'
import type { Project } from '../state/useProject'
import type { Doc } from '../types'
import { Icon } from './Icon'
import { Pick } from './Pick'

interface Props {
  project: Project
  select(id: string): void
  locale: string
  setLocale(value: string): void
  format: string
  setFormat(value: string): void
}

export function Stage({ project, select, locale, setLocale, format, setFormat }: Props) {
  const doc: Doc | undefined = project.doc
  const [picking, setPicking] = useState(false)
  const [muted, setMuted] = useState(false)
  const [width, height] = (doc?.video.size ?? '1080x1920').split('x').map(Number)
  // The canvas only measures itself again when the window changes, not when its box does
  useEffect(() => {
    const observer = new ResizeObserver(() => dispatchEvent(new Event('resize')))
    observer.observe(document.getElementById('canvas')!)
    return () => observer.disconnect()
  }, [])
  return (
    <main>
      <div class="stage" style={{ '--ratio': width / height }}>
        <div class="frame">
          <div role="img" aria-label="Video preview">
            {/* The canvas puts its own elements in here: nothing is rendered inside, and none takes the focus */}
            <div id="canvas" inert />
          </div>
          {picking && doc && <Pick project={project} select={select} />}
        </div>
      </div>
      {format && <p class="only" role="status">Only in {format}: changes and removals apply to this format; new elements are added to every shape.</p>}
      <Transport />
      <div class="controls">
        <label>Language
          <select value={locale} onChange={(e) => setLocale(e.currentTarget.value)}>
            {doc?.video.locales.map((it) => <option key={it}>{it}</option>)}
          </select>
        </label>
        <label>Format
          <select value={format} onChange={(e) => setFormat(e.currentTarget.value)}>
            <option value="">Own shape</option>
            {Object.keys(doc?.raw.formats ?? {}).map((it) => <option key={it}>{it}</option>)}
          </select>
        </label>
        <button type="button" aria-pressed={picking} title="Choose a part of the app on the phone"
          onClick={() => { clock.play(false); setPicking(!picking) }}>
          <Icon as={Crosshair} />Pick
        </button>
        <button type="button" class="icon-btn" aria-pressed={muted} aria-label="Mute" title={muted ? 'Unmute preview' : 'Mute preview'}
          onClick={() => { sound.muted = !muted; setMuted(!muted) }}>
          <Icon as={muted ? VolumeX : Volume2} />
        </button>
      </div>
    </main>
  )
}

function Transport() {
  const clock = useClock()
  return (
    <div class="controls">
      <button type="button" class="icon-btn" aria-label={clock.playing ? 'Pause' : 'Play'}
        title={clock.playing ? 'Pause (Space)' : 'Play (Space)'} onClick={() => clock.play()}>
        <Icon as={clock.playing ? Pause : Play} />
      </button>
      <input type="range" aria-label="Second" min="0" max={clock.duration} step="0.01" value={clock.second}
        onInput={(e) => { clock.play(false); clock.seek(Number(e.currentTarget.value)) }} />
      <output>{clock.second.toFixed(2)} / {clock.duration} s</output>
    </div>
  )
}
