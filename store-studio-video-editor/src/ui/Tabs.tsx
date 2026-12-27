interface Props<T extends string> {
  label: string
  tabs: readonly { id: T; label: string }[]
  tab: T
  setTab: (id: NoInfer<T>) => void
}

/** The parts of a library. */
export function Tabs<T extends string>({ label, tabs, tab, setTab }: Props<T>) {
  return (
    <div class="tabs" role="group" aria-label={label}>
      {tabs.map((it) => (
        <button type="button" key={it.id} aria-pressed={it.id === tab} onClick={() => setTab(it.id)}>{it.label}</button>
      ))}
    </div>
  )
}
