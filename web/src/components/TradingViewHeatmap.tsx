import { useEffect, useRef, useState } from 'react'

const SRC = 'https://s3.tradingview.com/external-embedding/embed-widget-stock-heatmap.js'

// TradingView's free Stock Heatmap widget, themed light to match the app.
const CONFIG = {
  exchanges: [], dataSource: 'SPX500', grouping: 'sector', blockSize: 'market_cap_basic', blockColor: 'change',
  locale: 'en', symbolUrl: '', colorTheme: 'light', hasTopBar: false, isDataSetEnabled: false,
  isZoomEnabled: false, hasSymbolTooltip: true, isMonoSize: false, width: '100%', height: '100%',
}

/**
 * S&P 500 heatmap embedded from TradingView (not our API: we don't fetch 500 symbols).
 * Optional by design: if the script cannot load (offline, ad blocker) a quiet block takes its place.
 */
export function TradingViewHeatmap({ height = 460 }: { height?: number }) {
  const host = useRef<HTMLDivElement>(null)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    const el = host.current
    if (!el) return
    // Inject on the next tick and cancel on cleanup: React's dev double-mount would otherwise
    // remove the script before it runs, and the orphaned script throws looking for its container.
    const t = setTimeout(() => {
      const script = document.createElement('script')
      script.src = SRC
      script.async = true
      script.type = 'text/javascript'
      script.innerHTML = JSON.stringify(CONFIG)
      script.onerror = () => setFailed(true)
      el.appendChild(script)
    }, 0)
    return () => { clearTimeout(t); el.innerHTML = '<div class="tradingview-widget-container__widget"></div>' }
  }, [])

  return (
    <div>
      {failed ? (
        <div className="grid place-items-center rounded-md border border-dashed bg-muted/40 text-center text-sm text-muted-foreground" style={{ height }}>
          <p>Market heatmap unavailable. It loads from TradingView, which may be blocked or offline.</p>
        </div>
      ) : (
        <div className="tradingview-widget-container" style={{ height }}>
          <div ref={host} className="h-full" style={{ height }}><div className="tradingview-widget-container__widget" /></div>
        </div>
      )}
      <p className="mt-2 text-right text-xs text-muted-foreground">
        <a href="https://www.tradingview.com/heatmap/stock/" rel="noopener nofollow" target="_blank" className="hover:text-primary hover:underline">Stock Heatmap by TradingView</a>
      </p>
    </div>
  )
}
