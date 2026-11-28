import { EChart, type EChartsOption } from './EChart'
import { fmt } from './format'
import { color, T } from './theme'

type Props = { data: { name: string; value: number }[]; center?: string; centerLabel?: string; format?: (v: number) => string; height?: number }

/** Allocation split: by account, by asset type, cash vs holdings. */
export function Donut({ data, center, centerLabel, format = (v) => fmt.usd(v), height = 240 }: Props) {
  const option: EChartsOption = {
    tooltip: { trigger: 'item', valueFormatter: (v) => format(Number(v)) },
    legend: { bottom: 0, left: 'center' },
    graphic: center ? [{ type: 'group', left: 'center', top: '36%', children: [
      { type: 'text', style: { text: center, fill: T.ink, font: `500 18px ${T.font}`, align: 'center' }, left: 'center' },
      ...(centerLabel ? [{ type: 'text' as const, top: 24, style: { text: centerLabel, fill: T.gray600, font: `12px ${T.font}`, align: 'center' as const }, left: 'center' as const }] : []),
    ] }] : undefined,
    series: [{ type: 'pie', radius: ['56%', '78%'], center: ['50%', '44%'], avoidLabelOverlap: true, label: { show: false }, itemStyle: { borderColor: T.white, borderWidth: 2, borderRadius: 3 },
      data: data.map((d, i) => ({ ...d, itemStyle: { color: color(i) } })) }],
  }
  return <EChart option={option} height={height} label="Donut chart" />
}
