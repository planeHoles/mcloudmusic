import { useEffect, useState } from 'react'
import { ChevronDown, Heart, ListMusic, Signal, Trash2, X } from 'lucide-react'
import { coverUrl, formatDuration } from '../api'
import { usePlayer } from '../player/PlayerContext'
import { Artwork } from './Artwork'
import { ProgressBar, TransportControls } from './NowPlayingShared'

export function NowPlayingSheet({ onClose }: { onClose: () => void }) {
  const player = usePlayer()
  const [queueOpen, setQueueOpen] = useState(false)
  const current = player.current

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return
      if (queueOpen) setQueueOpen(false)
      else onClose()
    }
    window.addEventListener('keydown', onKey)
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      window.removeEventListener('keydown', onKey)
      document.body.style.overflow = previousOverflow
    }
  }, [onClose, queueOpen])

  if (!current) return null
  const cover = coverUrl(current.coverArt, 1000)
  const favorite = player.isFavorite(current.id)
  const quality = [current.suffix?.toUpperCase(), current.bitRate ? `${current.bitRate} kbps` : null].filter(Boolean).join(' · ')

  return (
    <div className="now-playing-sheet" role="dialog" aria-modal="true" aria-label="正在播放">
      <div
        className="now-playing-sheet__backdrop"
        style={cover ? { backgroundImage: `url(${cover})` } : undefined}
        aria-hidden="true"
      />
      <div className="now-playing-sheet__veil" aria-hidden="true" />
      <div className="now-playing-sheet__inner">
        <header className="np-header">
          <button type="button" className="icon-button icon-button--glass" onClick={onClose} aria-label="收起播放器">
            <ChevronDown size={22} />
          </button>
          <div className="np-header__title">
            <span className="eyebrow">NOW PLAYING</span>
            <small>PRIVATE STREAM FROM MAC MINI</small>
          </div>
          <button
            type="button"
            className={`icon-button icon-button--glass ${queueOpen ? 'is-active' : ''}`}
            onClick={() => setQueueOpen((open) => !open)}
            aria-label={`播放队列，共 ${player.queue.length} 首`}
            aria-expanded={queueOpen}
          >
            <ListMusic size={20} />
            <span className="icon-button__badge">{player.queue.length}</span>
          </button>
        </header>

        <div className="np-body">
          <div className={`np-art-wrap ${player.isPlaying ? 'is-playing' : ''}`}>
            <div className="np-art-glow" aria-hidden="true" />
            <Artwork coverArt={current.coverArt} alt={`${current.title} 封面`} size={1000} className="np-art" eager />
          </div>

          <div className="np-meta">
            <div className="np-meta__copy">
              <p className="eyebrow">{current.genre ? `${current.genre} · FROM YOUR CLOUD` : 'FROM YOUR CLOUD'}</p>
              <h1>{current.title}</h1>
              <p className="np-meta__artist">{current.artist}</p>
              {current.album && <p className="np-meta__album">{current.album}{current.year ? ` · ${current.year}` : ''}</p>}
            </div>
            <button
              type="button"
              className={`favorite-button ${favorite ? 'is-favorite' : ''}`}
              onClick={() => player.toggleFavorite(current)}
              aria-label={favorite ? '取消收藏' : '收藏这首歌'}
              aria-pressed={favorite}
            >
              <Heart size={22} fill={favorite ? 'currentColor' : 'none'} />
            </button>
          </div>

          <ProgressBar />
          <TransportControls />

          {player.playbackError && <p className="np-error" role="alert">{player.playbackError}</p>}

          <div className="np-foot">
            <span className="np-device"><Signal size={14} /> Tailscale · Mac mini</span>
            <span className="np-quality">{quality || 'CLOUD STREAM'}</span>
          </div>
        </div>

        {queueOpen && (
          <div className="queue-drawer" role="dialog" aria-label="播放队列">
            <div className="queue-drawer__handle" aria-hidden="true" />
            <header className="queue-drawer__head">
              <div>
                <p className="eyebrow">UP NEXT</p>
                <h2>播放队列 <span>{player.queue.length} 首</span></h2>
              </div>
              <div className="queue-drawer__actions">
                <button
                  type="button"
                  className="icon-button"
                  onClick={() => { player.clearQueue(); onClose() }}
                  aria-label="清空播放队列"
                >
                  <Trash2 size={18} />
                </button>
                <button type="button" className="icon-button" onClick={() => setQueueOpen(false)} aria-label="关闭队列">
                  <X size={20} />
                </button>
              </div>
            </header>
            <div className="queue-drawer__list">
              {player.queue.map((song, index) => {
                const active = index === player.index
                return (
                  <button
                    type="button"
                    key={`${song.id}-${index}`}
                    className={`queue-item ${active ? 'is-active' : ''}`}
                    onClick={() => { player.playAt(index); setQueueOpen(false) }}
                  >
                    <span className="queue-item__index">{active ? <span className="eq-bars" aria-hidden="true"><i /><i /><i /></span> : String(index + 1).padStart(2, '0')}</span>
                    <Artwork coverArt={song.coverArt} alt="" size={100} className="queue-item__cover" />
                    <span className="queue-item__copy">
                      <strong>{song.title}</strong>
                      <small>{song.artist}</small>
                    </span>
                    <span className="queue-item__duration">{formatDuration(song.duration)}</span>
                  </button>
                )
              })}
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
