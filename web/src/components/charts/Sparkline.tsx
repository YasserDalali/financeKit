import { EChart } from './EChart'
import { T } from './theme'

/** Tiny trend line for table rows. Green when the period ends up, red when down. */
export function Sparkline({ values, width = 96, height = 28 }: { values: number[]; width?: number; height?: number }) {
  if (values.length < 2) return null
  const c = values.at(-1)! >= values[0] ? T.positive : T.negative
  return <EChart width={width} height={height} label="Trend" option={{
    animation: false, grid: { left: 0, right: 0, top: 2, bottom: 2 },
    xAxis: { type: 'category', show: false, data: values.map((_, i) => i) }, yAxis: { type: 'value', show: false, scale: true },
    series: [{ type: 'line', data: values, showSymbol: false, silent: true, lineStyle: { width: 1.25, color: c } }],
  }} />
}
