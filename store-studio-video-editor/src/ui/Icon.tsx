import {
  AudioLines,
  BringToFront,
  Captions,
  Image,
  Layers,
  Music,
  Pointer,
  Shapes,
  Smartphone,
  Sparkles,
  Type,
  type LucideIcon,
} from 'lucide-preact'

/** Renders a 16 px Lucide icon that inherits the surrounding text colour. */
export function Icon({ as: As }: { as: LucideIcon }) {
  return <As size={16} aria-hidden="true" class="icon" />
}

export const TRACK_ICONS: Record<string, LucideIcon> = {
  media: Image,
  device: Smartphone,
  lift: BringToFront,
  tap: Pointer,
  text: Type,
  shape: Shapes,
  effect: Sparkles,
  audio: AudioLines,
  subtitles: Captions,
  notes: Music,
}

export const trackIcon = (type: string): LucideIcon => TRACK_ICONS[type] ?? Layers
