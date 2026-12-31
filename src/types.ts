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

export interface HomePayload {
  featured: { album: Album | null; songs: Song[] }
  recent: Album[]
  randomTracks: Song[]
  artists: Artist[]
  genres: Array<{ name: string; songCount: number; albumCount: number }>
  generatedAt: string
}

export interface HealthPayload {
  ok: boolean
  app: { name: string; version: string }
  navidrome: { ok: boolean; version: string | null; latencyMs: number | null; error?: string }
  tailscale: { state: string; online: boolean; hostname: string | null; version: string | null }
  library: { songs: number; albums: number; artists: number } | null
  serverTime: string
}

export interface SearchPayload {
  query: string
  songs: Song[]
  albums: Album[]
  artists: Artist[]
}

export interface AlbumPayload {
  album: Album
  songs: Song[]
}

export interface AlbumListPayload {
  albums: Album[]
  offset: number
  size: number
  hasMore: boolean
}
