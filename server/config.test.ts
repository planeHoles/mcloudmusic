import assert from 'node:assert/strict'
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import test from 'node:test'
import { loadConfig, readConnectionFile } from './config.ts'

function withTempFile(contents: string, run: (path: string) => void) {
  const dir = mkdtempSync(join(tmpdir(), 'mcloudmusic-test-'))
  const path = join(dir, 'connection.txt')
  writeFileSync(path, contents)
  try {
    run(path)
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
}

test('connection sheet parser reads only Navidrome credentials', () => {
  const sample = [
    'Navidrome (Subsonic/OpenSubsonic) — note',
    'http://mac-mini.example:4533',
    'Username: nav-user',
    'Password: nav-secret',
    '',
    'WebDAV — backup',
    'http://mac-mini.example:8080',
    'Username: dav-user',
    'Password: dav-secret',
  ].join('\n')
  withTempFile(sample, (path) => {
    assert.deepEqual(readConnectionFile(path), { user: 'nav-user', password: 'nav-secret' })
  })
})

test('missing connection sheet returns empty credentials without throwing', () => {
  const dir = mkdtempSync(join(tmpdir(), 'mcloudmusic-test-'))
  try {
    assert.deepEqual(readConnectionFile(join(dir, 'missing.txt')), {})
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
})

test('environment overrides file credentials and trims trailing URL slash', () => {
  withTempFile('Navidrome\nUsername: file-user\nPassword: file-secret\n', (path) => {
    const config = loadConfig({
      MCLOUD_CONFIG_FILE: path,
      MCLOUD_PORT: '4599',
      MCLOUD_NAVIDROME_URL: 'http://127.0.0.1:4533/',
      MCLOUD_NAVIDROME_USER: 'env-user',
      MCLOUD_NAVIDROME_PASSWORD: 'env-secret',
    } as NodeJS.ProcessEnv)
    assert.equal(config.port, 4599)
    assert.equal(config.navidromeUrl, 'http://127.0.0.1:4533')
    assert.equal(config.navidromeUser, 'env-user')
    assert.equal(config.navidromePassword, 'env-secret')
  })
})

test('invalid port is rejected', () => {
  assert.throws(() => loadConfig({ MCLOUD_PORT: 'not-a-port', MCLOUD_CONFIG_FILE: '/nonexistent' } as NodeJS.ProcessEnv), /MCLOUD_PORT/)
  assert.throws(() => loadConfig({ MCLOUD_PORT: '70000', MCLOUD_CONFIG_FILE: '/nonexistent' } as NodeJS.ProcessEnv), /MCLOUD_PORT/)
})
