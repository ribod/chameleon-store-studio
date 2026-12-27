/** A whole earlier file, and the hash the file must have now for it to come back. */
export interface Entry {
  text: string
  hash: string
}

const LIMIT = 100

export class History {
  undo: Entry[] = []
  redo: Entry[] = []

  push(entry: Entry) {
    this.undo = [...this.undo, entry].slice(-LIMIT)
    this.redo = []
  }

  /** Takes the last step of [from] once the server restored it and keeps the way back. */
  done(from: 'undo' | 'redo', back: Entry) {
    this[from] = this[from].slice(0, -1)
    const to = from === 'undo' ? 'redo' : 'undo'
    this[to] = [...this[to], back]
  }

  clear() {
    this.undo = []
    this.redo = []
  }
}
