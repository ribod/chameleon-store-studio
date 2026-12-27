import { useEffect, useState } from 'preact/hooks'
import { operation, videoId } from '../api'
import { problems, type Problem } from '../logic/video'
import type { Doc } from '../types'

export interface Checked {
  /** Nothing while it is being checked for the first time. */
  found?: Problem[]
  failure: string
}

/** What `check` says about the video, asked again when it changes. */
export function useProblems(doc?: Doc): Checked {
  const [found, setFound] = useState<Problem[]>()
  const [failure, setFailure] = useState('')

  useEffect(() => {
    if (!doc) return
    let stale = false
    const show = (answer: string) => {
      if (stale) return
      const read = problems(answer, doc.raw)
      setFound(read)
      setFailure(read.length || answer === 'Everything is fine' ? '' : answer)
    }
    // Errors come as a refusal with the same lines
    operation('check', { video: videoId }).then((it) => show(it.text), (e) => show(e.message))
    return () => { stale = true }
  }, [doc?.fileHash, doc?.resolvedHash])
  return { found, failure }
}

export function Problems({ found, failure, select }: Checked & { select(id: string, format: string): void }) {
  return (
    <section class="problems" aria-label="Problems">
      <h2>Problems{found?.length ? ` (${found.length})` : ''}</h2>
      {failure && <p>{failure}</p>}
      {!found && <p>Checking…</p>}
      {found && !found.length && !failure && <p>Everything is fine.</p>}
      <ul>
        {found?.map((it) => (
          <li key={it.text}>
            <button type="button" disabled={!it.id} onClick={() => select(it.id!, it.format!)}>
              <b class={it.error ? 'error' : 'warning'}>{it.error ? 'Error' : 'Warning'}</b> {it.text}
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}
