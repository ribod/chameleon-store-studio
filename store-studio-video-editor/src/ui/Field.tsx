import { Languages, Pencil } from 'lucide-preact'
import type { RefObject } from 'preact'
import { shown, typed, withLocale, type Field, type Kind } from '../logic/fields'
import { origins } from '../logic/video'
import type { Json, Obj } from '../types'
import { Colours } from './Colours'
import { Icon } from './Icon'
import { Input } from './Input'

interface Props {
  field: Field
  /** As written in the file, and as drawn. */
  value: Json | undefined
  resolved: Json | undefined
  locales: string[]
  revision: RefObject<number>
  say(text: string): void
  set(value: Json, since: number): Promise<boolean>
}

export function FieldRow({ field, value, resolved, locales, revision, say, set }: Props) {
  const { name, label, kind } = field
  const from = origins(value)
  if (from.length && kind !== 'colours') {
    return (
      <div class="field">
        <span>{label} <small>from {from.join(', ')}</small></span>
        <output>
          {resolved !== null && typeof resolved === 'object' && !Array.isArray(resolved)
            ? Object.entries(resolved).map(([locale, it]) => `${locale}: ${it}`).join('\n')
            : shown('text', resolved)}
        </output>
        {(kind === 'colour' || name === 'text') && (
          <button type="button" onClick={() => set(resolved ?? null, revision.current!)}>
            <Icon as={Pencil} />{kind === 'colour' ? 'Turn into own colour' : 'Turn into own text'}
          </button>
        )}
      </div>
    )
  }
  if (kind === 'colours') {
    return (
      <fieldset class="field">
        <legend>{label}</legend>
        <Colours value={Array.isArray(value) ? value as string[] : []} set={(it) => set(it.length ? it : null, revision.current!)} />
      </fieldset>
    )
  }
  const input = (of: Kind, current: Json | undefined, title: string, wrap: (input: string) => Json) => (
    <Input kind={of} label={title} choices={field.choices} value={shown(of, current)} revision={revision}
      commit={async (text, since) => {
        try {
          return await set(wrap(text), since)
        } catch (e) {
          say(`${title}: ${(e as Error).message}`)
          return false
        }
      }} />
  )
  if (kind === 'localized') {
    if (value !== null && typeof value === 'object') {
      const all = value as Obj
      return (
        <fieldset class="field">
          <legend>{label}</legend>
          {[...new Set([...locales, ...Object.keys(all)])].map((locale) => (
            <label key={locale}>{locale}
              {input(name === 'text' ? 'localized' : 'text', all[locale], `${label} ${locale}`, (it) => withLocale(all, locale, it))}
            </label>
          ))}
        </fieldset>
      )
    }
    return (
      <div class="field">
        <span>{label}</span>
        {input(name === 'text' ? 'localized' : 'text', value, label, (it) => typed('text', it))}
        {value !== undefined && locales.length > 1 && (
          <button type="button" onClick={() => set(Object.fromEntries(locales.map((it) => [it, value])), revision.current!)}>
            <Icon as={Languages} />Write per language
          </button>
        )}
      </div>
    )
  }
  return (
    <div class="field">
      <span>{label}</span>
      {input(kind, value, label, (it) => typed(kind, it))}
    </div>
  )
}
