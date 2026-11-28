import { EChart, type EChartsOption } from './EChart'
import { fmt } from './format'
import { T } from './theme'

type Props = {
  labels: string[]
  /** column labels when they differ from the row labels (rows × columns matrix) */
  columns?: string[]
  /** matrix[row][column], values in [min, max]; null = no value */
  matrix: (number | null)[][]
  min?: number
  max?: number
  format?: (v: number) => string
  height?: number
  /** risk: high values are bad (green → red). neutral: no good or bad (gray → blue). */
  scheme?: 'risk' | 'neutral'
}

/** Correlation matrix, ETF overlap, factor loadings by holding. Risk scheme: green (diversifying) → red (concentrated). */
export function Heatmap({ labels, columns = labels, matrix, min = -1, max = 1, format = (v) => fmt.num(v), height, scheme = 'risk' }: Props) {
  const data = labels.flatMap((_, i) => columns.map((_, j) => [j, i, matrix[i]?.[j] ?? '-']))
  const option: EChartsOption = {
    grid: { left: 4, right: 8, top: 28, bottom: 4, containLabel: true },
    tooltip: { formatter: (p) => { const [j, i, v] = (p as unknown as { value: [number, number, number] }).value; return `${labels[i]} × ${columns[j]}<br/><b>${typeof v === 'number' ? format(v) : '—'}</b>` } },
    xAxis: { type: 'category', position: 'top', data: columns, splitArea: { show: false }, axisLine: { show: false }, axisLabel: { color: T.ink, interval: 0, rotate: columns.length > 8 ? 40 : 0 } },
    yAxis: { type: 'category', inverse: true, data: labels, axisLine: { show: false }, axisLabel: { color: T.ink } },
    visualMap: { show: false, min, max, inRange: { color: scheme === 'neutral' ? [T.slate, '#F7F8FB', T.blue600] : min < 0 ? [T.positive, '#F4F5F7', T.negative] : ['#F4F5F7', T.negative] } },
    series: [{ type: 'heatmap', data, itemStyle: { borderColor: T.white, borderWidth: 2, borderRadius: 3 },
      label: { show: columns.length <= 10, fontSize: 11, color: T.ink, formatter: (p) => { const v = (p.value as number[])[2]; return typeof v === 'number' ? format(v) : '' } },
      emphasis: { itemStyle: { borderColor: T.ink, borderWidth: 1 } } }],
  }
  return <EChart option={option} height={height ?? Math.max(220, labels.length * 36 + 60)} label="Heatmap" />
}
