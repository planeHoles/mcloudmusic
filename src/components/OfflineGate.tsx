import { ArrowUpRight, LoaderCircle, RefreshCw, Smartphone } from 'lucide-react'
import { openTailscale, type Connectivity } from '../hooks/useConnectivity'
import { Brand } from './Brand'

export function OfflineGate({ connectivity }: { connectivity: Connectivity }) {
  const { refreshing, refresh, error } = connectivity
  return (
    <div className="offline-gate">
      <div className="offline-gate__orb offline-gate__orb--one" aria-hidden="true" />
      <div className="offline-gate__orb offline-gate__orb--two" aria-hidden="true" />
      <div className="offline-gate__inner">
        <Brand />
        <div className="offline-gate__radar" aria-hidden="true">
          <span className="offline-gate__ring offline-gate__ring--one" />
          <span className="offline-gate__ring offline-gate__ring--two" />
          <span className="offline-gate__ring offline-gate__ring--three" />
          <span className="offline-gate__core"><Smartphone size={22} /></span>
        </div>
        <p className="eyebrow">PRIVATE SIGNAL · LOST</p>
        <h1>云端暂时失联</h1>
        <p className="offline-gate__lede">
          mcloudmusic 通过 Tailscale 私网连接你的 Mac mini。请确认手机已打开 Tailscale，并且 Mac mini 在线。
        </p>
        {error && <p className="offline-gate__error">{error}</p>}
        <div className="offline-gate__actions">
          <button type="button" className="button button--accent" onClick={() => void refresh()} disabled={refreshing}>
            {refreshing ? <LoaderCircle size={18} className="spin" /> : <RefreshCw size={18} />}
            {refreshing ? '正在重连' : '重新检测'}
          </button>
          <button type="button" className="button button--ghost" onClick={openTailscale}>
            打开 Tailscale <ArrowUpRight size={17} />
          </button>
        </div>
        <p className="offline-gate__hint">链路恢复后，音乐会自动续上。</p>
      </div>
    </div>
  )
}
