import { Plus, X } from 'lucide-preact'
import { Icon } from './Icon'

/** Several colours in order. One of the app, such as @color/brand, is shown by its name. */
export function Colours({ value, set, min = 0 }: { value: string[]; set(value: string[]): void; min?: number }) {
  return (
    <span class="colours">
      {value.map((colour, i) => {
        const change = (e: Event) => {
          const next = (e.target as HTMLInputElement).value.trim()
          if (next && next !== colour) set(value.with(i, next))
        }
        return (
          <span class="colour" key={i}>
            {/^#[0-9a-f]{6}$/i.test(colour)
              ? <input type="color" aria-label={`Colour ${i + 1}`} title={colour} value={colour} onChange={change} />
              : <input type="text" aria-label={`Colour ${i + 1}`} value={colour} onChange={change} />}
            {value.length > min && (
              <button type="button" class="icon-btn" aria-label={`Remove colour ${i + 1}`} title="Remove" onClick={() => set(value.toSpliced(i, 1))}>
                <Icon as={X} />
              </button>
            )}
          </span>
        )
      })}
      <button type="button" class="icon-btn" aria-label="Add a colour" title="Add a colour"
        onClick={() => set([...value, value.findLast((it) => it.startsWith('#')) ?? '#7C5CFF'])}>
        <Icon as={Plus} />
      </button>
    </span>
  )
}
