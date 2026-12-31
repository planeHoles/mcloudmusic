import { Disc3 } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { coverUrl } from '../api'

interface ArtworkProps {
  coverArt: string | null | undefined
  alt?: string
  size?: number
  className?: string
  eager?: boolean
}

export function Artwork({ coverArt, alt = '', size = 600, className = '', eager = false }: ArtworkProps) {
  const src = coverUrl(coverArt, size)
  const [status, setStatus] = useState<'loading' | 'loaded' | 'failed'>('loading')
  const [shouldLoad, setShouldLoad] = useState(eager)
  const containerRef = useRef<HTMLDivElement>(null)
  useEffect(() => {
    setStatus('loading')
    if (eager) {
      setShouldLoad(true)
      return
    }
    setShouldLoad(false)
    const element = containerRef.current
    if (!element) return
    if (typeof IntersectionObserver === 'undefined') {
      setShouldLoad(true)
      return
    }
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) {
        setShouldLoad(true)
        observer.disconnect()
      }
    }, { rootMargin: '320px' })
    observer.observe(element)
    return () => observer.disconnect()
  }, [src, eager])
  const usable = Boolean(src) && status !== 'failed'
  const showImage = usable && shouldLoad
  return (
    <div ref={containerRef} className={`artwork ${usable ? '' : 'artwork--empty'} ${className}`}>
      {showImage ? (
        <img
          src={src ?? undefined}
          alt={alt}
          decoding="async"
          draggable={false}
          onLoad={() => setStatus('loaded')}
          onError={() => setStatus('failed')}
        />
      ) : (
        <div className="artwork__fallback" aria-label="暂无封面">
          <Disc3 size={32} strokeWidth={1.2} />
        </div>
      )}
      {usable && (!shouldLoad || status !== 'loaded') && (
        <div className="artwork__fallback artwork__placeholder" aria-hidden="true">
          <Disc3 size={32} strokeWidth={1.2} />
        </div>
      )}
    </div>
  )
}
