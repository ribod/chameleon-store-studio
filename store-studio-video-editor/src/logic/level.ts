const within = (value: number) => Math.max(0, Math.min(1, value))

export interface Level {
  start: number
  end: number
  volume: number
  fadeIn: number
  fadeOut: number
}

/** The volume of [sound] at [second], with its fades. */
export function level(sound: Level, second: number) {
  const rise = sound.fadeIn ? (second - sound.start) / sound.fadeIn : 1
  const fall = sound.fadeOut ? (sound.end - second) / sound.fadeOut : 1
  return within(sound.volume * within(Math.min(rise, fall)))
}
