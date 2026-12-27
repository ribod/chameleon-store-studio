import { useEffect, useState } from 'preact/hooks'
import { operation } from '../../api'
import { readResources, type Resource } from '../../logic/files'

/** The resources of the app of one type whose name or value has [find], once for each of [locales]. */
export function useResources(type: string, find: string, locales: string[] = ['']): Resource[][] {
  const [found, setFound] = useState<Resource[][]>([])
  useEffect(() => {
    let stale = false
    const timer = setTimeout(() => {
      Promise.all(locales.map((locale) => operation('resources', { find, type, ...(locale && { locale }) }))).then(
        (all) => stale || setFound(all.map((it) => readResources(it.text))),
        () => stale || setFound([]), // a video may have no app around
      )
    }, find ? 250 : 0)
    return () => { stale = true; clearTimeout(timer) }
  }, [type, find, locales.join()])
  return found
}
