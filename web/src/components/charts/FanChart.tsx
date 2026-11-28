import type { Schema } from '@/api/types'
import { EChart, type EChartsOption } from './EChart'
import { fmt } from './format'
import { T } from './theme'

/** Monte Carlo fan: 5–95 % and 25–75 % bands (stacked areas) with the median path. */
export function FanChart({ bands, start, height = 300 }: { bands: Schema<'MonteCarloBand'>[]; start: number; height?: number }) {
  const days = bands.map((b) => `${Math.round(b.day / 21)}m`)
  const base = { type: 'line' as const, showSymbol: false, lineStyle: { width: 0 }, silent: true }
  const option: EChartsOption = {
    grid: { left: 4, right: 12, top: 32, bottom: 4, containLabel: true },
    legend: { top: 0, left: 0, data: ['5–95 %', '25–75 %', 'Median'] },
    tooltip: { trigger: 'axis', formatter: (ps) => { const i = (ps as { dataIndex: number }[])[0].dataIndex, b = bands[i]
      return `Day ${b.day}<br/>Median <b>${fmt.usdCompact(b.p50)}</b><br/>25–75 % ${fmt.usdCompact(b.p25)} – ${fmt.usdCompact(b.p75)}<br/>5–95 % ${fmt.usdCompact(b.p5)} – ${fmt.usdCompact(b.p95)}` } },
    // Several points share a month, so label each month once.
    xAxis: { type: 'category', data: days, boundaryGap: false, axisLabel: { interval: (i: number) => i === 0 || days[i] !== days[i - 1] } },
    yAxis: { type: 'value', scale: true, axisLabel: { formatter: (v: number) => fmt.usdCompact(v) } },
    series: [
      { ...base, name: 'p5', stack: 'outer', data: bands.map((b) => b.p5) },
      { ...base, name: '5–95 %', stack: 'outer', data: bands.map((b) => b.p95 - b.p5), areaStyle: { color: '#E6E8EC' }, itemStyle: { color: '#E6E8EC' } },
      { ...base, name: 'p25', stack: 'inner', data: bands.map((b) => b.p25) },
      { ...base, name: '25–75 %', stack: 'inner', data: bands.map((b) => b.p75 - b.p25), areaStyle: { color: '#C2C7D0', opacity: 0.8 }, itemStyle: { color: '#C2C7D0' } },
      { type: 'line', name: 'Median', showSymbol: false, data: bands.map((b) => b.p50), lineStyle: { width: 2, color: T.blue600 }, itemStyle: { color: T.blue600 },
        markLine: { silent: true, symbol: 'none', lineStyle: { color: T.gray400, type: 'dashed' }, label: { formatter: 'today', color: T.gray600, fontSize: 11 }, data: [{ yAxis: start }] } },
    ],
  }
  return <EChart option={option} height={height} label="Monte Carlo fan chart" />
}
