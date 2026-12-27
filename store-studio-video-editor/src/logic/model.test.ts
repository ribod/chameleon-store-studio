/** Fails when the model of the videos gains a field or a value that the page does not know. */
import { describe, expect, it } from 'vitest'
import { fieldsOf, FORMAT_FIELDS, TRACK_TYPES, VIDEO_FIELDS, type Field } from './fields'

const sources = import.meta.glob<string>('../../../store-studio-video-model/src/commonMain/**/*.kt', {
  query: '?raw', import: 'default', eager: true,
})
const kotlin = Object.values(sources).join('\n').replace(/\/\*[\s\S]*?\*\/|\/\/.*/g, '')

/** The names and types of the values of `data class name(…)`. */
function properties(name: string): [string, string][] {
  // To the closing parenthesis: alone on its line, or before the interface
  const body = new RegExp(`data class ${name}\\(([\\s\\S]*?)(?:\\n\\)|\\) :\\s)`).exec(kotlin)![1]
  return [...body.matchAll(/\bval (\w+): ([\w.]+)/g)].map((it) => [it[1], it[2]])
}
function values(name: string): string[] | undefined {
  const body = new RegExp(`enum class ${name} \\{([\\s\\S]*?)\\n\\}`).exec(kotlin)?.[1]
  return body === undefined ? undefined : [...body.matchAll(/@SerialName\("([^"]+)"\)/g)].map((it) => it[1])
}

/** The track classes by the type written in the file. */
const tracks = [...kotlin.matchAll(/@SerialName\("([\w-]+)"\)\s*public data class (\w+)Track\(/g)].map((it) => [it[1], it[2]])

function known(model: string, fields: Field[], ignored: string[] = []) {
  const wanted = properties(model).filter(([name]) => !['id', 'items', 'camera', ...ignored].includes(name))
  expect(properties(model).length, model).toBeGreaterThan(0)
  for (const [name, type] of wanted) {
    const field = fields.find((it) => it.name === name)
    expect(field, `${model}.${name}`).toBeDefined()
    const choices = values(type)
    if (choices) expect([...field!.choices!].sort(), `${model}.${name}`).toEqual(choices.sort())
  }
}

const ITEM: Record<string, string> = { device: 'ScreenItem' }

describe('model', () => {
  it('knows every track type', () => {
    expect([...TRACK_TYPES].sort()).toEqual(tracks.map(([type]) => type).sort())
  })
  it.each(tracks)('knows every field and value of %s', (type, name) => {
    known(`${name}Track`, fieldsOf('track', type, {}))
    const item = ITEM[type] ?? (name === 'Subtitle' ? 'SubtitleItem' : `${name}Item`)
    known(item, fieldsOf('item', type, {}))
  })
  it('knows every field of camera keys, the video and its formats', () => {
    known('CameraKey', fieldsOf('key', 'device', {}))
    known('VideoProject', VIDEO_FIELDS, ['schemaVersion', 'clips', 'tracks', 'formats', 'format'])
    // shortcut: `format` of the server takes no device; add it to FORMAT_FIELDS when it does
    known('VideoFormat', FORMAT_FIELDS, ['changes', 'device'])
  })
  it('knows the status bar, which is edited as JSON', () => {
    expect(properties('StatusBar').map(([name]) => name)).toEqual(['time', 'wifi', 'cellular', 'battery', 'charging', 'icons'])
    expect(values('StatusBarIcons')).toEqual(['auto', 'light', 'dark'])
  })
})
