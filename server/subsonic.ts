import { createHash, randomBytes } from 'node:crypto'
import type { AppConfig } from './config.ts'
import {
  flattenArtists,
  normalizeAlbum,
  normalizeArtist,
  normalizePlainLyrics,
  normalizeSong,
  normalizeStructuredLyrics,
  type Album,
  type Artist,
  type Lyrics,
  type Song,
} from './normalize.ts'

type Json = Record<string, any>

export class SubsonicError extends Error {
  constructor(public code: number | string, message: string) {
    super(message)
    this.name = 'SubsonicError'
  }
}

export class SubsonicClient {
  private readonly baseUrl: string
  private readonly user: string
  private readonly password: string

  constructor(private readonly config: AppConfig) {
    this.baseUrl = config.navidromeUrl
    this.user = config.navidromeUser
    this.password = config.navidromePassword
  }

  private authParams(): Record<string, string> {
    const salt = randomBytes(6).toString('hex')
    const token = createHash('md5').update(this.password + salt).digest('hex')
    return { u: this.user, t: token, s: salt, v: '1.16.1', c: 'mcloudmusic', f: 'json' }
  }

  private buildUrl(endpoint: string, params: Record<string, string | number | undefined> = {}): URL {
    if (!this.user || !this.password) {
      throw new SubsonicError('CONFIG', 'Navidrome 凭据未配置')
    }
    const url = new URL(`/rest/${endpoint}`, this.baseUrl)
    const auth = this.authParams()
    for (const [key, value] of Object.entries({ ...auth, ...params })) {
      if (value !== undefined) url.searchParams.set(key, String(value))
    }
    return url
  }

  async request(endpoint: string, params: Record<string, string | number | undefined> = {}): Promise<Json> {
    const url = this.buildUrl(endpoint, params)
    let response: Response
    try {
      response = await fetch(url, { signal: AbortSignal.timeout(20_000) })
    } catch (error) {
      throw new SubsonicError('NETWORK', `无法连接 Navidrome: ${error instanceof Error ? error.message : 'unknown'}`)
    }
    if (!response.ok) throw new SubsonicError(response.status, `Navidrome HTTP ${response.status}`)
    const payload = (await response.json()) as Json
    const body = payload['subsonic-response'] as Json | undefined
    if (!body) throw new SubsonicError('FORMAT', 'Navidrome 返回了无法识别的响应')
    if (body.status !== 'ok') {
      throw new SubsonicError(body.error?.code ?? 'API', body.error?.message ?? 'Navidrome 请求失败')
    }
    return body
  }

  async ping(): Promise<{ version: string; latencyMs: number }> {
    const started = performance.now()
    const body = await this.request('ping')
    return { version: body.version ?? 'unknown', latencyMs: Math.round(performance.now() - started) }
  }

  async getAlbumList2(type: string, size = 20, offset = 0): Promise<Album[]> {
    const body = await this.request('getAlbumList2', { type, size, offset })
    return (body.albumList2?.album ?? []).map(normalizeAlbum)
  }

  async getAlbum(id: string): Promise<{ album: Album; songs: Song[] }> {
    const body = await this.request('getAlbum', { id })
    const raw = body.album ?? {}
    return {
      album: normalizeAlbum(raw),
      songs: (raw.song ?? []).map(normalizeSong),
    }
  }

  async getRandomSongs(size = 20): Promise<Song[]> {
    const body = await this.request('getRandomSongs', { size })
    return (body.randomSongs?.song ?? []).map(normalizeSong)
  }

  async getSong(id: string): Promise<Song> {
    const body = await this.request('getSong', { id })
    return normalizeSong(body.song ?? {})
  }

  async getLyrics(id: string): Promise<Lyrics> {
    const structuredBody = await this.request('getLyricsBySongId', { id }).catch(() => null)
    if (structuredBody) {
      const structured = normalizeStructuredLyrics(structuredBody)
      if (structured) return structured
    }
    const song = await this.getSong(id)
    const plainBody = await this.request('getLyrics', { artist: song.artist, title: song.title }).catch(() => null)
    if (plainBody) return normalizePlainLyrics(plainBody)
    return { synced: false, lines: [], plain: null, source: 'none' }
  }

  async getArtists(): Promise<Artist[]> {
    const body = await this.request('getArtists')
    return flattenArtists(body).map(normalizeArtist)
  }

  async search3(query: string, songCount = 20, albumCount = 12, artistCount = 12): Promise<{
    songs: Song[]
    albums: Album[]
    artists: Artist[]
  }> {
    const body = await this.request('search3', {
      query,
      songCount,
      albumCount,
      artistCount,
    })
    const result = body.searchResult3 ?? {}
    return {
      songs: (result.song ?? []).map(normalizeSong),
      albums: (result.album ?? []).map(normalizeAlbum),
      artists: (result.artist ?? []).map(normalizeArtist),
    }
  }

  async getGenres(): Promise<Array<{ name: string; songCount: number; albumCount: number }>> {
    const body = await this.request('getGenres')
    return (body.genres?.genre ?? [])
      .map((genre: Json) => ({
        name: String(genre.value ?? genre.name ?? '未分类'),
        songCount: Number(genre.songCount ?? 0),
        albumCount: Number(genre.albumCount ?? 0),
      }))
      .filter((genre: { name: string }) => Boolean(genre.name))
  }

  coverUrl(id: string, size = 600): URL {
    return this.buildUrl('getCoverArt', { id, size })
  }

  streamUrl(id: string): URL {
    return this.buildUrl('stream', { id })
  }
}
