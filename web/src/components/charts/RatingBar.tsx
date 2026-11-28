import type { Schema } from '@/api/types'
import { EChart } from './EChart'
import { T } from './theme'

const KEYS = [['strongBuy', 'Strong buy', T.positive], ['buy', 'Buy', T.positiveSoft], ['hold', 'Hold', T.mist], ['sell', 'Sell', T.negativeSoft], ['strongSell', 'Strong sell', T.negative]] as const

/** One-line stacked bar of analyst ratings, for table cells. */
export function RatingBar({ r, width = 128 }: { r: Schema<'RecommendationTrendDto'>; width?: number }) {
  return <EChart width={width} height={14} label={KEYS.map(([k, l]) => `${l} ${r[k]}`).join(', ')} option={{
    animation: false, grid: { left: 0, right: 0, top: 0, bottom: 0 },
    tooltip: { trigger: 'item', confine: true, formatter: (p) => `${(p as { seriesName: string }).seriesName}: ${(p as { value: number }).value}` },
    xAxis: { type: 'value', show: false, max: KEYS.reduce((t, [k]) => t + r[k], 0) || 1 }, yAxis: { type: 'category', show: false, data: [''] },
    series: KEYS.map(([k, l, c]) => ({ type: 'bar', name: l, stack: 'r', barWidth: 10, data: [r[k]], itemStyle: { color: c, borderRadius: 0 } })),
  }} />
}
