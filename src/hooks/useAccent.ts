import { useEffect, useState } from 'react'

const FALLBACK = '242 166 90'

function toHsl(r: number, g: number, b: number): [number, number, number] {
  const rn = r / 255
  const gn = g / 255
  const bn = b / 255
  const max = Math.max(rn, gn, bn)
  const min = Math.min(rn, gn, bn)
  const l = (max + min) / 2
  if (max === min) return [0, 0, l]
  const d = max - min
  const s = l > 0.5 ? d / (2 - max - min) : d / (max + min)
  let h = 0
  if (max === rn) h = ((gn - bn) / d + (gn < bn ? 6 : 0)) / 6
  else if (max === gn) h = ((bn - rn) / d + 2) / 6
  else h = ((rn - gn) / d + 4) / 6
  return [h, s, l]
}

/** Pull a calm, readable accent out of the current artwork. */
export function useAccent(imageUrl: string | null | undefined, fallback = FALLBACK): string {
  const [accent, setAccent] = useState(fallback)
  useEffect(() => {
    if (!imageUrl) {
      setAccent(fallback)
      return
    }
    let cancelled = false
    const image = new Image()
    image.crossOrigin = 'anonymous'
    image.onload = () => {
      if (cancelled) return
      try {
        const canvas = document.createElement('canvas')
        const size = 32
        canvas.width = size
        canvas.height = size
        const context = canvas.getContext('2d', { willReadFrequently: true })
        if (!context) return
        context.drawImage(image, 0, 0, size, size)
        const pixels = context.getImageData(0, 0, size, size).data
        let bestScore = -1
        let chosen = fallback
        for (let i = 0; i < pixels.length; i += 4) {
          const [h, s, l] = toHsl(pixels[i], pixels[i + 1], pixels[i + 2])
          if (l < 0.2 || l > 0.8 || s < 0.22) continue
          const score = s * (1 - Math.abs(l - 0.56) * 1.4)
          if (score <= bestScore) continue
          bestScore = score
          // Lift dark/vivid covers into a legible glow on the ink background.
          const liftedL = Math.min(0.7, Math.max(0.48, l))
          const liftedS = Math.min(0.85, Math.max(0.42, s))
          const c = (1 - Math.abs(2 * liftedL - 1)) * liftedS
          const x = c * (1 - Math.abs(((h * 6) % 2) - 1))
          const m = liftedL - c / 2
          let rgb: [number, number, number] = [0, 0, 0]
          if (h < 1 / 6) rgb = [c, x, 0]
          else if (h < 2 / 6) rgb = [x, c, 0]
          else if (h < 3 / 6) rgb = [0, c, x]
          else if (h < 4 / 6) rgb = [0, x, c]
          else if (h < 5 / 6) rgb = [x, 0, c]
          else rgb = [c, 0, x]
          chosen = rgb.map((v) => Math.round((v + m) * 255)).join(' ')
        }
        if (!cancelled && bestScore > 0) setAccent(chosen)
      } catch {
        // Cross-origin or canvas failures keep the warm default.
      }
    }
    image.src = imageUrl
    return () => {
      cancelled = true
      image.onload = null
    }
  }, [imageUrl, fallback])
  return accent
}
