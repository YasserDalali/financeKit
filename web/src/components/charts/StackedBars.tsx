import { EChart, type EChartsOption } from './EChart'
import { fmt } from './format'
import { color, resolve } from './theme'
import type { Series } from './TimeSeriesChart'

type Props = {
  data: Record<string, string | number | null>[]
  series: Series[]
  x: string
  stacked?: boolean
  height?: number
  yFormat?: (v: number) => string
  xFormat?: (v: string) => string
}

/** Stacked (ratings, buys vs sells) or grouped (revenue vs net income) bars over periods. */
export function StackedBars({ data, series, x, stacked = true, height = 240, yFormat = (v) => fmt.compact(v), xFormat = (v) => v }: Props) {
  const option: EChartsOption = {
    grid: { left: 4, right: 8, top: series.length > 1 ? 36 : 12, bottom: 4, containLabel: true },
    legend: series.length > 1 ? { top: 0, left: 0 } : undefined,
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, valueFormatter: (v) => yFormat(Number(v)) },
    xAxis: { type: 'category', data: data.map((r) => xFormat(String(r[x]))) },
    yAxis: { type: 'value', axisLabel: { formatter: (v: number) => yFormat(v) } },
    series: series.map((s, i) => ({ type: 'bar', name: s.label, stack: stacked ? 'a' : undefined, barMaxWidth: 36, itemStyle: { color: resolve(s.color) ?? color(i) }, data: data.map((r) => r[s.key]) })),
  }
  return <EChart option={option} height={height} label={series.map((s) => s.label).join(', ')} />
}
