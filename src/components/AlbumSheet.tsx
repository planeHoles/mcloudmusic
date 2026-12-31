import { useEffect, useState } from 'react'
import { LoaderCircle, Play, X } from 'lucide-react'
import { coverUrl, formatTotalDuration, getAlbum } from '../api'
import { usePlayer } from '../player/PlayerContext'
import type { AlbumPayload } from '../types'
import { Artwork } from './Artwork'
import { TrackRow } from './TrackRow'

export function AlbumSheet({ albumId, onClose }: { albumId: string; onClose: () => void }) {
  const player = usePlayer()
  const [data, setData] = useState<AlbumPayload | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    setLoading(true)
    setError(null)
    getAlbum(albumId)
      .then((payload) => {
        if (!active) return
        setData(payload)
      })
      .catch((cause: unknown) => {
        if (active) setError(cause instanceof Error ? cause.message : '专辑加载失败')
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [albumId, reload])

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKey)
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      window.removeEventListener('keydown', onKey)
      document.body.style.overflow = previousOverflow
    }
  }, [onClose])

  const album = data?.album
  const songs = data?.songs ?? []
  const ambient = coverUrl(album?.coverArt, 300)

  return (
    <div className="album-sheet" role="dialog" aria-modal="true" aria-label={album ? `专辑 ${album.name}` : '专辑详情'}>
      <button type="button" className="album-sheet__scrim" onClick={onClose} aria-label="关闭专辑详情" tabIndex={-1} />
      <div className="album-sheet__panel">
        <button type="button" className="icon-button icon-button--glass album-sheet__close" onClick={onClose} aria-label="关闭专辑详情">
          <X size={20} />
        </button>

        {loading && !data && (
          <div className="album-sheet__loading" role="status">
            <LoaderCircle size={24} className="spin" />
            正在翻开唱片封套…
          </div>
        )}

        {error && !data && (
          <div className="state-card state-card--small album-sheet__error">
            <h2>这张唱片暂时打不开</h2>
            <p>{error}</p>
            <button type="button" className="button button--ghost" onClick={() => setReload((value) => value + 1)}>重试</button>
          </div>
        )}

        {album && (
          <>
            <div className="album-sheet__hero">
              {ambient && <div className="album-sheet__ambient" style={{ backgroundImage: `url(${ambient})` }} aria-hidden="true" />}
              <Artwork coverArt={album.coverArt} alt={`${album.name} 封面`} size={800} className="album-sheet__cover" eager />
              <div className="album-sheet__meta">
                <p className="eyebrow">ALBUM{album.year ? ` · ${album.year}` : ''}</p>
                <h1>{album.name}</h1>
                <p className="album-sheet__artist">{album.artist}</p>
                <p className="album-sheet__facts">
                  {album.songCount || songs.length} 首 · {formatTotalDuration(album.duration)}
                  {album.genre ? ` · ${album.genre}` : ''}
                </p>
                <button
                  type="button"
                  className="button button--accent album-sheet__play"
                  onClick={() => player.playSongs(songs, 0)}
                  disabled={!songs.length}
                >
                  <Play size={18} fill="currentColor" strokeWidth={0} /> 播放整张
                </button>
              </div>
            </div>
            <div className="album-sheet__tracks">
              <header className="album-sheet__tracks-head">
                <span>曲目</span>
                <span>{songs.length} TRACKS</span>
              </header>
              {songs.length === 0 ? (
                <p className="empty-inline">这张专辑暂时没有可播放的曲目。</p>
              ) : (
                <div className="track-list">
                  {songs.map((song, index) => (
                    <TrackRow
                      key={song.id}
                      song={song}
                      number={index + 1}
                      showCover={false}
                      showAlbum={false}
                      onPlay={() => player.playSongs(songs, index)}
                    />
                  ))}
                </div>
              )}
            </div>
          </>
        )}
      </div>
    </div>
  )
}
