import { Ban, Copy, Download } from 'lucide-preact'
import { useEffect, useState } from 'preact/hooks'
import { api, operation, videoId } from '../../api'
import { readPlatforms, type Platform } from '../../logic/files'
import { round } from '../../logic/time'
import { clock } from '../../state/clock'
import { Icon } from '../Icon'
import type { Library } from './Library'

interface State {
  status: 'idle' | 'running' | 'done' | 'failed' | 'cancelled'
  label: string
  done: number
  total: number
  error: string
  files: string[]
}
const ANY: Platform = { id: '', name: 'Any place', about: ['As the video is'] }

/** The files to publish. */
export function DeliverLibrary({ project, format }: Library) {
  const doc = project.doc!
  const { duration, locales: all } = doc.video
  const [state, setState] = useState<State>()
  const [platforms, setPlatforms] = useState<Platform[]>([])
  const [skipped, setSkipped] = useState<string[]>([])
  const [platform, setPlatform] = useState('')
  // Follows the format on screen until another one is chosen
  const [chosen, setShape] = useState<string>()
  const shape = chosen ?? format
  const [part, setPart] = useState<{ from: number; to: number }>()
  const [layers, setLayers] = useState(false)
  const [failure, setFailure] = useState('')
  const running = state?.status === 'running'

  const answer = (reply: Response) => reply.json().then(setState)
  const ask = (path: string, body?: unknown) => {
    setFailure('')
    return api(path, body).then(answer).catch((e) => setFailure(e.message))
  }
  useEffect(() => {
    operation('platforms').then((it) => setPlatforms(readPlatforms(it.text)), (e) => setFailure(e.message))
    ask('export')
  }, [])
  useEffect(() => {
    if (!running) return
    const timer = setInterval(() => api('export').then(answer).catch((e) => setFailure(e.message)), 500)
    return () => clearInterval(timer)
  }, [running])

  const locales = all.filter((it) => !skipped.includes(it))
  const percent = state?.total ? Math.floor((state.done * 100) / state.total) : 0
  const edge = (name: 'from' | 'to', label: string) => (
    <div class="row">
      <label>{label}
        <input type="number" min="0" max={duration} step="any" value={part![name]}
          onChange={(e) => setPart({ ...part!, [name]: Number(e.currentTarget.value) })} />
      </label>
      <button type="button" onClick={() => setPart({ ...part!, [name]: round(clock.second) })}>Use the playhead</button>
    </div>
  )
  const run = () => ask('export', {
    video: videoId, locales, format: shape, platform, ...part, ...(layers && { layers: 'yes' }),
  })
  return (
    <section class="deliver" aria-label="Export">
      <fieldset disabled={running}>
        <legend>Where will it go?</legend>
        <div class="places">
          {[ANY, ...platforms].map((it) => (
            <label key={it.id} class="place">
              <input type="radio" name="platform" checked={platform === it.id} onChange={() => setPlatform(it.id)} />
              <b>{it.name}</b>
              <small>{it.about.map((line) => <span key={line}>{line}</span>)}</small>
            </label>
          ))}
        </div>
      </fieldset>
      <fieldset disabled={running}>
        <legend>Languages</legend>
        {all.map((locale) => (
          <label key={locale} class="row">
            <input type="checkbox" checked={!skipped.includes(locale)}
              onChange={() => setSkipped(skipped.includes(locale) ? skipped.filter((it) => it !== locale) : [...skipped, locale])} />
            {locale}
          </label>
        ))}
      </fieldset>
      <fieldset disabled={running}>
        <legend>What to export</legend>
        <label>Format
          <select value={shape} onChange={(e) => setShape(e.currentTarget.value)}>
            <option value="">{platform ? 'The one that fits there' : 'Own shape'}</option>
            {Object.keys(doc.raw.formats ?? {}).map((it) => <option key={it}>{it}</option>)}
            <option value="all">All of them</option>
          </select>
        </label>
        <label class="row">
          <input type="checkbox" checked={!!part} onChange={() => setPart(part ? undefined : { from: 0, to: duration })} />
          Only a part
        </label>
        {part && <>{edge('from', 'From second')}{edge('to', 'To second')}</>}
        <label class="row">
          <input type="checkbox" checked={layers} onChange={() => setLayers(!layers)} />
          <span>Also in pieces, for another editor
            <small>Each track in its own video with a transparent background, and each sound in its own file. They take a lot of space.</small></span>
        </label>
      </fieldset>
      <div class="deliver-end">
        <div class="row end">
          {running && <button type="button" onClick={() => ask('export/cancel', {})}><Icon as={Ban} />Cancel export</button>}
          <button type="button" class="primary" disabled={running || !locales.length} onClick={run}><Icon as={Download} />Export</button>
        </div>
        <div role="status">
          {running && <p>Exporting {state.label}: {percent}%<progress max="100" value={percent} /></p>}
          {state?.status === 'done' && <p>Done. The files are on your computer:</p>}
          {state?.status === 'cancelled' && <p>Cancelled.</p>}
          {!!state?.files.length && (
            <ul class="rows-list">
              {state.files.map((it) => (
                <li key={it}>
                  <span class="path" title={it}>{it.split('/store/videos/').pop()}</span>
                  <button type="button" class="icon-btn" aria-label={`Copy the path of ${it.slice(it.lastIndexOf('/') + 1)}`} title="Copy the path"
                    onClick={() => navigator.clipboard.writeText(it).then(() => project.say('Path copied'), () => setFailure('The browser did not let it be copied'))}>
                    <Icon as={Copy} />
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
        {(failure || state?.status === 'failed') && <p class="error" role="alert">{failure || state?.error}</p>}
      </div>
    </section>
  )
}
