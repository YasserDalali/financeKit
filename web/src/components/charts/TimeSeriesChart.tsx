import { graphic } from 'echarts/core'
import { EChart, type EChartsOption } from './EChart'
import { fmt } from './format'
import { color, resolve, T } from './theme'

export type Series = { key: string; label: string; color?: string }

type Bound = number | 'auto' | 'dataMin' | 'dataMax'
type Props = {
  data: Record<string, string | number | null>[]
  series: Series[]
  /** x key, ISO dates */
  x?: string
  kind?: 'area' | 'line'
  height?: number
  yFormat?: (v: number) => string
  /** shaded date ranges, e.g. recessions */
  shade?: { start: string; end?: string | null }[]
  refY?: number
  domain?: [Bound, Bound]
  /** wheel/pinch zoom plus a range slider (ECharts dataZoom). Default: on for charts 240px and taller. */
  zoom?: boolean
}

const bound = (b: Bound) => (b === 'auto' ? undefined : b)
// ECharts can call axis/slider formatters with non-date values while it lays out; never throw from a formatter.
const asDate = (v: unknown, f: (iso: string) => string) => { const d = new Date(v as number); return Number.isFinite(d.getTime()) ? f(d.toISOString()) : '' }

/** Price, value, macro and drawdown lines on a time axis. Zooms like a stock chart. */
export function TimeSeriesChart({ data, series, x = 'date', kind = series.length > 1 ? 'line' : 'area', height = 260, yFormat = (v) => fmt.compact(v), shade = [], refY, domain = ['auto', 'auto'], zoom = height >= 240 }: Props) {
  const last = data.at(-1)?.[x] as string | undefined
  const legend = series.length > 1
  const option: EChartsOption = {
    grid: { left: 4, right: 12, top: legend ? 36 : 12, bottom: zoom ? 52 : 8, containLabel: true },
    legend: legend ? { top: 0, left: 0 } : undefined,
    tooltip: { trigger: 'axis', valueFormatter: (v) => yFormat(Number(v)) },
    xAxis: { type: 'time', axisLabel: { formatter: (v: number) => asDate(v, fmt.month) } },
    yAxis: { type: 'value', scale: true, min: bound(domain[0]), max: bound(domain[1]), axisLabel: { formatter: (v: number) => yFormat(v) } },
    dataZoom: zoom ? [{ type: 'inside', throttle: 40 }, { type: 'slider', height: 22, bottom: 8, labelFormatter: (v: number) => asDate(v, fmt.date) }] : [],
    series: series.map((s, i) => {
      const c = resolve(s.color) ?? color(i)
      return {
        type: 'line', name: s.label, showSymbol: false, connectNulls: true, sampling: 'lttb',
        data: data.map((r) => [r[x], r[s.key]]),
        lineStyle: { width: 1.5, color: c }, itemStyle: { color: c },
        areaStyle: kind === 'area' ? { color: new graphic.LinearGradient(0, 0, 0, 1, [{ offset: 0, color: `${c}33` }, { offset: 1, color: `${c}03` }]) } : undefined,
        markArea: i === 0 && shade.length ? { silent: true, itemStyle: { color: 'rgba(91,98,112,0.08)' }, data: shade.map((r) => [{ xAxis: r.start }, { xAxis: r.end ?? last }]) as never } : undefined,
        markLine: i === 0 && refY !== undefined ? { silent: true, symbol: 'none', lineStyle: { color: T.gray400, type: 'dashed' }, label: { show: false }, data: [{ yAxis: refY }] } : undefined,
      }
    }),
  }
  return <EChart option={option} height={zoom ? height + 40 : height} label={series.map((s) => s.label).join(', ')} />
}
