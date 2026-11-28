/** FinRisk chart tokens (docs/design-system/tokens.css). ECharts needs real colours, not CSS variables. */
export const T = {
  blue50: '#EBEDFF', blue100: '#D6DAFF', blue300: '#7A86F0', blue500: '#2B3BE8', blue600: '#0014DC', blue700: '#0010B0', blue900: '#000A66',
  ink: '#0A0B1F', gray600: '#5B6270', gray400: '#A3A9B5', gray200: '#E1E4E9', gray100: '#EEF0F3', gray50: '#F6F7F9', white: '#FFFFFF',
  positive: '#0E8A5F', negative: '#C8322F', warning: '#B7791F',
  positiveSoft: '#7FC4A4', negativeSoft: '#E8908E', slate: '#7A808C', mist: '#C2C7D0',
  font: 'Phonic, "Hanken Grotesk Variable", "Hanken Grotesk", system-ui, sans-serif',
}

/** Lead series blue, then neutral grays, then green and red. Colour carries meaning; blue is the accent, not the default. */
export const palette = [T.blue600, T.gray600, T.positive, '#A3A9B5', T.negative, T.slate]
export const color = (i: number) => palette[i % palette.length]

// Pages pass colours as CSS variables (e.g. 'var(--negative)'); map them to the same hex values.
const VARS: Record<string, string> = {
  '--chart-1': T.blue600, '--chart-2': T.gray600, '--chart-3': '#A3A9B5', '--chart-4': T.positive, '--chart-5': '#C2C7D0',
  '--positive': T.positive, '--negative': T.negative, '--muted-foreground': T.gray400, '--primary': T.blue600,
}
export const resolve = (c?: string) => (c?.startsWith('var(') ? VARS[c.slice(4, -1).trim()] ?? T.blue600 : c)

const axis = {
  axisLine: { show: true, lineStyle: { color: T.gray200 } },
  axisTick: { show: false },
  axisLabel: { color: T.gray600, fontSize: 11, hideOverlap: true },
  splitLine: { show: true, lineStyle: { color: T.gray100 } },
}

export const theme = {
  color: palette,
  backgroundColor: 'transparent',
  textStyle: { fontFamily: T.font, color: T.gray600 },
  title: { textStyle: { color: T.ink, fontWeight: 500 } },
  legend: { textStyle: { color: T.gray600, fontSize: 12 }, icon: 'roundRect', itemWidth: 10, itemHeight: 10, itemGap: 16 },
  tooltip: {
    backgroundColor: 'rgba(255,255,255,0.96)', borderColor: T.gray200, borderWidth: 1, padding: [8, 12],
    textStyle: { color: T.ink, fontSize: 12 }, extraCssText: 'border-radius:6px;box-shadow:0 8px 24px rgba(10,11,31,.08);backdrop-filter:blur(8px);',
    axisPointer: { lineStyle: { color: T.gray400, type: 'dashed' }, crossStyle: { color: T.gray400 } },
  },
  categoryAxis: { ...axis, splitLine: { show: false } },
  valueAxis: { ...axis, axisLine: { show: false } },
  timeAxis: { ...axis, splitLine: { show: false } },
  dataZoom: {
    borderColor: T.gray200, backgroundColor: T.white, fillerColor: 'rgba(0,20,220,0.08)', dataBackground: { lineStyle: { color: T.gray400 }, areaStyle: { color: T.gray100 } },
    selectedDataBackground: { lineStyle: { color: T.blue600 }, areaStyle: { color: T.blue100 } },
    handleStyle: { color: T.white, borderColor: T.blue600 }, moveHandleStyle: { color: T.blue100 }, textStyle: { color: T.gray600, fontSize: 11 },
    brushStyle: { color: 'rgba(0,20,220,0.1)' },
  },
  line: { symbol: 'none', lineStyle: { width: 1.5 } },
  bar: { itemStyle: { borderRadius: 2 } },
}
