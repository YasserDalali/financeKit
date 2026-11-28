import { EChart, type EChartsOption } from './EChart'
import { fmt } from './format'
import { T } from './theme'

export type BarItem = { label: string; value: number | null | undefined; hint?: string }

type Props = {
  data: BarItem[]
  format?: (v: number) => string
  /** green above 0, red below */
  signed?: boolean
  /** dashed reference line, e.g. beta 1.0 or the current price */
  refX?: number
  refLabel?: string
  sort?: boolean
  max?: number
  /** colour each bar green or red by which side of refX it falls: 'worse' = above the line is bad (beta), 'better' = above is good (value vs price) */
  above?: 'worse' | 'better'
}

/** Horizontal bars, one per holding or category. */
export function BarList({ data, format = (v) => fmt.num(v), signed, refX, refLabel, sort = true, max = 12, above }: Props) {
  const rows = (sort ? [...data].sort((a, b) => (b.value ?? -Infinity) - (a.value ?? -Infinity)) : data).filter((d) => d.value !== null && d.value !== undefined).slice(0, max)
  const option: EChartsOption = {
    grid: { left: 4, right: 64, top: refLabel ? 20 : 4, bottom: 4, containLabel: true },
    tooltip: { trigger: 'item', formatter: (p) => { const r = rows[(p as { dataIndex: number }).dataIndex]; return `<b>${r.label}</b><br/>${format(r.value!)}${r.hint ? `<br/><span style="color:${T.gray600}">${r.hint}</span>` : ''}` } },
    xAxis: { type: 'value', show: false, scale: signed || refX !== undefined },
    yAxis: { type: 'category', inverse: true, data: rows.map((r) => r.label), axisLine: { show: false }, axisLabel: { color: T.ink } },
    series: [{
      type: 'bar', barWidth: 14,
      data: rows.map((r) => {
        const v = r.value!
        const color = signed ? (v >= 0 ? T.positive : T.negative)
          : above && refX !== undefined ? ((v > refX) === (above === 'better') ? T.positive : T.negative)
          : T.slate
        return { value: v, itemStyle: { color, borderRadius: v >= 0 ? [0, 2, 2, 0] : [2, 0, 0, 2] } }
      }),
      label: { show: true, position: 'right', color: T.gray600, fontSize: 11, formatter: (p) => format(Number(p.value)) },
      markLine: refX !== undefined ? { silent: true, symbol: 'none', lineStyle: { color: T.ink, type: 'dashed', width: 1 }, label: { show: !!refLabel, formatter: refLabel ?? '', position: 'end', color: T.gray600, fontSize: 11 }, data: [{ xAxis: refX }] } : undefined,
    }],
  }
  return <EChart option={option} height={rows.length * 30 + (refLabel ? 32 : 16)} label="Bar chart" />
}
