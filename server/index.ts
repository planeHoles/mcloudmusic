import { execFile, execFileSync } from 'node:child_process'
import { createReadStream, existsSync, statSync } from 'node:fs'
import { createServer, type IncomingMessage, type Server, type ServerResponse } from 'node:http'
import { extname, join, normalize, resolve } from 'node:path'
import { Readable } from 'node:stream'
import { fileURLToPath } from 'node:url'
import { promisify } from 'node:util'
import { loadConfig, type AppConfig } from './config.ts'
import { SubsonicClient, SubsonicError } from './subsonic.ts'

const execFileAsync = promisify(execFile)
const DIST_DIR = resolve(fileURLToPath(new URL('../dist', import.meta.url)))
const APP_VERSION = '0.1.0'

type CacheEntry = { expiresAt: number; value: unknown }
const responseCache = new Map<string, CacheEntry>()

async function cached<T>(key: string, ttlMs: number, loader: () => Promise<T>): Promise<T> {
  const existing = responseCache.get(key)
  if (existing && existing.expiresAt > Date.now()) return existing.value as T
  const value = await loader()
  responseCache.set(key, { expiresAt: Date.now() + ttlMs, value })
  return value
}

function clearCache(): void {
  responseCache.clear()
}

class HttpError extends Error {
  constructor(public status: number, message: string, public code = 'HTTP') {
    super(message)
    this.name = 'HttpError'
  }
}

function json(res: ServerResponse, status: number, payload: unknown): void {
  const body = JSON.stringify(payload)
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(body),
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
  })
  res.end(body)
}

function safeId(value: string, label: string): string {
  if (!/^[A-Za-z0-9_-]{1,160}$/.test(value)) throw new HttpError(400, `${label} 无效`, 'BAD_ID')
  return value
}

function boundedInt(value: string | null, fallback: number, min: number, max: number): number {
  const n = Number(value)
  return Number.isFinite(n) ? Math.min(max, Math.max(min, Math.floor(n))) : fallback
}

function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : '未知错误'
}

interface TailscaleSnapshot {
  state: string
  online: boolean
  hostname: string | null
  version: string | null
}

async function readTailscale(config: AppConfig): Promise<TailscaleSnapshot> {
  try {
    const { stdout } = await execFileAsync(
      config.tailscaleBin,
      [`--socket=${config.tailscaleSocket}`, 'status', '--json'],
      { timeout: 4_000, maxBuffer: 1024 * 1024 },
    )
    const data = JSON.parse(stdout) as Record<string, any>
    const dnsName = String(data.Self?.DNSName ?? '').replace(/\.$/, '')
    return {
      state: String(data.BackendState ?? 'Unknown'),
      online: Boolean(data.Self?.Online),
      hostname: dnsName ? dnsName.split('.')[0] : null,
      version: data.Version ? String(data.Version) : null,
    }
  } catch {
    return { state: 'unavailable', online: false, hostname: null, version: null }
  }
}

function readLibraryStats(config: AppConfig): { songs: number; albums: number; artists: number } | null {
  if (!existsSync(config.navidromeDbPath)) return null
  try {
    const query = "select (select count(*) from media_file)||'|'||(select count(*) from album)||'|'||(select count(*) from artist);"
    const out = execFileSync('sqlite3', [`file:${config.navidromeDbPath}?mode=ro`, query], {
      timeout: 2_000,
      encoding: 'utf8',
    }).trim()
    const [songs, albums, artists] = out.split('|').map(Number)
    if (![songs, albums, artists].every(Number.isFinite)) return null
    return { songs, albums, artists }
  } catch {
    return null
  }
}

