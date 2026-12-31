import { LoaderCircle, Pause, Play } from 'lucide-react'
import { usePlayer } from '../player/PlayerContext'
import { Artwork } from './Artwork'

export function MiniPlayer({ onOpen }: { onOpen: () => void }) {
  const player = usePlayer()
  const current = player.current
  if (!current) return null
  const total = player.duration || current.duration || 0
  const percent = total > 0 ? Math.min(100, (player.currentTime / total) * 100) : 0

  return (
    <div
      className="mini-player"
      role="button"
      tabIndex={0}
      onClick={onOpen}
      onKeyDown={(event) => {
        if (event.key === 'Enter' || event.key === ' ') {
          event.preventDefault()
          onOpen()
        }
      }}
      aria-label={`打开正在播放：${current.title}`}
    >
      <div className="mini-player__progress" aria-hidden="true"><span style={{ width: `${percent}%` }} /></div>
      <Artwork coverArt={current.coverArt} alt="" size={120} className="mini-player__cover" />
      <div className="mini-player__copy">
        <strong>{current.title}</strong>
        <span>{current.artist}</span>
      </div>
      <button
        type="button"
        className="mini-player__toggle"
        onClick={(event) => { event.stopPropagation(); player.togglePlay() }}
        aria-label={player.isPlaying ? '暂停' : '播放'}
      >
        {player.buffering ? <LoaderCircle size={21} className="spin" /> : player.isPlaying ? <Pause size={21} fill="currentColor" strokeWidth={0} /> : <Play size={21} fill="currentColor" strokeWidth={0} />}
      </button>
    </div>
  )
}
