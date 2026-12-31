import { Play } from 'lucide-react'
import type { Album } from '../types'
import { Artwork } from './Artwork'

export function AlbumCard({ album, onOpen }: { album: Album; onOpen: (album: Album) => void }) {
  return (
    <button type="button" className="album-card" onClick={() => onOpen(album)} aria-label={`打开专辑 ${album.name}`}>
      <div className="album-card__art">
        <Artwork coverArt={album.coverArt} alt={`${album.name} 封面`} size={420} />
        <span className="album-card__play" aria-hidden="true">
          <Play size={15} fill="currentColor" strokeWidth={0} />
        </span>
      </div>
      <span className="album-card__title">{album.name}</span>
      <span className="album-card__meta">{album.artist}</span>
    </button>
  )
}
