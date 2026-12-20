// Presentation only: every value remains an original index in the server's fixed draft deck.
export const MOON_INTRO_MS = 2700
export const MOON_GUARD_MS = 3200
export const MOON_BROWSE_MS = 320

export function remainingSlots(size: number, picked: readonly number[]) {
  const used = new Set(picked)
  return Array.from({ length: size }, (_, index) => index).filter(index => !used.has(index))
}

export function relativeSlot(index: number, slots: readonly number[], center: number) {
  const position = slots.indexOf(index)
  const middle = slots.indexOf(center)
  if (position < 0 || middle < 0) return Infinity
  let offset = position - middle
  if (offset > slots.length / 2) offset -= slots.length
  if (offset < -slots.length / 2) offset += slots.length
  return offset
}

export function nextCenter(slots: readonly number[], center: number, delta: number) {
  if (!slots.length) return center
  const position = Math.max(0, slots.indexOf(center))
  return slots[((position + delta) % slots.length + slots.length) % slots.length]!
}

export function gestureAxis(dx: number, dy: number): 'pending' | 'horizontal' | 'vertical' {
  if (Math.max(Math.abs(dx), Math.abs(dy)) < 10) return 'pending'
  return Math.abs(dx) > Math.abs(dy) * 1.2 ? 'horizontal' : 'vertical'
}

// Rebase at each whole candidate while retaining the fractional displacement.
// This supports arbitrarily long/reversed drags without changing any slot ID.
export function dragFrame(startMotion: number, dx: number, step: number) {
  const travel = -startMotion - dx / Math.max(1, step)
  const crossed = Math.trunc(travel)
  return { crossed, motion: crossed - travel }
}

export function releaseStep(motion: number) {
  return -Math.sign(motion) * Math.round(Math.abs(motion))
}

export function introShift(elapsed: number) {
  const progress = Math.max(0, Math.min(1, (elapsed - 240) / (MOON_INTRO_MS - 240)))
  return 6 * (1 - progress) ** 3
}

export function windowPose(offset: number, width: number) {
  const distance = Math.abs(offset)
  const cardWidth = Math.min(84, Math.max(56, (width - 54) / 3.25))
  const step = (width - 30) / 3
  const x = distance <= 1
    ? offset * step
    : Math.sign(offset) * (step + (distance - 1) * (width / 2 + cardWidth * .22 - step))
  const y = 25 - Math.min(distance, 2.8) ** 2 * 14
  const scale = 1.025 - Math.min(distance, 2.8) * .125
  // Keep every rendered card in front of the interaction plane. Negative Z can
  // paint correctly yet hit-test to the parent plane in mobile Chromium.
  const oldZ = -Math.min(distance, 2.8) * 30
  const z = 90 + oldZ
  const perspectiveCorrection = (650 - z) / (650 - oldZ)
  const opacity = distance <= 1 ? 1 : distance <= 2
    ? 1 - (distance - 1) * .82
    : Math.max(0, .18 * (2.55 - distance) / .55)
  return {
    cardWidth,
    step,
    transform: `translate(-50%,-50%) translate3d(${x * perspectiveCorrection}px,${y * perspectiveCorrection}px,${z}px) rotateY(${-offset * 9}deg) rotateZ(${offset * 5}deg) scale(${scale * perspectiveCorrection})`,
    opacity,
    depth: Math.round(100 - distance * 20),
  }
}
