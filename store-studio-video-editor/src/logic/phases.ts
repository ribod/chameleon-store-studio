/** The steps of making a video. Each one shows its own library and its own tracks. */
export const PHASES = [
  { id: 'project', label: 'Project', tracks: [] },
  { id: 'media', label: 'Media', tracks: ['media', 'device', 'audio'] },
  { id: 'edit', label: 'Edit', tracks: ['media', 'device', 'lift', 'tap', 'shape', 'effect'] },
  { id: 'text', label: 'Text', tracks: ['text', 'subtitles'] },
  { id: 'sound', label: 'Sound', tracks: ['audio', 'notes'] },
  { id: 'deliver', label: 'Deliver', tracks: [] },
] as const satisfies readonly { id: string; label: string; tracks: readonly string[] }[]

export type PhaseId = (typeof PHASES)[number]['id']

export const isPhase = (id: string | null): id is PhaseId => PHASES.some((it) => it.id === id)

const tracksOf = (phase: PhaseId): readonly string[] => PHASES.find((it) => it.id === phase)!.tracks

export const shows = (phase: PhaseId, type: string) => tracksOf(phase).includes(type)

/** Where a track of [type] is worked on: here when it is seen here. */
export const phaseFor = (type: string, now: PhaseId): PhaseId =>
  shows(now, type) ? now : (['edit', 'text', 'sound'] as const).find((it) => shows(it, type)) ?? now
