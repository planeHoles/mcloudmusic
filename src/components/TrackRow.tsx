import { AudioLines, Heart } from 'lucide-react'
import { formatDuration } from '../api'
import { usePlayer } from '../player/PlayerContext'
import type { Song } from '../types'
import { Artwork } from './Artwork'

interface TrackRowProps {
  song: Song
  number?: number
  showCover?: boolean
  showAlbum?: boolean
  onPlay: () => void
}

export function TrackRow({ song, number, showCover = true, showAlbum = true, onPlay }: TrackRowProps) {
  const player = usePlayer()
  const active = player.current?.id === song.id
  const favorite = player.isFavorite(song.id)
  return (
    <div className={`track-row ${active ? 'is-active' : ''}`}>
      <button type="button" className="track-row__hit" onClick={onPlay} aria-label={`播放 ${song.title}`}>
        {number !== undefined && (
          <span className="track-row__number" aria-hidden="true">
            {active && player.isPlaying ? <AudioLines size={16} /> : String(number).padStart(2, '0')}
          </span>
        )}
        {showCover && <Artwork coverArt={song.coverArt} alt="" size={120} className="track-row__cover" />}
        <span className="track-row__main">
          <span className="track-row__title">{song.title}</span>
          <span className="track-row__meta">
            {song.artist}
            {showAlbum && song.album ? ` · ${song.album}` : ''}
          </span>
        </span>
        <span className="track-row__duration">{formatDuration(song.duration)}</span>
      </button>
      <button
        type="button"
        className={`icon-button track-row__heart ${favorite ? 'is-favorite' : ''}`}
        onClick={() => player.toggleFavorite(song)}
        aria-label={favorite ? `取消收藏 ${song.title}` : `收藏 ${song.title}`}
        aria-pressed={favorite}
      >
        <Heart size={16} fill={favorite ? 'currentColor' : 'none'} />
      </button>
    </div>
  )
}
