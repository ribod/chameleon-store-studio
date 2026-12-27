import { Plus, RotateCcw, Trash2 } from 'lucide-preact'
import { useState } from 'preact/hooks'
import { FORMAT_FIELDS, VIDEO_FIELDS } from '../logic/fields'
import type { Project } from '../state/useProject'
import type { Json, Obj } from '../types'
import { FieldRow } from './Field'
import { Icon } from './Icon'

/** The video itself, or one of its shapes, when nothing is selected. */
export function Settings({ project, format, setFormat }: { project: Project; format: string; setFormat(name: string): void }) {
  const { doc, write, say, revision } = project
  const { raw, video } = doc!
  const shape = format ? raw.formats?.[format] : undefined
  const written = (format ? shape ?? {} : raw) as unknown as Obj
  const set = (name: string) => (value: Json, since: number) =>
    write(() => {
      if (!format) return { name: 'set-video', args: { values: { [name]: value } } }
      if (value === null) throw new Error('A format setting cannot be emptied from here: remove the format and make it again')
      return { name: 'format', args: { name: format, [name]: value } }
    }, since)
  const taken = Object.entries(shape?.changes ?? {}).filter(([, change]) => change === null).map(([id]) => id)
  const remove = async () => {
    if (await write(() => ({ name: 'format', args: { name: format, remove: 'yes' } }))) setFormat('')
  }
  return (
    <section class="properties" aria-label="Properties">
      <h2>{format ? <>{format} <small>format</small></> : <>Video <small>settings</small></>}</h2>
      {(format ? FORMAT_FIELDS : VIDEO_FIELDS).map((field) => (
        <FieldRow key={`${format} ${field.name}`} field={field} value={written[field.name]}
          resolved={(video as unknown as Obj)[field.name]} locales={video.locales}
          revision={revision} say={say} set={set(field.name)} />
      ))}
      {format && <p><small>An empty field is the same as in the own shape.</small></p>}
      {taken.map((id) => (
        <button type="button" key={id} class="wide" onClick={() => write(() => ({ name: 'reset', args: { id, format } }))}>
          <Icon as={RotateCcw} />Bring back {id}
        </button>
      ))}
      {format && <button type="button" class="wide" onClick={remove}><Icon as={Trash2} />Remove the format {format}</button>}
      <NewFormat project={project} setFormat={setFormat} />
    </section>
  )
}

function NewFormat({ project, setFormat }: { project: Project; setFormat(name: string): void }) {
  const [name, setName] = useState('')
  const [size, setSize] = useState('1920x1080')
  const add = async (e: Event) => {
    e.preventDefault()
    const made = await project.write(({ raw }) => {
      if (raw.formats?.[name]) throw new Error(`There is already a format "${name}"`)
      return { name: 'format', args: { name, size } }
    })
    if (made) {
      setName('')
      setFormat(name)
    }
  }
  return (
    <form onSubmit={add}>
      <h2>New format</h2>
      <label class="field">Name<input type="text" required value={name} placeholder="wide" onInput={(e) => setName(e.currentTarget.value)} /></label>
      <label class="field">Size<input type="text" required value={size} onInput={(e) => setSize(e.currentTarget.value)} /></label>
      <button type="submit" class="wide"><Icon as={Plus} />Add format</button>
    </form>
  )
}