function createApi(config: AppConfig) {
  const client = new SubsonicClient(config)

  const health = () =>
    cached('health', 6_000, async () => {
      const [navidrome, tailscale, library] = await Promise.all([
        client.ping().then(
          (result) => ({ ok: true, ...result }),
          (error: unknown) => ({ ok: false, version: null, latencyMs: null, error: messageOf(error) }),
        ),
        readTailscale(config),
        Promise.resolve(readLibraryStats(config)),
      ])
      return {
        ok: navidrome.ok,
        app: { name: 'mcloudmusic', version: APP_VERSION },
        navidrome,
        tailscale,
        library,
        serverTime: new Date().toISOString(),
      }
    })

  const home = () =>
    cached('home', 20_000, async () => {
      const [newest, randomTracks, allArtists, genres, featuredSearch] = await Promise.all([
        client.getAlbumList2('newest', 14),
        client.getRandomSongs(24),
        client.getArtists(),
        client.getGenres(),
        config.featuredQuery
          ? client.search3(config.featuredQuery, 0, 16, 0).catch(() => ({ albums: [] as Awaited<ReturnType<SubsonicClient['search3']>>['albums'] }))
          : Promise.resolve({ albums: [] as Awaited<ReturnType<SubsonicClient['search3']>>['albums'] }),
      ])

      const candidates = [
        ...featuredSearch.albums,
        ...newest,
      ].filter((album) => album.id && album.coverArt)
      const picked = [...candidates].sort((a, b) => b.songCount - a.songCount)[0] ?? newest[0]
      let featured: { album: typeof picked | null; songs: Awaited<ReturnType<SubsonicClient['getAlbum']>>['songs'] } = {
        album: picked ?? null,
        songs: [],
      }
      if (picked?.id) {
        try {
          featured = await client.getAlbum(picked.id)
        } catch {
          // The shelf still works when an individual featured album cannot be read.
        }
      }

      const topArtists = [...allArtists]
        .filter((artist) => artist.coverArt && artist.name)
        .sort((a, b) => b.albumCount - a.albumCount || a.name.localeCompare(b.name, 'zh-CN'))
        .slice(0, 12)

      return {
        featured,
        recent: newest,
        randomTracks,
        artists: topArtists,
        genres: genres.slice(0, 10),
        generatedAt: new Date().toISOString(),
      }
    })

  const albums = (type: string, size: number, offset: number) =>
    cached(`albums:${type}:${size}:${offset}`, 15_000, async () => {
      const list = await client.getAlbumList2(type, size, offset)
      return { albums: list, offset, size, hasMore: list.length === size }
    })

  const search = (query: string) =>
    client.search3(query, 24, 16, 16).then((result) => ({ query, ...result }))

  const album = (id: string) =>
    cached(`album:${id}`, 60_000, async () => {
      const detail = await client.getAlbum(id)
      return detail
    })

  async function proxyCover(req: IncomingMessage, res: ServerResponse, id: string, size: number) {
    const upstream = await fetch(client.coverUrl(id, size), { signal: AbortSignal.timeout(20_000) })
    if (!upstream.ok || !upstream.body) throw new HttpError(404, '封面不存在', 'COVER_NOT_FOUND')
    const headers: Record<string, string> = {
      'Content-Type': upstream.headers.get('content-type') ?? 'image/jpeg',
      'Cache-Control': 'public, max-age=86400, immutable',
      'X-Content-Type-Options': 'nosniff',
    }
    const length = upstream.headers.get('content-length')
    if (length) headers['Content-Length'] = length
    res.writeHead(200, headers)
    if (req.method === 'HEAD') {
      res.end()
      return
    }
    const stream = Readable.fromWeb(upstream.body as any)
    stream.on('error', () => res.destroy())
    stream.pipe(res)
  }

  async function proxyStream(req: IncomingMessage, res: ServerResponse, id: string) {
    const controller = new AbortController()
    const connectTimer = setTimeout(() => controller.abort(), 20_000)
    const headers: Record<string, string> = {}
    if (typeof req.headers.range === 'string') headers.Range = req.headers.range
    let upstream: Response
    try {
      upstream = await fetch(client.streamUrl(id), { headers, signal: controller.signal })
    } finally {
      clearTimeout(connectTimer)
    }
    if (!upstream.ok || !upstream.body) {
      throw new HttpError(upstream.status === 404 ? 404 : 502, '音频流不可用', 'STREAM_UNAVAILABLE')
    }
    const responseHeaders: Record<string, string> = {
      'Content-Type': upstream.headers.get('content-type') ?? 'application/octet-stream',
      'Cache-Control': 'no-store',
      'Accept-Ranges': upstream.headers.get('accept-ranges') ?? 'bytes',
      'X-Content-Type-Options': 'nosniff',
    }
    for (const name of ['content-length', 'content-range', 'etag', 'last-modified']) {
      const value = upstream.headers.get(name)
      if (value) responseHeaders[name] = value
    }
    res.writeHead(upstream.status, responseHeaders)
    if (req.method === 'HEAD') {
      res.end()
      return
    }
    const stream = Readable.fromWeb(upstream.body as any)
    const close = () => {
      controller.abort()
      stream.destroy()
    }
    res.on('close', close)
    stream.on('error', () => {
      res.destroy()
    })
    stream.pipe(res)
  }

  async function route(req: IncomingMessage, res: ServerResponse, url: URL): Promise<boolean> {
    const path = url.pathname
    if (!path.startsWith('/api/')) return false
    if (path === '/api/cache/clear' && req.method === 'POST') {
      clearCache()
      json(res, 200, { ok: true })
      return true
    }
    if (req.method !== 'GET' && req.method !== 'HEAD') {
      throw new HttpError(405, '仅支持 GET', 'METHOD_NOT_ALLOWED')
    }
    if (path === '/api/health') {
      json(res, 200, await health())
      return true
    }
    if (path === '/api/home') {
      json(res, 200, await home())
      return true
    }
    if (path === '/api/albums') {
      const allowed = new Set(['alphabeticalByName', 'alphabeticalByArtist', 'newest', 'recent', 'frequent', 'random', 'starred'])
      const requested = url.searchParams.get('type') ?? 'alphabeticalByName'
      const type = allowed.has(requested) ? requested : 'alphabeticalByName'
      const size = boundedInt(url.searchParams.get('size'), 30, 1, 60)
      const offset = boundedInt(url.searchParams.get('offset'), 0, 0, 100_000)
      json(res, 200, await albums(type, size, offset))
      return true
    }
    if (path === '/api/search') {
      const query = (url.searchParams.get('q') ?? '').trim().slice(0, 100)
      if (!query) {
        json(res, 200, { query: '', songs: [], albums: [], artists: [] })
        return true
      }
      json(res, 200, await search(query))
      return true
    }
    const albumMatch = path.match(/^\/api\/album\/([^/]+)$/)
    if (albumMatch) {
      json(res, 200, await album(safeId(decodeURIComponent(albumMatch[1]), '专辑')))
      return true
    }
    const lyricsMatch = path.match(/^\/api\/lyrics\/([^/]+)$/)
    if (lyricsMatch) {
      const id = safeId(decodeURIComponent(lyricsMatch[1]), '歌曲')
      const lyrics = await cached(`lyrics:${id}`, 5 * 60_000, () => client.getLyrics(id))
      json(res, 200, { songId: id, ...lyrics })
      return true
    }
    const coverMatch = path.match(/^\/api\/cover\/([^/]+)$/)
    if (coverMatch) {
      const id = safeId(decodeURIComponent(coverMatch[1]), '封面')
      const size = boundedInt(url.searchParams.get('size'), 600, 64, 1400)
      await proxyCover(req, res, id, size)
      return true
    }
    const streamMatch = path.match(/^\/api\/stream\/([^/]+)$/)
    if (streamMatch) {
      const id = safeId(decodeURIComponent(streamMatch[1]), '歌曲')
      await proxyStream(req, res, id)
      return true
    }
    throw new HttpError(404, '接口不存在', 'NOT_FOUND')
  }

  return { route }
}

