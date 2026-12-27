import type { Json, Video } from '../types'
import { DEVICES } from './fields'

export interface Asset {
  type: string
  path: string
  /** `1920x1080`, when it is seen. */
  size?: string
  seconds?: number
  /** Everything `assets` says after the path. */
  about: string[]
}

/** Reads the answer of `assets`: `type  path  size  12 s  …`, one per line. */
export const readAssets = (answer: string): Asset[] =>
  answer.split('\n').filter((line) => line.includes('  ')).map((line) => {
    const [type, path, ...about] = line.split('  ')
    const seconds = about.find((it) => /^[\d.]+ s$/.test(it))
    return { type, path, about, size: about.find((it) => /^\d+x\d+$/.test(it)), seconds: seconds ? parseFloat(seconds) : undefined }
  })

export interface Recording {
  name: string
  /** With `{device}` and `{locale}` where the files only differ in that. */
  src: string
  files: Asset[]
}

/** Recordings of the same screen, one per device and language, as the one clip that they are. */
export function recordings(assets: Asset[], locales: string[]): Recording[] {
  const all = new Map<string, Recording>()
  const devices = [...DEVICES].sort((a, b) => b.length - a.length)
  for (const file of assets.filter((it) => it.type === 'clip')) {
    const end = file.path.slice(file.path.lastIndexOf('.'))
    let name = file.path.slice(0, -end.length)
    let mark = ''
    const locale = locales.find((it) => name.endsWith(`-${it}`))
    if (locale) {
      name = name.slice(0, -locale.length - 1)
      mark = '-{locale}'
    }
    const device = locale && devices.find((it) => name.endsWith(`-${it}`))
    if (device) {
      name = name.slice(0, -device.length - 1)
      mark = '-{device}' + mark
    }
    const src = name + mark + end
    const known = all.get(src)
    if (known) known.files.push(file)
    else all.set(src, { name: name.slice(name.lastIndexOf('/') + 1), src, files: [file] })
  }
  return [...all.values()]
}

/** The value of a text or file for [locale], like the engine chooses it. */
export function pick(value: Json, locale: string, locales: string[]): string {
  if (value === null || typeof value !== 'object') return String(value)
  const all = value as Record<string, Json>
  const language = locale.split('-')[0]
  const near = Object.keys(all).find((it) => it.split('-')[0] === language)
  const first = locales.find((it) => it in all)
  return String(all[locale] ?? all[language] ?? all[near ?? ''] ?? all[first ?? ''] ?? Object.values(all)[0])
}

/** The file of the clip [name] that is seen in [locale]. */
export function clipFile(video: Video, name: string, locale: string): string | undefined {
  const src = video.clips?.[name]?.src
  if (src === undefined) return undefined
  return pick(src, locale, video.locales).replace('{locale}', locale).replace('{device}', video.device ?? 'phone')
}

export interface Resource {
  /** As it is written in the video, with the module only when another one has the same name. */
  ref: string
  module: string
  type: string
  name: string
  value: string
}

/** Reads the answer of `resources`. */
export function readResources(answer: string): Resource[] {
  const all = answer.split('\n').flatMap((line) => {
    const [, module, short, value] = /^(:[^#]*)#(\S+) {2}(.*)$/.exec(line) ?? []
    if (!short) return []
    const [type, name] = short.startsWith('@') ? short.slice(1).split('/') : short.slice(4).split('.')
    return [{ ref: short, module, type, name, value: value.replaceAll('\\n', '\n') }]
  })
  const modules = Map.groupBy(all, (it) => it.ref)
  return all.map((it) => (new Set(modules.get(it.ref)!.map((other) => other.module)).size > 1 ? { ...it, ref: `${it.module}#${it.ref}` } : it))
}

export interface Platform {
  id: string
  name: string
  /** What it asks for, in lines. */
  about: string[]
}

/** The answer of `platforms`: `youtube: YouTube, 1920x1080 or …, 1 to 60 s, up to 60 fps, …, https://…` */
export const readPlatforms = (text: string): Platform[] =>
  text.split('\n').filter(Boolean).map((line) => {
    const [id, rest] = line.split(/: (.*)/)
    const [name, ...about] = rest.split(', ').filter((it) => !it.startsWith('https://'))
    return { id, name: name.replace(/^the /, ''), about: about.map((it) => it.replaceAll(/(\d)x(\d)/g, '$1 × $2').replace('fps', 'frames per second').replace(/^(\d+) to (\d+) s$/, (_, from, to) => `${from} s to ${to < 3600 ? `${to} s` : `${to / 3600} h`}`)) }
  })
