import { existsSync, readFileSync } from 'node:fs'
import { homedir } from 'node:os'
import { join } from 'node:path'

export interface AppConfig {
  port: number
  host: string
  navidromeUrl: string
  navidromeUser: string
  navidromePassword: string
  tailscaleBin: string
  tailscaleSocket: string
  navidromeDbPath: string
  featuredQuery: string
  configFile: string
}

interface FileCredentials {
  user?: string
  password?: string
}

/** Read the local connection sheet without ever logging its contents. */
export function readConnectionFile(path: string): FileCredentials {
  if (!existsSync(path)) return {}
  const result: FileCredentials = {}
  let section = ''
  for (const raw of readFileSync(path, 'utf8').split(/\r?\n/)) {
    const line = raw.trim()
    if (/^Navidrome/i.test(line)) {
      section = 'navidrome'
      continue
    }
    if (/^WebDAV/i.test(line)) {
      section = 'webdav'
      continue
    }
    if (section !== 'navidrome') continue
    const user = line.match(/^username\s*[:=]\s*(.+)$/i)
    const password = line.match(/^password\s*[:=]\s*(.+)$/i)
    if (user) result.user = user[1].trim()
    if (password) result.password = password[1].trim()
  }
  return result
}

function firstExisting(candidates: string[], fallback: string): string {
  return candidates.find((candidate) => existsSync(candidate)) ?? fallback
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): AppConfig {
  const home = homedir()
  const configFile = env.MCLOUD_CONFIG_FILE ?? join(home, '.quark-webdav', 'connection.txt')
  const fileCredentials = readConnectionFile(configFile)
  const port = Number(env.MCLOUD_PORT ?? 4580)
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    throw new Error('MCLOUD_PORT must be a valid TCP port')
  }
  return {
    port,
    host: env.MCLOUD_HOST ?? '127.0.0.1',
    navidromeUrl: (env.MCLOUD_NAVIDROME_URL ?? 'http://127.0.0.1:4533').replace(/\/+$/, ''),
    navidromeUser: env.MCLOUD_NAVIDROME_USER ?? fileCredentials.user ?? '',
    navidromePassword: env.MCLOUD_NAVIDROME_PASSWORD ?? fileCredentials.password ?? '',
    tailscaleBin: env.MCLOUD_TAILSCALE_BIN ?? firstExisting(
      ['/opt/homebrew/opt/tailscale/bin/tailscale', '/usr/local/bin/tailscale', '/usr/bin/tailscale'],
      'tailscale',
    ),
    tailscaleSocket: env.MCLOUD_TAILSCALE_SOCKET ?? firstExisting(
      [join(home, '.quark-webdav', 'tailscale', 'tailscaled.sock'), '/var/run/tailscaled.socket'],
      '/var/run/tailscaled.socket',
    ),
    navidromeDbPath: env.MCLOUD_NAVIDROME_DB ?? join(home, '.quark-webdav', 'navidrome', 'data', 'navidrome.db'),
    featuredQuery: env.MCLOUD_FEATURED_QUERY ?? '',
    configFile,
  }
}