const MIME_TYPES: Record<string, string> = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
  '.txt': 'text/plain; charset=utf-8',
}

function serveStatic(req: IncomingMessage, res: ServerResponse, url: URL): void {
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    res.writeHead(405, { Allow: 'GET, HEAD' })
    res.end()
    return
  }
  let pathname: string
  try {
    pathname = decodeURIComponent(url.pathname)
  } catch {
    res.writeHead(400)
    res.end('Bad request')
    return
  }
  let relative = normalize(pathname === '/' ? 'index.html' : pathname.replace(/^\/+/, ''))
  if (relative.startsWith('..') || relative.includes('\0')) {
    res.writeHead(403)
    res.end('Forbidden')
    return
  }
  let filePath = resolve(join(DIST_DIR, relative))
  if (!filePath.startsWith(DIST_DIR)) {
    res.writeHead(403)
    res.end('Forbidden')
    return
  }
  if (!existsSync(filePath) || !statSync(filePath).isFile()) {
    if (extname(relative)) {
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' })
      res.end('Not found')
      return
    }
    filePath = join(DIST_DIR, 'index.html')
  }
  if (!existsSync(filePath)) {
    res.writeHead(503, { 'Content-Type': 'text/plain; charset=utf-8' })
    res.end('mcloudmusic 前端尚未构建，请运行 pnpm build。')
    return
  }
  const ext = extname(filePath)
  const immutable = relative.startsWith('assets/')
  const headers: Record<string, string> = {
    'Content-Type': MIME_TYPES[ext] ?? 'application/octet-stream',
    'Content-Length': String(statSync(filePath).size),
    'Cache-Control': immutable ? 'public, max-age=31536000, immutable' : 'no-cache',
    'X-Content-Type-Options': 'nosniff',
    'Referrer-Policy': 'no-referrer',
  }
  res.writeHead(200, headers)
  if (req.method === 'HEAD') {
    res.end()
    return
  }
  createReadStream(filePath).on('error', () => res.destroy()).pipe(res)
}

export function createApp(config: AppConfig = loadConfig()): Server {
  const api = createApi(config)
  return createServer(async (req, res) => {
    const url = new URL(req.url ?? '/', 'http://mcloudmusic.local')
    try {
      if (await api.route(req, res, url)) return
      serveStatic(req, res, url)
    } catch (error) {
      if (res.headersSent) {
        res.destroy()
        return
      }
      if (error instanceof HttpError) {
        json(res, error.status, { error: { code: error.code, message: error.message } })
        return
      }
      if (error instanceof SubsonicError) {
        const status = error.code === 'CONFIG' ? 503 : 502
        json(res, status, { error: { code: String(error.code), message: error.message } })
        return
      }
      console.error('[mcloudmusic] request failed:', messageOf(error))
      json(res, 500, { error: { code: 'INTERNAL', message: '服务器内部错误' } })
    }
  })
}

const isMain = process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)
if (isMain) {
  const config = loadConfig()
  const server = createApp(config)
  server.listen(config.port, config.host, () => {
    console.log(`mcloudmusic ${APP_VERSION} → http://${config.host}:${config.port}`)
    console.log(`Navidrome: ${config.navidromeUrl} · Tailscale socket: ${config.tailscaleSocket}`)
  })
  const shutdown = () => {
    server.close(() => process.exit(0))
    setTimeout(() => process.exit(0), 2_000).unref()
  }
  process.on('SIGINT', shutdown)
  process.on('SIGTERM', shutdown)
}
