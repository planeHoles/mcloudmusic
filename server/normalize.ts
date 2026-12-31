export interface Song {
  id: string
  title: string
  artist: string
  album: string
  albumId: string
  artistId: string
  coverArt: string | null
  duration: number
  year: number | null
  genre: string | null
  track: number | null
  disc: number | null
  suffix: string | null
  bitRate: number | null
  starred: boolean
}

export interface Album {
  id: string
  name: string
  artist: string
  artistId: string
  coverArt: string | null
  songCount: number
  duration: number
  year: number | null
  genre: string | null
}

export interface Artist {
  id: string
  name: string
  coverArt: string | null
  albumCount: number
}

type Raw = Record<string, any>

const text = (value: unknown): string => (typeof value === 'string' ? value : '')
const numberOrNull = (value: unknown): number | null => {
  const n = Number(value)
  return Number.isFinite(n) && value !== undefined && value !== null && value !== '' ? n : null
}

export function normalizeSong(raw: Raw): Song {
  return {
    id: text(raw.id),
    title: text(raw.title) || '未命名歌曲',
    artist: text(raw.artist) || text(raw.displayArtist) || '未知艺术家',
    album: text(raw.album) || '未知专辑',
    albumId: text(raw.albumId),
    artistId: text(raw.artistId),
    coverArt: text(raw.coverArt) || null,
    duration: numberOrNull(raw.duration) ?? 0,
    year: numberOrNull(raw.year),
    genre: text(raw.genre) || null,
    track: numberOrNull(raw.track),
    disc: numberOrNull(raw.discNumber),
    suffix: text(raw.suffix) || null,
    bitRate: numberOrNull(raw.bitRate),
    starred: Boolean(raw.starred),
  }
}

export function normalizeAlbum(raw: Raw): Album {
  return {
    id: text(raw.id),
    name: text(raw.name) || '未命名专辑',
    artist: text(raw.artist) || text(raw.displayArtist) || '未知艺术家',
    artistId: text(raw.artistId),
    coverArt: text(raw.coverArt) || text(raw.coverArtId) || null,
    songCount: numberOrNull(raw.songCount) ?? 0,
    duration: numberOrNull(raw.duration) ?? 0,
    year: numberOrNull(raw.year),
    genre: text(raw.genre) || null,
  }
}

export function normalizeArtist(raw: Raw): Artist {
  return {
    id: text(raw.id),
    name: text(raw.name) || '未知艺术家',
    coverArt: text(raw.coverArt) || null,
    albumCount: numberOrNull(raw.albumCount) ?? 0,
  }
}

export function flattenArtists(raw: Raw): Artist[] {
  const indexes: Raw[] = raw?.artists?.index ?? []
  const artists: Raw[] = indexes.flatMap((index) => index.artist ?? [])
  return artists.map(normalizeArtist)
}

export function formatDuration(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds <= 0) return '0:00'
  const total = Math.floor(seconds)
  return `${Math.floor(total / 60)}:${String(total % 60).padStart(2, '0')}`
}
