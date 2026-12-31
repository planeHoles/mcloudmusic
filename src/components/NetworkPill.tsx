import { LoaderCircle, Signal, WifiOff } from 'lucide-react'
import { networkKind, type Connectivity } from '../hooks/useConnectivity'

export function NetworkPill({ connectivity }: { connectivity: Connectivity }) {
  const { state, health, refreshing, refresh } = connectivity
  const kind = networkKind()
  const tsOnline = Boolean(health?.tailscale.online)
  let label = '正在探测链路'
  let detail = 'Mac mini'
  let tone: 'good' | 'warn' | 'bad' = 'warn'
  if (state === 'online') {
    tone = tsOnline || kind === 'tailnet' ? 'good' : 'warn'
    if (kind === 'tailnet') {
      label = 'Tailscale 已连通'
      detail = health?.tailscale.hostname ?? 'Mac mini'
    } else if (kind === 'local') {
      label = tsOnline ? 'Tailscale 在线' : 'Tailscale 待连接'
      detail = 'Mac mini · 本机预览'
    } else {
      label = tsOnline ? '局域网 · Tailscale 在线' : '局域网直连'
      detail = window.location.hostname
    }
  } else if (state === 'degraded') {
    tone = 'warn'
    label = '链路在线 · 曲库离线'
    detail = '检查 Navidrome'
  } else if (state === 'offline') {
    tone = 'bad'
    label = 'Tailscale 未连通'
    detail = '轻点重试'
  }
  return (
    <button
      type="button"
      className={`network-pill network-pill--${tone}`}
      onClick={() => void refresh()}
      title={`${label} · ${detail}${health?.navidrome.latencyMs != null ? ` · Navidrome ${health.navidrome.latencyMs}ms` : ''}`}
      aria-label={`${label}，${detail}，点击重新检测`}
    >
      <span className="network-pill__dot" aria-hidden="true" />
      <span className="network-pill__text">
        <span className="network-pill__label">{label}</span>
        <span className="network-pill__detail">{detail}</span>
      </span>
      {refreshing ? <LoaderCircle size={15} className="spin" /> : tone === 'bad' ? <WifiOff size={15} /> : <Signal size={15} />}
    </button>
  )
}
