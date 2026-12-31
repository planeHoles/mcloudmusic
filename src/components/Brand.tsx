export function OrbitMark({ size = 34 }: { size?: number }) {
  return (
    <svg className="orbit-mark" width={size} height={size} viewBox="0 0 40 40" fill="none" aria-hidden="true">
      <circle cx="20" cy="20" r="5.4" fill="currentColor" />
      <ellipse cx="20" cy="20" rx="17" ry="7.4" transform="rotate(-30 20 20)" stroke="currentColor" strokeWidth="1.35" opacity="0.9" />
      <ellipse cx="20" cy="20" rx="17" ry="7.4" transform="rotate(32 20 20)" stroke="currentColor" strokeWidth="1.35" opacity="0.42" />
      <circle cx="34.2" cy="10.1" r="2.15" fill="currentColor" />
    </svg>
  )
}

export function Brand({ compact = false }: { compact?: boolean }) {
  return (
    <div className={`brand ${compact ? 'brand--compact' : ''}`} aria-label="mcloudmusic">
      <OrbitMark size={compact ? 28 : 36} />
      <div className="brand__word">
        mcloud<span className="brand__dot">.</span><span className="brand__suffix">music</span>
      </div>
    </div>
  )
}
