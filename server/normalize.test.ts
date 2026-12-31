import assert from 'node:assert/strict'
import test from 'node:test'
import {
  flattenArtists,
  formatDuration,
  normalizeAlbum,
  normalizeArtist,
  normalizePlainLyrics,
  normalizeSong,
  normalizeStructuredLyrics,
} from './normalize.ts'

test('normalizeSong fills safe defaults and coerces numeric fields', () => {
  const song = normalizeSong({
    id: 's1',
    title: 'Sample Song',
    artist: 'Artist A',
    album: 'Album X',
    duration: '315',
    bitRate: '848',
    coverArt: 'al-cover',
    track: '1',
  })
  assert.equal(song.id, 's1')
  assert.equal(song.duration, 315)
  assert.equal(song.bitRate, 848)
  assert.equal(song.track, 1)
  assert.equal(song.starred, false)
  assert.equal(song.genre, null)
})

test('normalizeSong never returns empty display strings', () => {
  const song = normalizeSong({ id: 'x' })
  assert.equal(song.title, '未命名歌曲')
  assert.equal(song.artist, '未知艺术家')
  assert.equal(song.album, '未知专辑')
  assert.equal(song.duration, 0)
})

test('normalizeAlbum and normalizeArtist expose the fields the UI consumes', () => {
  const album = normalizeAlbum({ id: 'a1', name: 'Album X', artist: 'Artist A', songCount: 13, duration: 2840, year: 2003, coverArt: 'al-x' })
  assert.deepEqual(
    { id: album.id, name: album.name, artist: album.artist, songs: album.songCount, cover: album.coverArt },
    { id: 'a1', name: 'Album X', artist: 'Artist A', songs: 13, cover: 'al-x' },
  )
  const artist = normalizeArtist({ id: 'ar1', name: 'Artist Z', albumCount: 10, coverArt: 'ar-x' })
  assert.equal(artist.albumCount, 10)
  assert.equal(artist.coverArt, 'ar-x')
})

test('flattenArtists merges every alphabetical index', () => {
  const artists = flattenArtists({
    artists: {
      index: [
        { name: 'A', artist: [{ id: '1', name: 'A-Lin', albumCount: 5 }] },
        { name: 'Z', artist: [{ id: '2', name: 'Artist Z', albumCount: 10 }] },
      ],
    },
  })
  assert.deepEqual(artists.map((artist) => artist.name), ['A-Lin', 'Artist Z'])
})

test('formatDuration renders minutes and zero-padded seconds', () => {
  assert.equal(formatDuration(0), '0:00')
  assert.equal(formatDuration(315), '5:15')
  assert.equal(formatDuration(59.9), '0:59')
  assert.equal(formatDuration(Number.NaN), '0:00')
})

test('normalizeStructuredLyrics keeps timestamps and removes blank lines', () => {
  const lyrics = normalizeStructuredLyrics({
    lyricsList: {
      structuredLyrics: [{
        synced: true,
        line: [
          { start: 0, value: 'Title' },
          { start: 1230, value: 'First line' },
          { start: 2500, value: '   ' },
        ],
      }],
    },
  })
  assert.ok(lyrics)
  assert.equal(lyrics.synced, true)
  assert.deepEqual(lyrics.lines, [
    { start: 0, text: 'Title' },
    { start: 1230, text: 'First line' },
  ])
  assert.equal(lyrics.source, 'structured')
})

test('normalizePlainLyrics splits text and returns an empty result when absent', () => {
  const plain = normalizePlainLyrics({ lyrics: { value: 'line one\n\nline two' } })
  assert.equal(plain.synced, false)
  assert.deepEqual(plain.lines.map((line) => line.text), ['line one', 'line two'])
  assert.equal(plain.source, 'plain')
  assert.deepEqual(normalizePlainLyrics({}).lines, [])
  assert.equal(normalizePlainLyrics({}).source, 'none')
})
