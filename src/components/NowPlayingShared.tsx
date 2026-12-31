import type { CSSProperties } from 'react'
import { LoaderCircle, Pause, Play, Repeat, Repeat1, Shuffle, SkipBack, SkipForward } from 'lucide-react'
import { formatDuration } from '../api'
import { usePlayer } from '../player/PlayerContext'

export function ProgressBar() {
  const player = usePlayer()
  const total = Number.isFinite(player.duration) && player.duration > 0
    ? player.duration
    : player.current?.duration ?? 0
  const value = Math.min(Math.max(0, player.currentTime), total || 0)
  const percent = total > 0 ? (value / total) * 100 : 0
  return (
    <div className="progress-block">
      <input
        className="progress-slider"
        type="range"
        min={0}
        max={Math.max(1, total)}
        step={1}
        value={value}
        onChange={(event) => player.seek(Number(event.target.value))}
        style={{ '--progress': `${percent}%` } as CSSProperties}
        aria-label="播放进度"
        aria-valuetext={`${formatDuration(value)} / ${formatDuration(total)}`}
        disabled={!total}
      />
      <div className="progress-times">
        <span>{formatDuration(value)}</span>
        <span>{formatDuration(total)}</span>
      </div>
    </div>
  )
}

export function TransportControls() {
  const player = usePlayer()
  return (
    <div className="transport" role="group" aria-label="播放控制">
      <button
        type="button"
        className={`transport__side ${player.shuffle ? 'is-active' : ''}`}
        onClick={player.toggleShuffle}
        aria-pressed={player.shuffle}
        aria-label={player.shuffle ? '关闭随机播放' : '开启随机播放'}
      >
        <Shuffle size={19} />
      </button>
      <button type="button" className="transport__skip" onClick={player.previous} aria-label="上一首">
        <SkipBack size={28} fill="currentColor" strokeWidth={1.2} />
      </button>
      <button
        type="button"
        className="transport__main"
        onClick={player.togglePlay}
        aria-label={player.isPlaying ? '暂停' : '播放'}
      >
        {player.buffering ? (
          <LoaderCircle size={28} className="spin" />
        ) : player.isPlaying ? (
          <Pause size={28} fill="currentColor" strokeWidth={0} />
        ) : (
          <Play size={28} fill="currentColor" strokeWidth={0} className="transport__play-icon" />
        )}
      </button>
      <button type="button" className="transport__skip" onClick={player.next} aria-label="下一首">
        <SkipForward size={28} fill="currentColor" strokeWidth={1.2} />
      </button>
      <button
        type="button"
        className={`transport__side ${player.repeat !== 'off' ? 'is-active' : ''}`}
        onClick={player.cycleRepeat}
        aria-label={`循环模式：${player.repeat === 'off' ? '关闭' : player.repeat === 'all' ? '列表循环' : '单曲循环'}`}
      >
        {player.repeat === 'one' ? <Repeat1 size={19} /> : <Repeat size={19} />}
      </button>
    </div>
  )
}
