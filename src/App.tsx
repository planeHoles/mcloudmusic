import { useCallback, useEffect, useState, type CSSProperties } from 'react'
import { Compass, Home, LibraryBig, LoaderCircle } from 'lucide-react'
import { coverUrl, getHome } from './api'
import { AlbumSheet } from './components/AlbumSheet'
import { Brand } from './components/Brand'
import { DesktopNowPlaying } from './components/DesktopNowPlaying'
import { ExploreView } from './components/ExploreView'
import { HomeView } from './components/HomeView'
import { LibraryView } from './components/LibraryView'
import { MiniPlayer } from './components/MiniPlayer'
import { NetworkPill } from './components/NetworkPill'
import { NowPlayingSheet } from './components/NowPlayingSheet'
import { OfflineGate } from './components/OfflineGate'
import { useAccent } from './hooks/useAccent'
import { useConnectivity } from './hooks/useConnectivity'
import { usePlayer } from './player/PlayerContext'
import type { Album, HomePayload } from './types'

type Tab = 'home' | 'explore' | 'library'

const TABS: Array<{ id: Tab; label: string; icon: typeof Home }> = [
  { id: 'home', label: '首页', icon: Home },
  { id: 'explore', label: '探索', icon: Compass },
  { id: 'library', label: '我的', icon: LibraryBig },
]

export default function App() {
  const connectivity = useConnectivity()
  const player = usePlayer()
  const [tab, setTab] = useState<Tab>('home')
  const [home, setHome] = useState<HomePayload | null>(null)
  const [homeLoading, setHomeLoading] = useState(true)
  const [homeError, setHomeError] = useState<string | null>(null)
  const [exploreQuery, setExploreQuery] = useState('')
  const [albumId, setAlbumId] = useState<string | null>(null)
  const [nowPlayingOpen, setNowPlayingOpen] = useState(false)

  const loadHome = useCallback(async () => {
    setHomeLoading(true)
    try {
      const payload = await getHome()
      setHome(payload)
      setHomeError(null)
    } catch (error) {
      setHomeError(error instanceof Error ? error.message : '曲库加载失败')
    } finally {
      setHomeLoading(false)
    }
  }, [])

  useEffect(() => {
    if (connectivity.state === 'online') {
      void loadHome()
    } else if (connectivity.state === 'degraded') {
      setHomeLoading(false)
      setHomeError(connectivity.health?.navidrome.error ?? 'Navidrome 暂时没有回应')
    }
  }, [connectivity.state, connectivity.health?.navidrome.error, loadHome])

  useEffect(() => {
    if (!player.current && nowPlayingOpen) setNowPlayingOpen(false)
  }, [player.current, nowPlayingOpen])

  const accentImage = player.current?.coverArt
    ? coverUrl(player.current.coverArt, 300)
    : home?.featured.album?.coverArt
      ? coverUrl(home.featured.album.coverArt, 300)
      : null
  const accent = useAccent(accentImage)

  const openSearch = useCallback((query: string) => {
    setExploreQuery(query)
    setTab('explore')
  }, [])

  const openAlbum = useCallback((album: Album) => setAlbumId(album.id), [])

  if (connectivity.state === 'offline') {
    return <OfflineGate connectivity={connectivity} />
  }

  if (connectivity.state === 'checking' && !connectivity.health) {
    return (
      <div className="boot-screen" role="status" aria-label="正在连接 Mac mini">
        <Brand />
        <LoaderCircle size={20} className="spin" />
        <span>正在探测你的云端链路…</span>
      </div>
    )
  }

  const suggestions = home?.artists.map((artist) => artist.name) ?? []

  return (
    <div className="app-shell" style={{ '--accent': accent } as CSSProperties}>
      <div className="ambient" aria-hidden="true">
        <span className="ambient__orb ambient__orb--one" />
        <span className="ambient__orb ambient__orb--two" />
        <span className="ambient__grain" />
      </div>

      <aside className="rail">
        <Brand />
        <p className="rail__tagline">你的私人云端唱片室</p>
        <nav className="rail-nav" aria-label="主导航">
          {TABS.map((item) => {
            const Icon = item.icon
            return (
              <button
                type="button"
                key={item.id}
                className={`rail-nav__item ${tab === item.id ? 'is-active' : ''}`}
                onClick={() => setTab(item.id)}
                aria-current={tab === item.id ? 'page' : undefined}
              >
                <Icon size={19} />
                <span>{item.label}</span>
                {tab === item.id && <i aria-hidden="true" />}
              </button>
            )
          })}
        </nav>
        <div className="rail__spacer" />
        <div className="rail__link">
          <p className="eyebrow">PRIVATE LINK</p>
          <NetworkPill connectivity={connectivity} />
          {connectivity.health?.navidrome.latencyMs != null && (
            <p className="rail__latency">Navidrome 响应 {connectivity.health.navidrome.latencyMs} ms</p>
          )}
        </div>
        <p className="rail__version">mcloudmusic 0.1.0<br />Made for your Mac mini</p>
      </aside>

      <main className="main-column">
        <div className="mobile-topbar">
          <Brand compact />
          <NetworkPill connectivity={connectivity} />
        </div>
        {tab === 'home' && (
          <HomeView
            home={home}
            loading={homeLoading}
            error={homeError}
            connectivity={connectivity}
            onRetry={() => void loadHome()}
            onOpenAlbum={openAlbum}
            onSearch={openSearch}
          />
        )}
        {tab === 'explore' && (
          <ExploreView
            query={exploreQuery}
            setQuery={setExploreQuery}
            suggestions={suggestions}
            onOpenAlbum={openAlbum}
          />
        )}
        {tab === 'library' && (
          <LibraryView
            connectivity={connectivity}
            home={home}
            onExplore={() => openSearch('')}
          />
        )}
      </main>

      <DesktopNowPlaying />
      <MiniPlayer onOpen={() => setNowPlayingOpen(true)} />
      <nav className="mobile-nav" aria-label="主导航">
        {TABS.map((item) => {
          const Icon = item.icon
          return (
            <button
              type="button"
              key={item.id}
              className={`mobile-nav__item ${tab === item.id ? 'is-active' : ''}`}
              onClick={() => setTab(item.id)}
              aria-current={tab === item.id ? 'page' : undefined}
            >
              <span className="mobile-nav__icon"><Icon size={20} /></span>
              <span>{item.label}</span>
            </button>
          )
        })}
      </nav>

      {nowPlayingOpen && player.current && <NowPlayingSheet onClose={() => setNowPlayingOpen(false)} />}
      {albumId && <AlbumSheet albumId={albumId} onClose={() => setAlbumId(null)} />}
    </div>
  )
}
