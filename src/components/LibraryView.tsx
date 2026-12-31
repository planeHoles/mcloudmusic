import { Check, Clock3, Cloud, Download, Heart, LoaderCircle, RefreshCw, Shuffle, Signal, Smartphone } from 'lucide-react'
import { formatCount } from '../api'
import type { Connectivity } from '../hooks/useConnectivity'
import { networkKind } from '../hooks/useConnectivity'
import { useInstallPrompt } from '../hooks/useInstallPrompt'
import { usePlayer } from '../player/PlayerContext'
import type { HomePayload } from '../types'
import { TrackRow } from './TrackRow'

interface LibraryViewProps {
  connectivity: Connectivity
  home: HomePayload | null
  onExplore: () => void
}

export function LibraryView({ connectivity, home, onExplore }: LibraryViewProps) {
  const player = usePlayer()
  const { health, state, refreshing, refresh } = connectivity
  const { canInstall, installed, install } = useInstallPrompt()
  const kind = networkKind()
  const library = health?.library
  const tsOnline = Boolean(health?.tailscale.online)
  const navOk = Boolean(health?.navidrome.ok)
  const checkedAt = health?.serverTime
    ? new Intl.DateTimeFormat('zh-CN', { hour: '2-digit', minute: '2-digit', second: '2-digit' }).format(new Date(health.serverTime))
    : null

  return (
    <div className="view library-view">
      <header className="view-heading">
        <p className="eyebrow">YOUR PRIVATE LISTENING ROOM</p>
        <h1>你的云端声场</h1>
        <p className="view-heading__lede">网络、曲库与每一次心动，都在这里安静地各就各位。</p>
      </header>

      <section className={`link-card ${state === 'online' ? '' : 'link-card--warn'}`} aria-labelledby="link-title">
        <div className="link-card__head">
          <div>
            <p className="eyebrow">PRIVATE LINK</p>
            <h2 id="link-title">云端链路</h2>
          </div>
          <span className={`status-chip ${state === 'online' ? 'status-chip--good' : 'status-chip--warn'}`}>
            <i aria-hidden="true" />
            {state === 'online' ? (kind === 'tailnet' ? '私网已连通' : '服务在线') : state === 'degraded' ? '曲库离线' : '探测中'}
          </span>
        </div>
        <div className="link-chain">
          <div className="link-chain__node">
            <span className="link-chain__icon"><Smartphone size={18} /></span>
            <div><strong>你的手机</strong><span>{kind === 'tailnet' ? '已加入 Tailscale 私网' : kind === 'local' ? '本机浏览器预览' : '局域网直连'}</span></div>
            <span className={`link-chain__dot ${kind === 'tailnet' || kind === 'local' ? 'is-on' : ''}`} />
          </div>
          <div className="link-chain__wire" aria-hidden="true" />
          <div className="link-chain__node">
            <span className="link-chain__icon"><Signal size={18} /></span>
            <div><strong>Tailscale 私网</strong><span>{tsOnline ? `Mac mini 在线 · ${health?.tailscale.hostname ?? 'Mac mini'}` : 'Mac mini 的 Tailscale 尚未就绪'}</span></div>
            <span className={`link-chain__dot ${tsOnline ? 'is-on' : ''}`} />
          </div>
          <div className="link-chain__wire" aria-hidden="true" />
          <div className="link-chain__node">
            <span className="link-chain__icon"><Cloud size={18} /></span>
            <div><strong>Navidrome 曲库</strong><span>{navOk ? `Subsonic API ${health?.navidrome.version ?? ''} · ${health?.navidrome.latencyMs ?? '–'} ms` : health?.navidrome.error ?? '等待探测'}</span></div>
            <span className={`link-chain__dot ${navOk ? 'is-on' : ''}`} />
          </div>
          <div className="link-chain__wire" aria-hidden="true" />
          <div className="link-chain__node">
            <span className="link-chain__icon"><Heart size={18} /></span>
            <div><strong>夸克网盘 · 音乐源</strong><span>Mac mini 本地挂载，只读提供给曲库</span></div>
            <span className={`link-chain__dot ${navOk ? 'is-on' : ''}`} />
          </div>
        </div>
        <div className="link-card__foot">
          <span>{checkedAt ? `最近检测 ${checkedAt}` : '尚未完成检测'}</span>
          <button type="button" className="text-button" onClick={() => void refresh()} disabled={refreshing}>
            {refreshing ? <LoaderCircle size={15} className="spin" /> : <RefreshCw size={15} />}
            重新检测链路
          </button>
        </div>
      </section>

      {library && (
        <section className="stat-grid" aria-label="曲库统计">
          <div className="stat-card"><span className="eyebrow">TRACKS</span><strong>{formatCount(library.songs)}</strong><span>首歌曲</span></div>
          <div className="stat-card"><span className="eyebrow">ALBUMS</span><strong>{formatCount(library.albums)}</strong><span>张专辑</span></div>
          <div className="stat-card"><span className="eyebrow">ARTISTS</span><strong>{formatCount(library.artists)}</strong><span>位艺术家</span></div>
        </section>
      )}

      <section className="quick-actions" aria-label="快捷操作">
        <button
          type="button"
          className="action-tile action-tile--accent"
          onClick={() => home?.randomTracks.length && player.playSongs(home.randomTracks, Math.floor(Math.random() * home.randomTracks.length))}
          disabled={!home?.randomTracks.length}
        >
          <span className="action-tile__icon"><Shuffle size={20} /></span>
          <span><strong>随机漫游</strong><small>从云端曲库抽一首</small></span>
        </button>
        <button type="button" className="action-tile" onClick={onExplore}>
          <span className="action-tile__icon"><Clock3 size={20} /></span>
          <span><strong>翻唱片架</strong><small>按 A–Z 浏览全部专辑</small></span>
        </button>
        {installed ? (
          <div className="action-tile action-tile--static">
            <span className="action-tile__icon"><Check size={20} /></span>
            <span><strong>已安装为应用</strong><small>从桌面图标直接进入</small></span>
          </div>
        ) : canInstall ? (
          <button type="button" className="action-tile" onClick={() => void install()}>
            <span className="action-tile__icon"><Download size={20} /></span>
            <span><strong>安装 mcloudmusic</strong><small>添加到主屏幕，像原生 App 一样打开</small></span>
          </button>
        ) : (
          <div className="action-tile action-tile--static">
            <span className="action-tile__icon"><Download size={20} /></span>
            <span><strong>添加到主屏幕</strong><small>浏览器菜单 →「添加到主屏幕」即可安装</small></span>
          </div>
        )}
      </section>

      <section className="collection-section" aria-labelledby="favorites-title">
        <div className="section-heading">
          <div>
            <p className="eyebrow">HEARTED ON THIS DEVICE</p>
            <h2 id="favorites-title">我的收藏</h2>
          </div>
          <span className="section-heading__count">{player.favorites.length} 首</span>
        </div>
        {player.favorites.length === 0 ? (
          <div className="empty-inline">
            <Heart size={18} />
            <span>点亮播放器上的心形，喜欢的声音会留在这里。</span>
          </div>
        ) : (
          <div className="track-list">
            {player.favorites.map((song, index) => (
              <TrackRow
                key={song.id}
                song={song}
                showAlbum={false}
                onPlay={() => player.playSongs(player.favorites, index)}
              />
            ))}
          </div>
        )}
      </section>

      {player.recent.length > 0 && (
        <section className="collection-section" aria-labelledby="recent-played-title">
          <div className="section-heading">
            <div>
              <p className="eyebrow">RECENTLY IN YOUR EARS</p>
              <h2 id="recent-played-title">最近播放</h2>
            </div>
            <span className="section-heading__count">{player.recent.length} 首</span>
          </div>
          <div className="track-list">
            {player.recent.slice(0, 10).map((song, index) => (
              <TrackRow
                key={song.id}
                song={song}
                showAlbum={false}
                onPlay={() => player.playSongs(player.recent, index)}
              />
            ))}
          </div>
        </section>
      )}

      <p className="library-note">收藏与最近播放只保存在当前设备，不会写入曲库；音乐文件始终留在你的 Mac mini 与夸克网盘里。</p>
    </div>
  )
}
