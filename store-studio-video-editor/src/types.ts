export type Json = null | boolean | number | string | Json[] | { [key: string]: Json }
export type Obj = { [key: string]: Json }

export interface Element {
  id: string
  // Elements hold whatever the file says; the field table is what types them
  [key: string]: any
}
export interface Item extends Element {
  start: number
  end: number
}
export interface Key extends Element {
  at: number
}
export interface Track extends Element {
  type: string
  items: Item[]
  camera?: Key[]
}
export interface Video {
  id: string
  size: string
  fps?: number
  duration: number
  locales: string[]
  font?: Json
  clips?: Record<string, { src?: Json; marks?: Obj }>
  device?: string
  tracks: Track[]
  formats?: Record<string, { size?: string; duration?: number; fps?: number; changes?: Record<string, Obj | null> }>
}

/** What the server says about the open video. */
export interface Doc {
  format: string
  fileText: string
  fileHash: string
  resolvedText: string
  resolvedHash: string
  inner: Record<string, string>
  files: Record<string, string>
  /** The file as written: resources are still names. */
  raw: Video
  /** The video in the chosen format, with every resource in place: what is drawn. */
  video: Video
}
