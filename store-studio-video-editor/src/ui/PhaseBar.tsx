import { AudioLines, Clapperboard, FolderOpen, Rocket, Scissors, Type, type LucideIcon } from 'lucide-preact'
import { PHASES, type PhaseId } from '../logic/phases'

const ICONS: Record<PhaseId, LucideIcon> = {
  project: Clapperboard,
  media: FolderOpen,
  edit: Scissors,
  text: Type,
  sound: AudioLines,
  deliver: Rocket,
}

interface Props {
  phase: PhaseId
  setPhase(id: PhaseId): void
  problems: number
}

export function PhaseBar({ phase, setPhase, problems }: Props) {
  return (
    <nav class="phases" aria-label="Phases">
      {PHASES.map(({ id, label }) => {
        const As = ICONS[id]
        const count = id === 'deliver' ? problems : 0
        return (
          <button type="button" key={id} aria-current={phase === id ? 'page' : undefined} onClick={() => setPhase(id)}>
            <As size={18} aria-hidden="true" class="icon" />
            <span>{label}</span>
            {count > 0 && <b class="count" title={`${count} to look at`}>{count}<span class="hidden"> to look at</span></b>}
          </button>
        )
      })}
    </nav>
  )
}
