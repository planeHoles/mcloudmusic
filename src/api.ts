import type { Album, AlbumListPayload, AlbumPayload, HealthPayload, HomePayload, SearchPayload, Song } from './types'

export class ApiError extends Error {
  constructor(public status: number, message: string, public code = 'API') {
    super(message)
    this.name = 'ApiError'
  }
}

export async function apiGet<T>(path: string, signal?: AbortSignal): Promise<T> {
  let response: Response
  try {
    response = await fetch(path, { signal, headers: { Accept: 'application/json' } })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new ApiError(0, '无法连接 mcloudmusic 服务', 'NETWORK')
  }
  let payload: any = null
  try {
    payload = await response.json()
  } catch {
    // A proxy or tunnel can return an HTML error page instead of JSON.
  }
  if (!response.ok) {
    throw new ApiError(response.status, payload?.error?.message ?? `请求失败（HTTP ${response.status}）`, payload?.error?.code)
  }
  return payload as T
}

export function coverUrl(coverArt: string | null | undefined, size = 600): string | null {
  if (!coverArt) return null
  return `/api/cover/${encodeURIComponent(coverArt)}?size=${size}`
}

export function streamUrl(songId: string): string {
  return `/api/stream/${encodeURIComponent(songId)}`
}

export const getHome = () => apiGet<HomePayload>('/api/home')
export const getHealth = () => apiGet<HealthPayload>('/api/health')
export const searchLibrary = (query: string, signal?: AbortSignal) =>
  apiGet<SearchPayload>(`/api/search?q=${encodeURIComponent(query)}`, signal)
export const getAlbum = (id: string) => apiGet<AlbumPayload>(`/api/album/${encodeURIComponent(id)}`)
export const getAlbums = (offset = 0, size = 24, type = 'alphabeticalByName') =>
  apiGet<AlbumListPayload>(`/api/albums?offset=${offset}&size=${size}&type=${type}`)

export function formatDuration(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds <= 0) return '0:00'
  const total = Math.floor(seconds)
  return `${Math.floor(total / 60)}:${String(total % 60).padStart(2, '0')}`
}

export function formatTotalDuration(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds <= 0) return '0 分钟'
  const minutes = Math.round(seconds / 60)
  if (minutes < 60) return `${minutes} 分钟`
  return `${Math.floor(minutes / 60)} 小时 ${minutes % 60} 分`
}

export function formatCount(value: number): string {
  return new Intl.NumberFormat('zh-CN').format(value)
}

export function songMeta(song: Song): string {
  const bits = [song.album, song.year ? String(song.year) : null].filter(Boolean)
  return bits.join(' · ')
}

export function albumById(album: Album): string {
  return album.id
}
