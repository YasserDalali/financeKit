import { EChart, type EChartsOption } from './EChart'
import { T } from './theme'

type Props = { value: number | null; max?: number; label: string; caption?: string; height?: number; /** which end is good: green there, red at the other, gray between */ good?: 'low' | 'high' }

/** 0–max score on an open ring: risk score, diversification score. */
export function Gauge({ value, max = 100, label, caption, height = 190, good }: Props) {
  const f = value === null ? 0.5 : value / max, k = good === 'high' ? 1 - f : f
  const tone = !good ? T.blue600 : k < 0.4 ? T.positive : k < 0.7 ? T.slate : T.negative
  const option: EChartsOption = {
    series: [{
      type: 'gauge', min: 0, max, startAngle: 210, endAngle: -30, radius: '96%', center: ['50%', '58%'],
      progress: { show: true, width: 12, roundCap: true, itemStyle: { color: tone } },
      axisLine: { lineStyle: { width: 12, color: [[1, T.gray100]] }, roundCap: true },
      axisTick: { show: false }, splitLine: { show: false }, axisLabel: { show: false }, pointer: { show: false }, anchor: { show: false },
      title: { offsetCenter: [0, '34%'], color: T.gray600, fontSize: 12 },
      detail: { offsetCenter: [0, '0%'], fontSize: 34, fontWeight: 500, color: T.ink, formatter: () => (value === null ? '—' : String(Math.round(value))) },
      data: [{ value: value ?? 0, name: caption ?? label }],
    }],
  }
  return <EChart option={option} height={height} label={`${label}: ${value ?? '—'}`} />
}
