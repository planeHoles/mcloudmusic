import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { coverUrl, streamUrl } from '../api'
import type { Song } from '../types'

export type RepeatMode = 'off' | 'all' | 'one'

interface PlayerValue {
  queue: Song[]
  index: number
  current: Song | null
  isPlaying: boolean
  buffering: boolean
  currentTime: number
  duration: number
  shuffle: boolean
  repeat: RepeatMode
  playbackError: string | null
  favorites: Song[]
  recent: Song[]
  playSongs: (songs: Song[], startIndex?: number) => void
  playAt: (index: number) => void
  togglePlay: () => void
  next: () => void
  previous: () => void
  seek: (seconds: number) => void
  toggleShuffle: () => void
  cycleRepeat: () => void
  toggleFavorite: (song?: Song | null) => void
  isFavorite: (songId: string) => boolean
  clearQueue: () => void
}

const PlayerContext = createContext<PlayerValue | null>(null)
const STORAGE_PREFIX = 'mcloudmusic:v1:'

function loadStored<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(STORAGE_PREFIX + key)
    return raw ? (JSON.parse(raw) as T) : fallback
  } catch {
    return fallback
  }
}

function saveStored(key: string, value: unknown): void {
  try {
    window.localStorage.setItem(STORAGE_PREFIX + key, JSON.stringify(value))
  } catch {
    // Private mode or a full quota must not stop playback.
  }
}

function playFailureMessage(error: unknown): string {
  if (error instanceof DOMException && error.name === 'AbortError') return ''
  if (error instanceof DOMException && error.name === 'NotAllowedError') return '浏览器阻止了自动播放，请再点一次播放按钮'
  return '播放启动失败，请检查网络后再试'
}

