import { EChart } from './EChart'
import { fmt } from './format'
import { T } from './theme'

type Props = { q1: number; median: number; q3: number; value: number; format?: (v: number) => string }

/** Where a stock's multiple sits against its peers: box = middle half of peers, line = median, dot = the stock. */
export function QuartileBand({ q1, median, q3, value, format = (v) => fmt.num(v, 1) }: Props) {
  const lo = Math.min(q1, value) * 0.85, hi = Math.max(q3, value) * 1.15
  return (
    <div>
      <EChart height={110} label={`Peer range ${format(q1)} to ${format(q3)}, stock ${format(value)}`} option={{
        grid: { left: 8, right: 8, top: 24, bottom: 24 },
        tooltip: { trigger: 'item' },
        xAxis: { type: 'value', min: lo, max: hi, axisLabel: { formatter: (v: number) => format(v) }, splitLine: { show: false } },
        yAxis: { type: 'category', data: [''], show: false },
        series: [
          { type: 'boxplot', data: [[q1, q1, median, q3, q3]], boxWidth: [26, 26], itemStyle: { color: '#EEF0F3', borderColor: T.slate, borderWidth: 1.5 },
            tooltip: { formatter: () => `Q1 ${format(q1)} · median ${format(median)} · Q3 ${format(q3)}` } },
          { type: 'scatter', data: [[value, 0]], symbolSize: 14, itemStyle: { color: T.blue600, borderColor: T.white, borderWidth: 2 },
            label: { show: true, position: 'top', color: T.blue600, fontWeight: 600, formatter: () => format(value) }, tooltip: { formatter: () => `This stock ${format(value)}` } },
        ],
      }} />
      <p className="text-xs text-muted-foreground">Q1 {format(q1)} · median {format(median)} · Q3 {format(q3)}</p>
    </div>
  )
}
