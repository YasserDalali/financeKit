import ReactEChartsCore from 'echarts-for-react/lib/core'
import * as echarts from 'echarts/core'
import { BarChart, BoxplotChart, GaugeChart, GraphChart, HeatmapChart, LineChart, PieChart, SankeyChart, ScatterChart, TreemapChart } from 'echarts/charts'
import { DataZoomComponent, GraphicComponent, GridComponent, LegendComponent, MarkAreaComponent, MarkLineComponent, TooltipComponent, VisualMapComponent } from 'echarts/components'
import { SVGRenderer } from 'echarts/renderers'
import type { EChartsOption } from 'echarts'
import { theme } from './theme'

echarts.use([LineChart, BarChart, PieChart, GaugeChart, HeatmapChart, TreemapChart, BoxplotChart, ScatterChart, SankeyChart, GraphChart,
  GridComponent, TooltipComponent, LegendComponent, DataZoomComponent, MarkAreaComponent, MarkLineComponent, VisualMapComponent, GraphicComponent, SVGRenderer])
echarts.registerTheme('finrisk', theme)

type Props = { option: EChartsOption; height: number; width?: number | string; onEvents?: Record<string, (p: never) => void>; label?: string }

const reduced = typeof matchMedia !== 'undefined' && matchMedia('(prefers-reduced-motion: reduce)').matches

/** The one chart primitive: Apache ECharts with the FinRisk theme, SVG renderer. */
export function EChart({ option, height, width = '100%', onEvents, label }: Props) {
  return (
    // height is the minimum; inside a stretched card body (flex column) the chart grows to fill the row.
    <div role="img" aria-label={label} className="flex flex-1 flex-col" style={{ minHeight: height, width }}>
      <ReactEChartsCore echarts={echarts} option={{ animationDuration: reduced ? 0 : 500, animationEasing: 'cubicOut', ...option }} theme="finrisk"
        opts={{ renderer: 'svg' }} notMerge lazyUpdate style={{ height: '100%', minHeight: height, width, flex: 1 }} onEvents={onEvents} />
    </div>
  )
}

export type { EChartsOption }
