import { Volume2, VolumeX } from 'lucide-preact'
import { toggleId } from '../../logic/video'
import { volumeOf, withVolume } from '../../logic/volume'
import { Icon } from '../Icon'
import type { Library } from './Library'

/** How loud each track is. Muting and listening to one alone are only for the preview. */
export function Mixer({ project, muted, setMuted }: Library) {
  const tracks = project.doc!.raw.tracks.filter((it) => it.type === 'audio' || it.type === 'notes')
  if (!tracks.length) return <p>Nothing is heard yet. Add a sound or some notes.</p>
  const others = (id: string) => tracks.map((it) => it.id).filter((it) => it !== id)
  const alone = (id: string) => !muted.has(id) && tracks.length > 1 && others(id).every((it) => muted.has(it))
  return (
    <>
      <ul class="mixer">
        {tracks.map((track) => {
          const { id } = track
          const volume = volumeOf(track)
          const quiet = muted.has(id)
          return (
            <li key={id}>
              <b>{id}</b>
              <output>{Math.round(volume * 100)} %</output>
              <input type="range" min="0" max="2" step="0.05" value={volume} aria-label={`Volume of ${id}`}
                onInput={(e) => { (e.currentTarget.previousElementSibling as HTMLOutputElement).value = `${Math.round(Number(e.currentTarget.value) * 100)} %` }}
                onChange={(e) => {
                  const next = Number(e.currentTarget.value)
                  project.write(({ raw }) => withVolume(raw, id, next))
                }} />
              <span class="row">
                <button type="button" aria-pressed={quiet} onClick={() => setMuted(toggleId(muted, id))}>
                  <Icon as={quiet ? VolumeX : Volume2} />Mute
                </button>
                <button type="button" aria-pressed={alone(id)} disabled={tracks.length < 2}
                  onClick={() => setMuted(new Set(alone(id) ? [] : others(id)))}>Only this one</button>
              </span>
            </li>
          )
        })}
      </ul>
      <p><small>The volume is saved in the video. Mute and Only this one are just for listening here: the exported video has every sound.</small></p>
    </>
  )
}
