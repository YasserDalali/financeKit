import { EChart, type EChartsOption } from './EChart'
import { fmt } from './format'
import { T } from './theme'

type Props = { data: { name: string; value: number; hint?: string }[]; height?: number; format?: (v: number) => string }

const shades = ['#3D4350', T.gray600, T.slate, '#A3A9B5', '#C2C7D0', '#DDE0E5']

/** Look-through exposure and fund holdings: area = weight. */
export function Treemap({ data, height = 300, format = (v) => fmt.pct(v) }: Props) {
  const rows = [...data].sort((a, b) => b.value - a.value)
  const option: EChartsOption = {
    tooltip: { formatter: (p) => { const d = (p as { data: { name: string; value: number; hint?: string } }).data; return `<b>${d.name}</b><br/>${format(d.value)}${d.hint ? `<br/><span style="color:${T.gray600}">${d.hint}</span>` : ''}` } },
    series: [{
      type: 'treemap', roam: false, nodeClick: false, breadcrumb: { show: false }, width: '100%', height: '100%', top: 0, left: 0,
      itemStyle: { borderColor: T.white, borderWidth: 1, gapWidth: 2, borderRadius: 3 },
      label: { show: true, fontSize: 11, fontWeight: 600, formatter: (p) => `${p.name}\n${format(Number(p.value))}`, overflow: 'truncate' },
      data: rows.map((r, i) => {
        const shade = shades[Math.min(shades.length - 1, Math.floor((i / Math.max(1, rows.length)) * shades.length))]
        return { ...r, itemStyle: { color: shade }, label: { color: i < rows.length / 2 ? T.white : T.ink } }
      }),
    }],
  }
  return <EChart option={option} height={height} label="Treemap" />
}
