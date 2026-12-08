type Point = [number, number, number]

const turn = 2 * Math.PI
const radians = Math.PI / 180
const cameraAngle = 30 * radians
const sin = Math.sin(cameraAngle)
const cos = Math.cos(cameraAngle)
const cameraDistance = 7.8
const targetHeight = .39
const orbitDepth = 1.13
const cardWidth = .39
const cardHeight = .585
const cardY = .425

function measureOrbit() {
  // Allocate more room where portrait cards move between the two rows.
  const steps = 96
  const projected = (angle: number) => {
    const z = orbitDepth * Math.sin(angle)
    const depth = cameraDistance - (cardY - targetHeight) * sin - z * cos
    return [Math.cos(angle) / depth, (z * sin - (cardY - targetHeight) * cos) / depth] as const
  }
  const distances = [0]
  let [lastX, lastY] = projected(0)
  for (let i = 1; i <= steps; i++) {
    const angle = i * turn / steps
    const [x, y] = projected(angle)
    const turningRoom = 1 + .66 * Math.cos(angle - turn / (2 * steps)) ** 4
    distances.push(distances[i - 1]! + Math.hypot(x - lastX, y - lastY) / turningRoom)
    lastX = x
    lastY = y
  }
  let interval = 1
  const total = distances[steps]!
  return distances.map((_, i) => {
    const goal = total * i / steps
    while (interval < steps && distances[interval]! < goal) interval++
    const before = distances[interval - 1]!
    return (interval - 1 + (goal - before) / (distances[interval]! - before)) * turn / steps
  })
}

const angles = measureOrbit()

function angleAt(progress: number) {
  const last = angles.length - 1
  const step = (progress % 1) * last
  const i = Math.floor(step)
  const mix = step - i
  const first = angles[i]!
  const next = angles[i + 1]!
  const before = i ? angles[i - 1]! : angles[last - 1]! - turn
  const after = i + 2 <= last ? angles[i + 2]! : angles[1]! + turn
  const startSlope = (next - before) / 2
  const endSlope = (after - first) / 2
  const delta = next - first
  // Cubic interpolation keeps velocity continuous at the wrap point.
  return first + mix * (startSlope + mix * (3 * delta - 2 * startSlope - endSlope
    + mix * (startSlope + endSlope - 2 * delta)))
}

export function orbitCamera(width: number, height: number) {
  const scale = Math.min((width - 21) / 2.50, (height - 22) / 1.96)

  function basis([x, y, z]: Point, position: boolean) {
    const relativeY = y - (position ? targetHeight : 0)
    const w = ((position ? cameraDistance : 0) - sin * relativeY - cos * z) / cameraDistance
    return [width / 2 * w + scale * x, height * .456 * w + scale * (sin * z - cos * relativeY), w] as const
  }

  function plane(origin: Point, right: Point, down: Point) {
    const [x, y, w] = basis(origin, true)
    const [rx, ry, rw] = basis(right, false)
    const [dx, dy, dw] = basis(down, false)
    // Shared homogeneous projection for the cards, track and shadows.
    return 'matrix3d(' + [rx, ry, 0, rw, dx, dy, 0, dw, 0, 0, 1, 0, x, y, 0, w]
      .map(value => value.toFixed(9)).join(',') + ')'
  }

  function pose(progress: number) {
    const angle = angleAt(progress)
    const x = Math.cos(angle)
    const z = orbitDepth * Math.sin(angle)
    const yaw = -x * 10 * radians
    const bank = -x * 8 * radians
    const lean = (10 - 15 * x ** 4) * radians
    const right: Point = [Math.cos(yaw), 0, -Math.sin(yaw)]
    const up: Point = [-Math.sin(yaw) * Math.sin(lean), Math.cos(lean), -Math.cos(yaw) * Math.sin(lean)]
    const faceRight = right.map((value, i) => value * Math.cos(bank) + up[i]! * Math.sin(bank)) as Point
    const faceUp = up.map((value, i) => value * Math.cos(bank) - right[i]! * Math.sin(bank)) as Point
    const center: Point = [x, cardY, z]
    const corner = center.map((value, i) =>
      value - faceRight[i]! * cardWidth / 2 + faceUp[i]! * cardHeight / 2) as Point
    const [, , w] = basis(center, true)
    return {
      card: plane(corner, faceRight.map(v => v * cardWidth / 100) as Point, faceUp.map(v => -v * cardHeight / 150) as Point),
      shadow: plane([x - .19, .004, z - .08], [.0056, 0, 0], [0, 0, .0034]),
      depth: Math.round(2 + (z + orbitDepth) * 100),
      tapPad: Math.min(12, Math.max(0, 44 * w / (scale * cardWidth) - 1) * 50) + 'px',
      shineX: (x * 54 - 11) + '%',
      shineOpacity: String(.16 + .16 * (1 - x) / 2),
    }
  }

  const trackDepth = orbitDepth * 1.06
  return { track: plane([-1.06, 0, -trackDepth], [.0106, 0, 0], [0, 0, trackDepth / 100]), pose }
}
