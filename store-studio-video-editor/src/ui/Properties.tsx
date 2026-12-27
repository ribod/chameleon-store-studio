import { RotateCcw } from 'lucide-preact'
import { fieldsOf, grouped } from '../logic/fields'
import { find, written } from '../logic/video'
import type { Project } from '../state/useProject'
import type { Json, Obj } from '../types'
import { FieldRow } from './Field'
import { Icon } from './Icon'
import { Settings } from './Settings'

interface Props {
  project: Project
  selected: string | null
  /** The video itself is shown when nothing is selected. */
  settings: boolean
  format: string
  setFormat(name: string): void
}

export function Properties({ project, selected, settings, format, setFormat }: Props) {
  const { doc, write, say, revision } = project
  const found = doc && find(doc.video, selected)
  if (!doc) return null
  if (settings) return <Settings project={project} format={format} setFormat={setFormat} />
  if (!found) return <p class="empty">Select something in the timeline to change it.</p>
  const id = found.node.id
  const node = written(doc.raw, id, format)
  const type = found.kind === 'key' ? 'camera key' : found.kind === 'track' ? `${found.track.type} track` : found.track.type
  const set = (name: string) => (value: Json, since: number) =>
    write(() => ({ name: 'set', args: { id, values: { [name]: value } } }), since)
  return (
    <section class="properties" aria-label="Properties">
      <h2>{id} <small>{type}</small></h2>
      {format && <p class="only">Only in {format}</p>}
      {format && doc.raw.formats?.[format]?.changes?.[id] !== undefined && (
        <button type="button" class="wide" onClick={() => write(() => ({ name: 'reset', args: { id, format } }))}>
          <Icon as={RotateCcw} />Same as in the own shape
        </button>
      )}
      {grouped(fieldsOf(found.kind, found.track.type, node)).map((group) => (
        <details key={group.label} open={group.label !== 'Advanced'}>
          <summary>{group.label}</summary>
          {group.fields.map((field) => (
            <FieldRow key={`${id} ${format} ${field.name}`} field={field} value={node[field.name]}
              resolved={(found.node as Obj)[field.name]} locales={doc.video.locales}
              revision={revision} say={say} set={set(field.name)} />
          ))}
        </details>
      ))}
    </section>
  )
}
