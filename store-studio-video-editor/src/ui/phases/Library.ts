import type { Asset } from '../../logic/files'
import type { Piece } from '../../logic/pieces'
import type { Project } from '../../state/useProject'

/** What every library receives. */
export interface Library {
  project: Project
  locale: string
  /** The format being changed, '' for the own shape. */
  format: string
  assets: Asset[]
  selected: string | null
  /** Selects an element, a track or a camera key, and shows it. */
  select(id: string): void
  /** Puts a piece in the video at the playhead. */
  add(piece: Piece): void
  /** The tracks that are not heard in the preview. */
  muted: Set<string>
  setMuted(tracks: Set<string>): void
}
