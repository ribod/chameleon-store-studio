import type { ComponentChildren } from 'preact'
import type { Piece } from '../logic/pieces'
import { hold } from '../state/dragging'
import { useThumbnail } from '../state/thumbnails'

interface Props {
  piece: Piece
  add(piece: Piece): void
  /** The picture. */
  children?: ComponentChildren
  about?: ComponentChildren
}

/** Something to drag to the timeline, or to add at the playhead with two clicks or Enter. */
export function PieceCard({ piece, add, children, about }: Props) {
  return (
    <div class="piece" role="button" tabIndex={0} draggable aria-label={`Add ${piece.label}`}
      title="Drag it to the timeline. Two clicks or Enter add it at the playhead"
      onDblClick={() => add(piece)}
      onKeyDown={(e) => {
        if (e.key !== 'Enter') return
        e.preventDefault()
        add(piece)
      }}
      onDragStart={(e) => {
        // Firefox does not start without data
        e.dataTransfer!.setData('text/plain', piece.label)
        hold(piece)
      }}
      onDragEnd={() => hold(undefined)}>
      {children && <span class="piece-picture">{children}</span>}
      <span class="piece-name">{piece.label}</span>
      {about && <small>{about}</small>}
    </div>
  )
}

/** A small picture of a file of the project. */
export function Thumbnail({ path, version }: { path?: string; version?: string }) {
  const url = useThumbnail(path, 320, version)
  return url ? <img src={url} alt="" draggable={false} /> : null
}

/** The shape of the wave of a sound, in the colour of the text. */
export function Wave({ path }: { path?: string }) {
  const url = useThumbnail(path, 640)
  return <span class="wave" style={url && { maskImage: `url(${url})` }} />
}
