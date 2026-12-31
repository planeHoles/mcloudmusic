import { ArrowRight, ArrowUpRight, Heart, Play, RefreshCw, Shuffle, Sparkles } from 'lucide-react'
import { formatCount, formatDuration } from '../api'
import type { Connectivity } from '../hooks/useConnectivity'
import { usePlayer } from '../player/PlayerContext'
import type { Album, HomePayload } from '../types'
import { AlbumCard } from './AlbumCard'
import { Artwork } from './Artwork'

interface HomeViewProps {
  home: HomePayload | null
  loading: boolean
  error: string | null
  connectivity: Connectivity
  onRetry: () => void
  onOpenAlbum: (album: Album) => void
  onSearch: (query: string) => void
}

function greetingFor(hour: number): string {
  if (hour < 5) return '夜深了'
  if (hour < 11) return '早上好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
}

function HomeSkeleton() {
  return (
    <div className="home-skeleton" aria-label="正在读取云端曲库" role="status">
      <div className="skeleton skeleton--title" />
      <div className="skeleton skeleton--subtitle" />
      <div className="skeleton skeleton--hero" />
      <div className="skeleton-row">
        {[0, 1, 2, 3].map((item) => <div className="skeleton skeleton--card" key={item} />)}
      </div>
    </div>
  )
}

