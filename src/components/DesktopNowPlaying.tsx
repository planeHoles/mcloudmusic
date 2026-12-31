import { Heart, ListMusic, Signal } from 'lucide-react'
import { coverUrl, formatDuration } from '../api'
import { usePlayer } from '../player/PlayerContext'
import { Artwork } from './Artwork'
import { OrbitMark } from './Brand'
import { ProgressBar, TransportControls } from './NowPlayingShared'

export function DesktopNowPlaying() {
  const player = usePlayer()
  const current = player.current

  if (!current) {
    return (
      <aside className="desktop-player" aria-label="播放器">
        <div className="panel-empty">
          <div className="panel-empty__mark"><OrbitMark size={54} /></div>
          <p className="eyebrow">YOUR PRIVATE STAGE</p>
          <h2>让第一首歌，<br />从云端落下。</h2>
          <p className="panel-empty__lede">从首页挑一张专辑，或交给随机漫游。声音会从 Mac mini 沿着 Tailscale 私网，直接流进这里。</p>
          <div className="panel-empty__line" aria-hidden="true" />
          <span className="panel-empty__hint"><Signal size={14} /> Tailscale · Mac mini</span>
        </div>
      </aside>
    )
  }

  const favorite = player.isFavorite(current.id)
  const cover = coverUrl(current.coverArt, 300)
  const quality = [current.suffix?.toUpperCase(), current.bitRate ? `${current.bitRate} kbps` : null].filter(Boolean).join(' · ')
  const upcoming = player.queue.slice(player.index + 1, player.index + 7)

  return (
    <aside className="desktop-player" aria-label="播放器">
      <div className="panel-player">
        {cover && <div className="panel-player__ambient" style={{ backgroundImage: `url(${cover})` }} aria-hidden="true" />}
        <div className="panel-player__content">
          <header className="panel-player__head">
            <div>
              <p className="eyebrow">NOW PLAYING</p>
              <span className="panel-player__source">PRIVATE STREAM</span>
            </div>
            <button
              type="button"
              className={`favorite-button favorite-button--small ${favorite ? 'is-favorite' : ''}`}
              onClick={() => player.toggleFavorite(current)}
              aria-label={favorite ? '取消收藏' : '收藏这首歌'}
              aria-pressed={favorite}
            >
              <Heart size={19} fill={favorite ? 'currentColor' : 'none'} />
            </button>
          </header>
          <div className={`panel-art-wrap ${player.isPlaying ? 'is-playing' : ''}`}>
            <Artwork coverArt={current.coverArt} alt={`${current.title} 封面`} size={800} className="panel-art" eager />
          </div>
          <div className="panel-meta">
            <h2>{current.title}</h2>
            <p>{current.artist}</p>
            <small>{current.album}{current.year ? ` · ${current.year}` : ''}</small>
          </div>
          <ProgressBar />
          <TransportControls />
          {player.playbackError && <p className="np-error" role="alert">{player.playbackError}</p>}
          <div className="panel-device">
            <span><Signal size={14} /> Tailscale · Mac mini</span>
            <span>{quality || 'CLOUD STREAM'}</span>
          </div>
          <div className="panel-queue">
            <header>
              <span><ListMusic size={15} /> 接下来</span>
              <small>{upcoming.length ? `${upcoming.length} 首` : '队列已到尽头'}</small>
            </header>
            {upcoming.length > 0 ? (
              <div className="panel-queue__list">
                {upcoming.map((song, offset) => (
                  <button
                    type="button"
                    key={`${song.id}-${offset}`}
                    className="panel-queue__item"
                    onClick={() => player.playAt(player.index + 1 + offset)}
                  >
                    <Artwork coverArt={song.coverArt} alt="" size={80} className="panel-queue__cover" />
                    <span><strong>{song.title}</strong><small>{song.artist}</small></span>
                    <small>{formatDuration(song.duration)}</small>
                  </button>
                ))}
              </div>
            ) : (
              <p className="panel-queue__empty">这一面唱完，就回到第一首。</p>
            )}
          </div>
        </div>
      </div>
    </aside>
  )
}
