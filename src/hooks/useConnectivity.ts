import { useCallback, useEffect, useRef, useState } from 'react'
import { getHealth } from '../api'
import type { HealthPayload } from '../types'

export type ConnectionState = 'checking' | 'online' | 'degraded' | 'offline'

export interface Connectivity {
  state: ConnectionState
  health: HealthPayload | null
  error: string | null
  refreshing: boolean
  refresh: () => Promise<void>
}

export function useConnectivity(): Connectivity {
  const [state, setState] = useState<ConnectionState>('checking')
  const [health, setHealth] = useState<HealthPayload | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [refreshing, setRefreshing] = useState(false)
  const busy = useRef(false)

  const refresh = useCallback(async () => {
    if (busy.current) return
    busy.current = true
    setRefreshing(true)
    try {
      const next = await getHealth()
      setHealth(next)
      setError(null)
      setState(next.ok ? 'online' : 'degraded')
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : '无法连接 Mac mini')
      setState('offline')
    } finally {
      busy.current = false
      setRefreshing(false)
    }
  }, [])

  useEffect(() => {
    void refresh()
    const timer = window.setInterval(() => void refresh(), 15_000)
    const onOnline = () => void refresh()
    const onOffline = () => setState('offline')
    const onVisible = () => {
      if (document.visibilityState === 'visible') void refresh()
    }
    window.addEventListener('online', onOnline)
    window.addEventListener('offline', onOffline)
    document.addEventListener('visibilitychange', onVisible)
    return () => {
      window.clearInterval(timer)
      window.removeEventListener('online', onOnline)
      window.removeEventListener('offline', onOffline)
      document.removeEventListener('visibilitychange', onVisible)
    }
  }, [refresh])

  return { state, health, error, refreshing, refresh }
}

export type NetworkKind = 'tailnet' | 'local' | 'lan'

export function networkKind(): NetworkKind {
  const host = window.location.hostname
  if (host.endsWith('.ts.net')) return 'tailnet'
  if (host === 'localhost' || host === '127.0.0.1' || host === '::1') return 'local'
  return 'lan'
}

export function openTailscale(): void {
  const native = (window as any).MCloudNative
  if (native && typeof native.openTailscale === 'function') {
    native.openTailscale()
    return
  }
  if (/Android/i.test(navigator.userAgent)) {
    window.location.href = 'intent://#Intent;package=com.tailscale.ipn;end'
    return
  }
  window.open('https://tailscale.com/download', '_blank', 'noopener,noreferrer')
}
