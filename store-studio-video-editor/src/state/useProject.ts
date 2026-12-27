import { useCallback, useEffect, useRef, useState } from 'preact/hooks'
import { api, ApiError, operation, videoId } from '../api'
import { History, type Entry } from '../logic/history'
import { read } from '../logic/video'
import type { Doc } from '../types'

export type Change =
  | { name: 'set'; args: { id: string; values: object } }
  | { name: 'remove'; args: { id: string } }
  | { name: 'add'; args: { track: string; item: object; list?: string } }
  | { name: 'add-track'; args: { id: string; type: string; values?: object; position?: number } }
  | { name: 'set-video'; args: { values: object } }
  | { name: 'format'; args: { name: string; size?: string; duration?: number; fps?: number; remove?: 'yes' } }
  | { name: 'reset'; args: { id: string; format: string } }

const OUTSIDE = 'The file changed outside the editor. It was loaded again.'
const REFUSED = `${OUTSIDE} Your change was not applied.`

const sameFiles = (a: Record<string, string>, b: Record<string, string>) => {
  const keys = Object.keys(a)
  return keys.length === Object.keys(b).length && keys.every((key) => a[key] === b[key])
}

/**
 * The open video. Reads and writes take turns, so the page always knows which file it is changing
 * and never steps on a change made outside.
 */
export function useProject(format: string, resetFormat: () => void) {
  const [doc, setDoc] = useState<Doc>()
  const [message, say] = useState('Loading…')
  const current = useRef<Doc>(undefined)
  const wanted = useRef(format)
  const history = useRef(new History())
  const queue = useRef<Promise<unknown>>(Promise.resolve())
  const pending = useRef(0)
  const own = useRef('')
  /** Grows with every change from outside: what was typed or dragged before it is thrown away. */
  const revision = useRef(0)
  const failed = useRef(false)
  wanted.current = format

  const load = useCallback(async () => {
    const shape = wanted.current
    let reply
    try {
      reply = await (await api(`video?${new URLSearchParams({ id: videoId, format: shape })}`)).json()
    } catch (e) {
      if (shape && (e as Error).message.includes(`no format "${shape}"`)) return resetFormat()
      failed.current = true
      throw e
    }
    if (failed.current) say('')
    failed.current = false
    const files: Record<string, string> = reply.files ?? {}
    const known = current.current
    if (known && known.fileHash === reply.fileHash && known.resolvedHash === reply.resolvedHash && sameFiles(known.files, files)) return
    if (known && reply.fileHash !== known.fileHash && reply.fileHash !== own.current) {
      history.current.clear()
      revision.current++
      say(OUTSIDE)
    } else if (!known) say('')
    current.current = {
      format: shape,
      fileText: reply.file,
      fileHash: reply.fileHash,
      resolvedText: reply.resolved,
      resolvedHash: reply.resolvedHash,
      inner: reply.inner,
      files,
      raw: read(reply.file),
      video: read(reply.resolved),
    }
    setDoc(current.current)
  }, [])

  const run = useCallback((task: () => Promise<unknown>) => {
    pending.current++
    const result = queue.current.then(task).then(
      () => true,
      async (e: Error) => {
        if (e instanceof ApiError && e.status === 409) {
          history.current.clear()
          revision.current++
          own.current = ''
          await load().catch(() => {})
          say(REFUSED)
        } else say(e.message)
        return false
      },
    )
    queue.current = result.finally(() => pending.current--)
    return result
  }, [load])

  useEffect(() => {
    run(load)
  }, [format])

  useEffect(() => {
    // Another program may change the file at any time
    const timer = setInterval(() => pending.current || run(load), 1000)
    return () => clearInterval(timer)
  }, [run, load])

  /** [make] sees the video as it is when its turn comes. [since] is [revision] when the edit began. */
  const write = useCallback((make: (doc: Doc) => Change | null, since = revision.current) =>
    run(async () => {
      const before = current.current
      if (!before) return
      if (since !== revision.current) throw new ApiError(409, REFUSED)
      const change = make(before)
      if (!change) return
      // The other operations change the video in every shape, or name their format themselves
      const shape = wanted.current && (change.name === 'set' || change.name === 'remove') ? { format: wanted.current } : {}
      const reply = await operation(change.name, { video: videoId, ...change.args, ...shape }, before.fileHash)
      say('')
      if (reply.hash && reply.hash !== before.fileHash) {
        history.current.push({ text: before.fileText, hash: reply.hash })
        own.current = reply.hash
      }
      await load()
    }), [run, load])

  /** Copies a file into the project. A recording also becomes a clip of the video. */
  const bring = useCallback(async (file: File) => {
    let made: { type: string; path: string; clip?: string } | undefined
    await run(async () => {
      const before = current.current
      if (!before) return
      say(`Copying ${file.name}…`)
      const place = new URLSearchParams({ id: videoId, name: file.name, hash: before.fileHash })
      const reply = await (await api(`import?${place}`, file)).json()
      say('')
      if (reply.hash !== before.fileHash) {
        history.current.push({ text: before.fileText, hash: reply.hash })
        own.current = reply.hash
      }
      made = reply
      await load()
    })
    return made
  }, [run, load])

  const step = useCallback((from: 'undo' | 'redo') =>
    run(async () => {
      const before = current.current
      const entry: Entry | undefined = history.current[from][history.current[from].length - 1]
      if (!before || !entry) return
      const reply = await (await api('restore', { id: videoId, ...entry })).json()
      history.current.done(from, { text: before.fileText, hash: reply.hash })
      own.current = reply.hash
      say('')
      await load()
    }), [run, load])

  return { doc, message, say, write, bring, step, history: history.current, revision }
}

export type Project = ReturnType<typeof useProject>