export function HomeView({ home, loading, error, connectivity, onRetry, onOpenAlbum, onSearch }: HomeViewProps) {
  const player = usePlayer()
  const now = new Date()
  const dateLabel = new Intl.DateTimeFormat('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }).format(now)
  const featured = home?.featured.album ?? null
  const library = connectivity.health?.library

  return (
    <div className="view home-view">
      <header className="home-intro">
        <div>
          <p className="eyebrow">{dateLabel} · {greetingFor(now.getHours())}</p>
          <h1>今天，想听点什么？</h1>
          <p className="home-intro__lede">从你的云端曲库，挑一段刚刚好的声音。</p>
        </div>
        <button type="button" className="home-intro__search" onClick={() => onSearch('')} aria-label="搜索曲库">
          <span>搜索歌曲、专辑、艺术家</span>
          <ArrowRight size={18} />
        </button>
      </header>

      {loading && !home && <HomeSkeleton />}

      {!loading && error && !home && (
        <div className="state-card">
          <div className="state-card__icon"><Heart size={22} /></div>
          <h2>曲库暂时没有回应</h2>
          <p>{error}</p>
          <button type="button" className="button button--accent" onClick={onRetry}>
            <RefreshCw size={17} /> 再试一次
          </button>
        </div>
      )}

      {home && featured && (
        <>
          <section className="feature-card" aria-label={`今日精选：${featured.name}`}>
            <Artwork coverArt={featured.coverArt} alt={`${featured.name} 专辑封面`} size={1200} className="feature-card__art" eager />
            <div className="feature-card__shade" aria-hidden="true" />
            <div className="feature-card__top">
              <span className="chip chip--glass"><Sparkles size={13} /> 今日精选</span>
              <span className="feature-card__index">VOL. {String(now.getDate()).padStart(2, '0')}</span>
            </div>
            <div className="feature-card__bottom">
              <div className="feature-card__copy">
                <p className="feature-card__eyebrow">EDITOR&apos;S PICK · ALBUM</p>
                <h2>{featured.name}</h2>
                <p className="feature-card__meta">
                  {featured.artist} · {featured.songCount || home.featured.songs.length} 首
                  {featured.year ? ` · ${featured.year}` : ''}
                </p>
              </div>
              <div className="feature-card__actions">
                <button
                  type="button"
                  className="play-orb play-orb--hero"
                  onClick={() => player.playSongs(home.featured.songs.length ? home.featured.songs : [], 0)}
                  disabled={!home.featured.songs.length}
                  aria-label={`播放 ${featured.name}`}
                >
                  <Play size={24} fill="currentColor" strokeWidth={0} />
                </button>
                <button
                  type="button"
                  className="icon-button icon-button--glass"
                  onClick={() => onOpenAlbum(featured)}
                  aria-label={`查看 ${featured.name} 的曲目`}
                >
                  <ArrowUpRight size={20} />
                </button>
              </div>
            </div>
          </section>

          {library && (
            <section className="library-strip" aria-label="云端曲库规模">
              <div><strong>{formatCount(library.songs)}</strong><span>首歌曲</span></div>
              <i aria-hidden="true" />
              <div><strong>{formatCount(library.albums)}</strong><span>张专辑</span></div>
              <i aria-hidden="true" />
              <div><strong>{formatCount(library.artists)}</strong><span>位艺术家</span></div>
              <span className="library-strip__note">LIVE FROM MAC MINI</span>
            </section>
          )}

          <section className="shelf" aria-labelledby="flow-title">
            <div className="section-heading">
              <div>
                <p className="eyebrow">SHUFFLE RADIO</p>
                <h2 id="flow-title">为你流动</h2>
              </div>
              <button
                type="button"
                className="text-button"
                onClick={() => player.playSongs(home.randomTracks, Math.floor(Math.random() * home.randomTracks.length))}
                disabled={!home.randomTracks.length}
              >
                <Shuffle size={15} /> 随机播放
              </button>
            </div>
            <div className="track-tiles" role="list">
              {home.randomTracks.slice(0, 12).map((song, index) => {
                const active = player.current?.id === song.id
                return (
                  <button
                    type="button"
                    role="listitem"
                    className={`track-tile ${active ? 'is-active' : ''}`}
                    key={song.id}
                    onClick={() => player.playSongs(home.randomTracks, index)}
                    aria-label={`播放 ${song.title}，${song.artist}`}
                  >
                    <span className="track-tile__art">
                      <Artwork coverArt={song.coverArt} alt="" size={360} />
                      <span className="track-tile__play" aria-hidden="true"><Play size={17} fill="currentColor" strokeWidth={0} /></span>
                    </span>
                    <span className="track-tile__title">{song.title}</span>
                    <span className="track-tile__meta">{song.artist} · {formatDuration(song.duration)}</span>
                  </button>
                )
              })}
            </div>
          </section>

          <section className="shelf" aria-labelledby="recent-title">
            <div className="section-heading">
              <div>
                <p className="eyebrow">JUST LANDED</p>
                <h2 id="recent-title">最近入云</h2>
              </div>
              <button type="button" className="text-button" onClick={() => onSearch('')}>
                全部专辑 <ArrowRight size={15} />
              </button>
            </div>
            <div className="album-row" role="list">
              {home.recent.slice(0, 12).map((album) => (
                <div role="listitem" key={album.id}>
                  <AlbumCard album={album} onOpen={onOpenAlbum} />
                </div>
              ))}
            </div>
          </section>

          {home.artists.length > 0 && (
            <section className="shelf" aria-labelledby="artists-title">
              <div className="section-heading">
                <div>
                  <p className="eyebrow">YOUR CONSTELLATION</p>
                  <h2 id="artists-title">常听的声音</h2>
                </div>
              </div>
              <div className="artist-row" role="list">
                {home.artists.slice(0, 12).map((artist) => (
                  <button
                    type="button"
                    role="listitem"
                    className="artist-bubble"
                    key={artist.id}
                    onClick={() => onSearch(artist.name)}
                    aria-label={`查看 ${artist.name}`}
                  >
                    <Artwork coverArt={artist.coverArt} alt="" size={220} className="artist-bubble__art" />
                    <span className="artist-bubble__name">{artist.name}</span>
                    <span className="artist-bubble__meta">{artist.albumCount} 张专辑</span>
                  </button>
                ))}
              </div>
            </section>
          )}

          <footer className="home-footnote">
            <span className="home-footnote__line" aria-hidden="true" />
            曲库来自 Navidrome，经 Tailscale 私网送达你的 Mac mini
            <span className="home-footnote__line" aria-hidden="true" />
          </footer>
        </>
      )}
    </div>
  )
}
