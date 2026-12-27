import { useEffect, useState } from 'preact/hooks'
import { api } from '../api'
import type { Obj } from '../types'

const AT_ONCE = 3 // the others of the page also need the server
const known = new Map<string, Promise<string>>()
const queue: (() => void)[] = []
let busy = 0

async function ask(address: string) {
  if (busy >= AT_ONCE) await new Promise<void>((go) => queue.push(go))
  busy++
  try {
    const reply = await api(address)
    return URL.createObjectURL(await reply.blob())
  } finally {
    busy--
    queue.shift()?.()
  }
}

/** The address of a small picture of a file. [version] says when it has to be drawn again. */
export const useThumbnail = (path: string | undefined, width = 320, version = '') =>
  usePicture(path && `thumbnail?${new URLSearchParams({ path, width: String(width) })}`, version)

/** How an element would look, at [frames] instants side by side. */
export const useSample = (type: string, item: Obj, frames: number, seconds: number, font = '') =>
  usePicture(`sample?${new URLSearchParams({ type, item: JSON.stringify(item), frames: String(frames), seconds: String(seconds), ...(font && { font }) })}`)

function usePicture(address: string | undefined, version = '') {
  const [url, setUrl] = useState<string>()
  const key = `${address} ${version}`
  useEffect(() => {
    if (!address) return setUrl(undefined)
    let stale = false
    let asked = known.get(key)
    if (!asked) {
      asked = ask(address)
      known.set(key, asked)
      asked.catch(() => known.delete(key))
    }
    asked.then((it) => stale || setUrl(it), () => stale || setUrl(undefined))
    return () => { stale = true }
  }, [key])
  return url
}