export function PlayerProvider({ children }: { children: ReactNode }) {
  const [queue, setQueue] = useState<Song[]>(() => {
    const stored = loadStored<Song[]>('queue', [])
    return Array.isArray(stored) ? stored.filter((song) => song && typeof song.id === 'string') : []
  })
  const [index, setIndex] = useState<number>(() => Math.max(0, Number(loadStored('index', 0)) || 0))
  const [isPlaying, setIsPlaying] = useState(false)
  const [buffering, setBuffering] = useState(false)
  const [currentTime, setCurrentTime] = useState(0)
  const [duration, setDuration] = useState(0)
  const [shuffle, setShuffle] = useState<boolean>(() => Boolean(loadStored('shuffle', false)))
  const [repeat, setRepeat] = useState<RepeatMode>(() => {
    const stored = loadStored<string>('repeat', 'off')
    return stored === 'all' || stored === 'one' ? stored : 'off'
  })
  const [playbackError, setPlaybackError] = useState<string | null>(null)
  const [favorites, setFavorites] = useState<Song[]>(() => {
    const stored = loadStored<Song[]>('favorites', [])
    return Array.isArray(stored) ? stored : []
  })
  const [recent, setRecent] = useState<Song[]>(() => {
    const stored = loadStored<Song[]>('recent', [])
    return Array.isArray(stored) ? stored : []
  })

  const safeIndex = queue.length ? Math.min(index, queue.length - 1) : 0
  const current = queue[safeIndex] ?? null

  const audioRef = useRef<HTMLAudioElement | null>(null)
  const autoPlayRef = useRef(false)
  const endedRef = useRef<() => void>(() => {})
  const queueRef = useRef(queue)
  const indexRef = useRef(safeIndex)
  const currentRef = useRef(current)
  const shuffleRef = useRef(shuffle)
  const repeatRef = useRef(repeat)
  queueRef.current = queue
  indexRef.current = safeIndex
  currentRef.current = current
  shuffleRef.current = shuffle
  repeatRef.current = repeat

  useEffect(() => {
    saveStored('queue', queue)
    saveStored('index', safeIndex)
  }, [queue, safeIndex])
  useEffect(() => saveStored('shuffle', shuffle), [shuffle])
  useEffect(() => saveStored('repeat', repeat), [repeat])
  useEffect(() => saveStored('favorites', favorites), [favorites])
  useEffect(() => saveStored('recent', recent), [recent])

  useEffect(() => {
    const audio = new Audio()
    audio.preload = 'metadata'
    audioRef.current = audio
    const onTime = () => setCurrentTime(Number.isFinite(audio.currentTime) ? audio.currentTime : 0)
    const onMetadata = () => {
      if (Number.isFinite(audio.duration) && audio.duration > 0) setDuration(audio.duration)
    }
    const onPlay = () => {
      setIsPlaying(true)
      setPlaybackError(null)
      const song = currentRef.current
      if (song) setRecent((previous) => [song, ...previous.filter((item) => item.id !== song.id)].slice(0, 24))
    }
    const onPause = () => {
      setIsPlaying(false)
      setBuffering(false)
    }
    const onWaiting = () => setBuffering(true)
    const onPlaying = () => {
      setBuffering(false)
      setIsPlaying(true)
    }
    const onCanPlay = () => setBuffering(false)
    const onEnded = () => endedRef.current()
    const onError = () => {
      setBuffering(false)
      setIsPlaying(false)
      setPlaybackError(
        audio.error?.code === 4
          ? '当前浏览器不支持这首歌的音频编码'
          : '音频流中断，请确认 Mac mini 在线后再试',
      )
    }
    audio.addEventListener('timeupdate', onTime)
    audio.addEventListener('loadedmetadata', onMetadata)
    audio.addEventListener('durationchange', onMetadata)
    audio.addEventListener('play', onPlay)
    audio.addEventListener('pause', onPause)
    audio.addEventListener('waiting', onWaiting)
    audio.addEventListener('playing', onPlaying)
    audio.addEventListener('canplay', onCanPlay)
    audio.addEventListener('ended', onEnded)
    audio.addEventListener('error', onError)
    return () => {
      audio.pause()
      audio.removeAttribute('src')
      audio.load()
      audio.removeEventListener('timeupdate', onTime)
      audio.removeEventListener('loadedmetadata', onMetadata)
      audio.removeEventListener('durationchange', onMetadata)
      audio.removeEventListener('play', onPlay)
      audio.removeEventListener('pause', onPause)
      audio.removeEventListener('waiting', onWaiting)
      audio.removeEventListener('playing', onPlaying)
      audio.removeEventListener('canplay', onCanPlay)
      audio.removeEventListener('ended', onEnded)
      audio.removeEventListener('error', onError)
      audioRef.current = null
    }
  }, [])

  useEffect(() => {
    const audio = audioRef.current
    if (!audio) return
    if (!current) {
      audio.pause()
      audio.removeAttribute('src')
      audio.dataset.songId = ''
      setCurrentTime(0)
      setDuration(0)
      setIsPlaying(false)
      setBuffering(false)
      return
    }
    if (audio.dataset.songId !== current.id) {
      audio.dataset.songId = current.id
      audio.src = streamUrl(current.id)
      audio.load()
      setCurrentTime(0)
      setDuration(current.duration || 0)
      setPlaybackError(null)
      setBuffering(true)
    }
    if (autoPlayRef.current) {
      autoPlayRef.current = false
      void audio.play().catch((error: unknown) => {
        setBuffering(false)
        const message = playFailureMessage(error)
        if (message) setPlaybackError(message)
      })
    }
  }, [current?.id])

  const startAudio = useCallback(() => {
    const audio = audioRef.current
    if (!audio) return
    setPlaybackError(null)
    void audio.play().catch((error: unknown) => {
      setBuffering(false)
      const message = playFailureMessage(error)
      if (message) setPlaybackError(message)
    })
  }, [])

  const playSongs = useCallback((songs: Song[], startIndex = 0) => {
    if (!songs.length) return
    const nextIndex = Math.min(Math.max(0, startIndex), songs.length - 1)
    const target = songs[nextIndex]
    autoPlayRef.current = true
    setQueue(songs)
    setIndex(nextIndex)
    const audio = audioRef.current
    if (audio && currentRef.current?.id === target.id) {
      autoPlayRef.current = false
      audio.currentTime = 0
      startAudio()
    }
  }, [startAudio])

  const playAt = useCallback((targetIndex: number) => {
    const list = queueRef.current
    if (!list[targetIndex]) return
    if (targetIndex === indexRef.current) {
      startAudio()
      return
    }
    autoPlayRef.current = true
    setIndex(targetIndex)
  }, [startAudio])

  const togglePlay = useCallback(() => {
    const audio = audioRef.current
    if (!audio) return
    if (!currentRef.current) {
      const list = queueRef.current
      if (list.length) {
        autoPlayRef.current = true
        setIndex(indexRef.current)
        startAudio()
      }
      return
    }
    if (audio.paused) startAudio()
    else audio.pause()
  }, [startAudio])

  const goRelative = useCallback((direction: 1 | -1, fromEnded = false) => {
    const list = queueRef.current
    if (!list.length) return
    let target: number
    if (shuffleRef.current && list.length > 1) {
      do {
        target = Math.floor(Math.random() * list.length)
      } while (target === indexRef.current)
    } else {
      target = indexRef.current + direction
      if (target >= list.length) {
        if (fromEnded && repeatRef.current === 'off') {
          setIsPlaying(false)
          return
        }
        target = 0
      }
      if (target < 0) target = list.length - 1
    }
    const nextSong = list[target]
    if (nextSong.id === currentRef.current?.id) {
      const audio = audioRef.current
      if (audio) {
        audio.currentTime = 0
        startAudio()
      }
      return
    }
    autoPlayRef.current = true
    setIndex(target)
  }, [startAudio])

  const next = useCallback(() => goRelative(1), [goRelative])
  const previous = useCallback(() => {
    const audio = audioRef.current
    if (audio && audio.currentTime > 3) {
      audio.currentTime = 0
      setCurrentTime(0)
      return
    }
    goRelative(-1)
  }, [goRelative])

  endedRef.current = () => {
    const audio = audioRef.current
    if (repeatRef.current === 'one' && audio) {
      audio.currentTime = 0
      startAudio()
      return
    }
    goRelative(1, true)
  }

  const seek = useCallback((seconds: number) => {
    const audio = audioRef.current
    const total = Number.isFinite(audio?.duration) && audio && audio.duration > 0 ? audio.duration : duration
    if (!audio || !total) return
    const nextTime = Math.min(total, Math.max(0, seconds))
    audio.currentTime = nextTime
    setCurrentTime(nextTime)
  }, [duration])

  const toggleShuffle = useCallback(() => setShuffle((value) => !value), [])
  const cycleRepeat = useCallback(() => setRepeat((value) => (value === 'off' ? 'all' : value === 'all' ? 'one' : 'off')), [])
  const toggleFavorite = useCallback((song?: Song | null) => {
    const target = song ?? currentRef.current
    if (!target) return
    setFavorites((previous) =>
      previous.some((item) => item.id === target.id)
        ? previous.filter((item) => item.id !== target.id)
        : [target, ...previous],
    )
  }, [])
  const favoriteIds = useMemo(() => new Set(favorites.map((song) => song.id)), [favorites])
  const isFavorite = useCallback((songId: string) => favoriteIds.has(songId), [favoriteIds])
  const clearQueue = useCallback(() => {
    autoPlayRef.current = false
    setQueue([])
    setIndex(0)
    setPlaybackError(null)
  }, [])

  useEffect(() => {
    if (!('mediaSession' in navigator)) return
    if (current) {
      const artwork = coverUrl(current.coverArt, 512)
      navigator.mediaSession.metadata = new MediaMetadata({
        title: current.title,
        artist: current.artist,
        album: current.album,
        artwork: artwork ? [{ src: artwork, sizes: '512x512', type: 'image/jpeg' }] : [],
      })
    } else {
      navigator.mediaSession.metadata = null
    }
    navigator.mediaSession.playbackState = isPlaying ? 'playing' : 'paused'
  }, [current, isPlaying])

  useEffect(() => {
    if (!('mediaSession' in navigator)) return
    const session = navigator.mediaSession
    try {
      session.setActionHandler('play', () => startAudio())
      session.setActionHandler('pause', () => audioRef.current?.pause())
      session.setActionHandler('previoustrack', () => previous())
      session.setActionHandler('nexttrack', () => next())
      session.setActionHandler('seekto', (details) => {
        if (typeof details.seekTime === 'number') seek(details.seekTime)
      })
    } catch {
      // Older browsers expose mediaSession but not every action.
    }
    return () => {
      for (const action of ['play', 'pause', 'previoustrack', 'nexttrack', 'seekto'] as MediaSessionAction[]) {
        try {
          session.setActionHandler(action, null)
        } catch {
          // Ignore unsupported actions during cleanup.
        }
      }
    }
  }, [next, previous, seek, startAudio])

  useEffect(() => {
    if (!('mediaSession' in navigator) || !('setPositionState' in navigator.mediaSession)) return
    const total = Number.isFinite(duration) && duration > 0 ? duration : current?.duration ?? 0
    if (!total) return
    try {
      navigator.mediaSession.setPositionState({
        duration: total,
        playbackRate: 1,
        position: Math.min(Math.max(0, currentTime), total),
      })
    } catch {
      // Position state is best-effort.
    }
  }, [currentTime, duration, current?.duration])

  const value = useMemo<PlayerValue>(() => ({
    queue,
    index: safeIndex,
    current,
    isPlaying,
    buffering,
    currentTime,
    duration,
    shuffle,
    repeat,
    playbackError,
    favorites,
    recent,
    playSongs,
    playAt,
    togglePlay,
    next,
    previous,
    seek,
    toggleShuffle,
    cycleRepeat,
    toggleFavorite,
    isFavorite,
    clearQueue,
  }), [
    queue, safeIndex, current, isPlaying, buffering, currentTime, duration, shuffle, repeat,
    playbackError, favorites, recent, playSongs, playAt, togglePlay, next, previous, seek,
    toggleShuffle, cycleRepeat, toggleFavorite, isFavorite, clearQueue,
  ])

  return <PlayerContext.Provider value={value}>{children}</PlayerContext.Provider>
}

export function usePlayer(): PlayerValue {
  const value = useContext(PlayerContext)
  if (!value) throw new Error('usePlayer must be used inside PlayerProvider')
  return value
}
