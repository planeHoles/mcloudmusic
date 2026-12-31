import { useCallback, useEffect, useRef, useState } from 'react'
import { Disc3, LoaderCircle, Search, Sparkles, X } from 'lucide-react'
import { getAlbums, searchLibrary } from '../api'
import { usePlayer } from '../player/PlayerContext'
import type { Album, AlbumListPayload, SearchPayload } from '../types'
import { AlbumCard } from './AlbumCard'
import { Artwork } from './Artwork'
import { TrackRow } from './TrackRow'

interface ExploreViewProps {
  query: string
  setQuery: (query: string) => void
  suggestions: string[]
  onOpenAlbum: (album: Album) => void
}

export function ExploreView({ query, setQuery, suggestions, onOpenAlbum }: ExploreViewProps) {
  const player = usePlayer()
  const trimmed = query.trim()
  const [results, setResults] = useState<SearchPayload | null>(null)
  const [searching, setSearching] = useState(false)
  const [searchError, setSearchError] = useState<string | null>(null)
  const [searchNonce, setSearchNonce] = useState(0)
  const [albums, setAlbums] = useState<Album[]>([])
  const [hasMore, setHasMore] = useState(true)
  const [loadingAlbums, setLoadingAlbums] = useState(false)
  const [albumError, setAlbumError] = useState<string | null>(null)
  const albumsRef = useRef<Album[]>([])
  albumsRef.current = albums

  useEffect(() => {
    let active = true
    setLoadingAlbums(true)
    getAlbums(0, 24)
      .then((payload: AlbumListPayload) => {
        if (!active) return
        setAlbums(payload.albums)
        setHasMore(payload.hasMore)
        setAlbumError(null)
      })
      .catch((error: unknown) => {
        if (active) setAlbumError(error instanceof Error ? error.message : '专辑加载失败')
      })
      .finally(() => {
        if (active) setLoadingAlbums(false)
      })
    return () => { active = false }
  }, [])

  const loadMoreAlbums = useCallback(async () => {
    if (loadingAlbums || !hasMore) return
    setLoadingAlbums(true)
    try {
      const payload = await getAlbums(albumsRef.current.length, 24)
      setAlbums((previous) => {
        const seen = new Set(previous.map((album) => album.id))
        return [...previous, ...payload.albums.filter((album) => !seen.has(album.id))]
      })
      setHasMore(payload.hasMore)
      setAlbumError(null)
    } catch (error) {
      setAlbumError(error instanceof Error ? error.message : '专辑加载失败')
    } finally {
      setLoadingAlbums(false)
    }
  }, [hasMore, loadingAlbums])

  useEffect(() => {
    if (!trimmed) {
      setResults(null)
      setSearchError(null)
      setSearching(false)
      return
    }
    let active = true
    const controller = new AbortController()
    setResults(null)
    setSearchError(null)
    setSearching(true)
    const timer = window.setTimeout(async () => {
      try {
        const payload = await searchLibrary(trimmed, controller.signal)
        if (!active) return
        setResults(payload)
        setSearchError(null)
      } catch (error) {
        if (!active) return
        if (error instanceof DOMException && error.name === 'AbortError') return
        setSearchError(error instanceof Error ? error.message : '搜索失败')
        setResults(null)
      } finally {
        if (active) setSearching(false)
      }
    }, 280)
    return () => {
      active = false
      controller.abort()
      window.clearTimeout(timer)
    }
  }, [trimmed, searchNonce])

  const hasResults = Boolean(results && (results.songs.length || results.albums.length || results.artists.length))

  return (
    <div className="view explore-view">
      <header className="view-heading">
        <p className="eyebrow">YOUR CLOUD, UNBOXED</p>
        <h1>探索云端曲库</h1>
        <p className="view-heading__lede">每一张封面背后，都是你留在 Mac mini 上的声音。</p>
      </header>

      <div className="search-box">
        <Search size={20} aria-hidden="true" />
        <input
          type="search"
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder="搜索歌曲、专辑、艺术家"
          aria-label="搜索歌曲、专辑、艺术家"
          autoComplete="off"
          spellCheck={false}
        />
        {searching ? (
          <LoaderCircle size={18} className="spin search-box__status" />
        ) : query ? (
          <button type="button" className="search-box__clear" onClick={() => setQuery('')} aria-label="清空搜索">
            <X size={17} />
          </button>
        ) : null}
      </div>

      {!trimmed && (
        <>
          {suggestions.length > 0 && (
            <div className="quick-searches">
              <span className="quick-searches__label"><Sparkles size={14} /> 从这里开始</span>
              <div className="quick-searches__list">
                {suggestions.slice(0, 6).map((name) => (
                  <button type="button" key={name} className="chip chip--soft" onClick={() => setQuery(name)}>
                    {name}
                  </button>
                ))}
              </div>
            </div>
          )}

          <section className="explore-albums" aria-labelledby="all-albums-title">
            <div className="section-heading">
              <div>
                <p className="eyebrow">A–Z · THE WHOLE COLLECTION</p>
                <h2 id="all-albums-title">全部专辑</h2>
              </div>
              <span className="section-heading__count">{albums.length} 张已载入</span>
            </div>
            {albumError && (
              <div className="inline-error">
                {albumError}
                <button type="button" className="text-button" onClick={() => void loadMoreAlbums()}>重试</button>
              </div>
            )}
            <div className="album-grid">
              {albums.map((album) => <AlbumCard album={album} onOpen={onOpenAlbum} key={album.id} />)}
              {loadingAlbums && albums.length === 0 && [0, 1, 2, 3, 4, 5].map((item) => (
                <div className="skeleton skeleton--album" key={item} />
              ))}
            </div>
            {hasMore && albums.length > 0 && (
              <div className="load-more">
                <button type="button" className="button button--ghost" onClick={() => void loadMoreAlbums()} disabled={loadingAlbums}>
                  {loadingAlbums ? <LoaderCircle size={17} className="spin" /> : <Disc3 size={17} />}
                  {loadingAlbums ? '正在翻唱片' : '再翻一页'}
                </button>
              </div>
            )}
          </section>
        </>
      )}

      {trimmed && (
        <section className="search-results" aria-live="polite">
          {searchError && (
            <div className="state-card state-card--small">
              <h2>搜索没有完成</h2>
              <p>{searchError}</p>
              <button type="button" className="button button--ghost" onClick={() => setSearchNonce((value) => value + 1)}>重试</button>
            </div>
          )}

          {!searchError && !searching && !hasResults && results && (
            <div className="empty-state">
              <div className="empty-state__art"><Disc3 size={32} strokeWidth={1.2} /></div>
              <p className="eyebrow">NOTHING ON THIS GROOVE</p>
              <h2>没有找到「{trimmed}」</h2>
              <p>换一个关键词，或试试艺术家、专辑名的一部分。</p>
            </div>
          )}

          {!searchError && searching && !results && (
            <div className="searching-state"><LoaderCircle size={22} className="spin" /> 正在翻找你的云端唱片架…</div>
          )}

          {hasResults && results && (
            <>
              <div className="search-summary">
                <p className="eyebrow">SEARCH RESULTS</p>
                <p>「{trimmed}」 · {results.songs.length + results.albums.length + results.artists.length} 个匹配</p>
              </div>

              {results.artists.length > 0 && (
                <section className="result-group" aria-labelledby="artist-results-title">
                  <h2 id="artist-results-title">艺术家</h2>
                  <div className="artist-row artist-row--compact" role="list">
                    {results.artists.map((artist) => (
                      <button
                        type="button"
                        role="listitem"
                        className="artist-bubble"
                        key={artist.id}
                        onClick={() => setQuery(artist.name)}
                      >
                        <Artwork coverArt={artist.coverArt} alt="" size={200} className="artist-bubble__art" />
                        <span className="artist-bubble__name">{artist.name}</span>
                      </button>
                    ))}
                  </div>
                </section>
              )}

              {results.albums.length > 0 && (
                <section className="result-group" aria-labelledby="album-results-title">
                  <h2 id="album-results-title">专辑</h2>
                  <div className="album-grid album-grid--search">
                    {results.albums.map((album) => <AlbumCard album={album} onOpen={onOpenAlbum} key={album.id} />)}
                  </div>
                </section>
              )}

              {results.songs.length > 0 && (
                <section className="result-group" aria-labelledby="song-results-title">
                  <div className="result-group__heading">
                    <h2 id="song-results-title">歌曲</h2>
                    <button type="button" className="text-button" onClick={() => player.playSongs(results.songs, 0)}>
                      播放全部 {results.songs.length} 首
                    </button>
                  </div>
                  <div className="track-list">
                    {results.songs.map((song, index) => (
                      <TrackRow
                        key={`${song.id}-${index}`}
                        song={song}
                        onPlay={() => player.playSongs(results.songs, index)}
                      />
                    ))}
                  </div>
                </section>
              )}
            </>
          )}
        </section>
      )}
    </div>
  )
}
