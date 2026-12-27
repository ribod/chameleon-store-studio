import type { RefObject } from 'preact'
import { useEffect, useState } from 'preact/hooks'
import type { Kind } from '../logic/fields'

interface Props {
  kind: Kind
  label: string
  value: string
  choices?: string[]
  revision: RefObject<number>
  commit(text: string, since: number): Promise<boolean>
}

/** Keeps what is being typed until the file has it. */
export function Input({ kind, label, value, choices, revision, commit }: Props) {
  const [draft, setDraft] = useState<{ text: string; since: number }>()
  useEffect(() => setDraft(undefined), [value])
  const current = draft?.text ?? value
  const type = (text: string) => setDraft((it) => ({ text, since: it?.since ?? revision.current! }))
  const save = async (text: string) => {
    if (text === value) return setDraft(undefined)
    if (!(await commit(text, draft?.since ?? revision.current!))) setDraft(undefined)
  }
  const common = {
    'aria-label': label,
    value: current,
    onInput: (e: Event) => type((e.target as HTMLInputElement).value),
    onChange: (e: Event) => save((e.target as HTMLInputElement).value),
  }
  if (kind === 'choice' || kind === 'yesno') {
    return (
      <select {...common}>
        <option value="">Default</option>
        {(kind === 'yesno' ? ['yes', 'no'] : choices!).map((it) => <option key={it}>{it}</option>)}
      </select>
    )
  }
  if (kind === 'localized' || kind === 'json' || kind === 'code') return <textarea rows={kind === 'code' ? 6 : 2} spellcheck={kind === 'localized'} {...common} />
  return (
    <span class="row">
      {kind === 'colour' && /^#[0-9a-f]{6}$/i.test(current) && <input type="color" {...common} aria-label={`${label} picker`} />}
      <input type="text" inputMode={kind === 'number' || kind === 'seconds' ? 'decimal' : 'text'} {...common} />
      {kind === 'seconds' && <span aria-hidden="true">s</span>}
    </span>
  )
}
