import type { Schema } from '@/api/types'
import { EChart, type EChartsOption } from '@/components/charts/EChart'
import { T } from '@/components/charts/theme'
import { sourceName } from '@/components/FreshnessBadge'

type Resource = Schema<'ResourceStatus'>

export const resourceName = (r: string) => r.replaceAll('_', ' ').replace(/^us /, 'US ').replace(/^\w/, (c) => c.toUpperCase())

/** Which app pages read each resource. Static: it mirrors the routes, not the API. */
const PAGES: Record<string, string[]> = {
  prices: ['Holdings', 'Risk', 'Stress test', 'X-Ray', 'Security'],
  statements: ['Fundamentals', 'Valuation'],
  profile: ['Security', 'Logos'],
  us_macro: ['Macro'],
  fund_holdings: ['X-Ray', 'Fund holdings'],
  insiders: ['Intel'],
}

/** Real volumes: everything stored → each resource → fresh or stale. Width = stored items. */
export function StorageSankey({ resources }: { resources: Resource[] }) {
  const total = resources.reduce((t, r) => t + r.storedKeys, 0)
  const links = resources.flatMap((r) => [
    { source: 'Stored data', target: resourceName(r.resource), value: r.storedKeys },
    { source: resourceName(r.resource), target: 'Fresh', value: r.storedKeys - r.staleKeys },
    { source: resourceName(r.resource), target: 'Stale', value: r.staleKeys },
  ]).filter((l) => l.value > 0)
  const nodes = [
    { name: 'Stored data', itemStyle: { color: T.ink } },
    ...resources.filter((r) => r.storedKeys > 0).map((r) => ({ name: resourceName(r.resource), itemStyle: { color: T.blue600 } })),
    { name: 'Fresh', itemStyle: { color: T.positive } },
    ...(resources.some((r) => r.staleKeys > 0) ? [{ name: 'Stale', itemStyle: { color: T.warning } }] : []),
  ]
  const option: EChartsOption = {
    animation: false,
    tooltip: { trigger: 'item', formatter: (p) => { const d = (p as { data: { source?: string; target?: string; value?: number; name?: string } }).data
      return d.source ? `${d.source} → ${d.target}<br/><b>${d.value}</b> items` : `<b>${d.name}</b>` } },
    series: [{ type: 'sankey', left: 4, right: 64, top: 8, bottom: 8, nodeWidth: 12, nodeGap: 10, draggable: false, emphasis: { focus: 'adjacency' },
      label: { color: T.ink, fontSize: 12 }, lineStyle: { color: 'gradient', opacity: 0.28, curveness: 0.5 },
      data: nodes, links }],
  }
  return total ? <EChart option={option} height={320} label="Sankey: stored items per resource, fresh or stale" /> : <p className="py-10 text-center text-sm text-muted-foreground">Nothing stored yet.</p>
}

/** Topology: sources → resources (solid = first choice, dashed = fallback) → the app pages that read them. */
export function DataFlowGraph({ resources }: { resources: Resource[] }) {
  const sources = [...new Set(resources.flatMap((r) => r.layers))]
  const pages = [...new Set(resources.flatMap((r) => PAGES[r.resource] ?? []))]
  const col = (list: string[], x: number, kind: string, color: string, symbol: string) =>
    list.map((name, i) => ({ id: `${kind}:${name}`, name: kind === 'src' ? sourceName(name) : kind === 'res' ? resourceName(name) : name, x, y: list.length === 1 ? 50 : (i / (list.length - 1)) * 100,
      symbol, symbolSize: kind === 'res' ? 16 : 10, itemStyle: { color }, label: { position: (kind === 'src' ? 'left' : kind === 'page' ? 'right' : 'top') as 'left' | 'right' | 'top' } }))
  const nodes = [
    ...col(sources, 0, 'src', T.gray600, 'circle'),
    ...col(resources.map((r) => r.resource), 50, 'res', T.blue600, 'roundRect'),
    ...col(pages, 100, 'page', T.ink, 'circle'),
  ]
  const links = [
    ...resources.flatMap((r) => r.layers.map((l, i) => ({ source: `src:${l}`, target: `res:${r.resource}`,
      lineStyle: { color: i === 0 ? T.blue600 : T.gray400, type: i === 0 ? 'solid' as const : 'dashed' as const, width: i === 0 ? 1.6 : 1, opacity: i === 0 ? 0.8 : 0.6 },
      tip: `${sourceName(l)} → ${resourceName(r.resource)} (${i === 0 ? 'first choice' : `fallback ${i}`})` }))),
    ...resources.flatMap((r) => (PAGES[r.resource] ?? []).map((pg) => ({ source: `res:${r.resource}`, target: `page:${pg}`,
      lineStyle: { color: T.gray400, width: 1, opacity: 0.7 }, tip: `${resourceName(r.resource)} → ${pg}` }))),
  ]
  const option: EChartsOption = {
    animation: false,
    tooltip: { trigger: 'item', formatter: (p) => { const d = (p as { dataType: string; data: { tip?: string; name?: string } }); return d.dataType === 'edge' ? d.data.tip ?? '' : `<b>${d.data.name}</b>` } },
    series: [{ type: 'graph', layout: 'none', left: 110, right: 120, top: 24, bottom: 16, roam: false, edgeSymbol: ['none', 'arrow'] as [string, string], edgeSymbolSize: 5,
      label: { show: true, color: T.ink, fontSize: 12 }, emphasis: { focus: 'adjacency', lineStyle: { width: 2 } },
      data: nodes, links }],
  }
  return <EChart option={option} height={Math.max(320, Math.max(sources.length, pages.length) * 30)} label="Data flow from sources to resources to pages" />
}
