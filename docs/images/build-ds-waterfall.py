# DS-02: the source waterfall. Top (flat Sankey): lens -> resource -> source; band width = expected share of
# answers each layer gives, p_k * prod(1 - p_j) over the layers before it, with p = reliability x coverage.
# Bottom (flat): the order for every resource, computed by docs/data-sources/waterfall.py, and the rules.
# Status: this sheet draws the RESEARCH order (waterfall.py). The built order is hand-written per resource in
# backend/marketdata/.../store/MarketDataService.java (header comment: sources not built yet are Alpaca, SEC Form 4 / 13F /
# N-PORT bulk sets, BEA, IMF, OECD, Shiller). Sources that are not built are drawn with a dashed outline.
import os, sys
from html import escape
import blueprint as bp
bp.H = 880
bp.VIEW = (4, 40)
from blueprint import ACC, INK
import uml
from uml import TINT, note, text
sys.path.insert(0, os.path.join(bp.HERE, '..', 'data-sources'))
import waterfall as wf

o = uml.sheet('The source waterfall')
o.append(text(60, 176, 'RESEARCH ORDER. BAND WIDTH = EXPECTED SHARE OF ANSWERS', 't'))
# Sources with code in backend/marketdata (BLS / BEA: BLS only; French / Shiller: French only).
BUILT = {'SEC EDGAR', 'NBER', 'NY Fed', 'US Treasury', 'Tiingo', 'EIA', 'Finnhub', 'BLS / BEA', 'UN Comtrade',
         'World Bank', 'French / Shiller', 'Yahoo', 'FRED'}

def p_of(s, r):
    return wf.RELIABILITY[wf.SOURCES[s][0]] * wf.SUPPLY[s][r]

Y0, Y1 = 200, 640
X_LENS, X_RES, X_SRC, NW = 230, 640, 1180, 14
res = [(lens, r) for lens, items in wf.CONTRACTS.items() for r, _ in items]
gap = 5
unit = (Y1 - Y0 - gap * (len(res) - 1)) / len(res)

flows = []  # (resource index, source, share, rank)
for i, (_, r) in enumerate(res):
    left = 1.0
    for k, s in enumerate(wf.waterfall(r)):
        share = left * p_of(s, r)
        flows.append((i, s, share, k))
        left -= share
    flows.append((i, 'Unanswered', left, 9))

tot = {}
for _, s, sh, _ in flows:
    tot[s] = tot.get(s, 0) + sh
OTHER_B, OTHER_P = 'Other, built', 'Other, planned'
small = sorted(s for s in tot if s != 'Unanswered' and tot[s] < 0.12)
small_b = [s for s in small if s in BUILT]
small_p = [s for s in small if s not in BUILT]
group = lambda s: (OTHER_B if s in BUILT else OTHER_P) if s in small else s
planned = lambda s: s == OTHER_P or (s in tot and s not in BUILT and s != 'Unanswered')
flows = [(i, group(s), sh, k) for i, s, sh, k in flows]
tot = {}
for _, s, sh, _ in flows:
    tot[s] = tot.get(s, 0) + sh
srcs = sorted((s for s in tot if s not in ('Unanswered', OTHER_B, OTHER_P)), key=lambda s: -tot[s]) + [OTHER_B, OTHER_P, 'Unanswered']
sgap = 17
sunit = (Y1 - Y0 - sgap * (len(srcs) - 1)) / len(res)
sy, y = {}, Y0
for s in srcs:
    sy[s] = y; y += tot[s] * sunit + sgap

def band(x0, a0, b0, x1, a1, b1, style):
    m = (x0 + x1) / 2
    return (f'<path d="M{x0} {a0:.1f} C{m} {a0:.1f} {m} {a1:.1f} {x1} {a1:.1f} L{x1} {b1:.1f} '
            f'C{m} {b1:.1f} {m} {b0:.1f} {x0} {b0:.1f} Z" style="{style}"/>')

# lens nodes and lens -> resource bands
ry = [Y0 + i * (unit + gap) for i in range(len(res))]
lenses = list(wf.CONTRACTS)
ly, y = {}, Y0 + 20
lgap = (Y1 - Y0 - 40 - len(res) * unit) / (len(lenses) - 1)
for lens in lenses:
    n = sum(1 for l, _ in res if l == lens)
    ly[lens] = y; y += n * unit + lgap
cur = dict(ly)
for i, (lens, r) in enumerate(res):
    o.append(band(X_LENS + NW, cur[lens], cur[lens] + unit, X_RES, ry[i], ry[i] + unit,
                  f'fill:{INK};fill-opacity:.06;stroke:none'))
    cur[lens] += unit
for lens in lenses:
    n = sum(1 for l, _ in res if l == lens)
    o.append(f'<rect x="{X_LENS}" y="{ly[lens]:.1f}" width="{NW}" height="{n*unit:.1f}" style="fill:{INK}"/>')
    o.append(text(X_LENS - 12, ly[lens] + n * unit / 2 + 4, lens.upper(), 'h', anchor='end', style='font-size:13px'))

# resource -> source bands, stacked at both ends in resource order
rcur = list(ry)
scur = dict(sy)
for i, s, sh, k in sorted(flows, key=lambda f: (srcs.index(f[1]), f[0])):
    pass
for i, s, sh, k in flows:  # resource side, in layer order
    h = sh * unit
    f = list(flows)
order = sorted(range(len(flows)), key=lambda j: (srcs.index(flows[j][1]), flows[j][0]))
src_pos = {}
for j in order:
    i, s, sh, k = flows[j]
    src_pos[j] = scur[s]; scur[s] += sh * sunit
for j, (i, s, sh, k) in enumerate(flows):
    if sh < 1e-4:
        continue
    a0 = rcur[i]; rcur[i] += sh * unit
    a1 = src_pos[j]
    if s == 'Unanswered':
        st = f'fill:none;stroke:{INK};stroke-opacity:.35;stroke-dasharray:3 3;stroke-width:.8'
    elif planned(s):
        st = f'fill:{INK};fill-opacity:.05;stroke:{INK};stroke-opacity:.55;stroke-dasharray:4 3;stroke-width:.8'
    elif k == 0:
        st = f'fill:{ACC};fill-opacity:.30;stroke:none'
    else:
        st = f'fill:{INK};fill-opacity:.16;stroke:none'
    o.append(band(X_RES + NW, a0, a0 + sh * unit, X_SRC, a1, a1 + sh * sunit, st))

for i, (_, r) in enumerate(res):
    o.append(f'<rect x="{X_RES}" y="{ry[i]:.1f}" width="{NW}" height="{unit:.1f}" style="fill:{INK}"/>')
    o.append(text(X_RES + NW + 8, ry[i] + unit / 2 + 4, r, style=f'{uml.MONO};font-size:11px;fill:{INK}'))
for s in srcs:
    h = tot[s] * sunit
    fill = INK if s != 'Unanswered' and not planned(s) else '#fff'
    dash = 'stroke-dasharray:4 3;' if planned(s) else ''
    o.append(f'<rect x="{X_SRC}" y="{sy[s]:.1f}" width="{NW}" height="{max(h,1.5):.1f}" style="fill:{fill};stroke:{INK};stroke-width:{1.2 if planned(s) else .8};{dash}"/>')
    o.append(text(X_SRC + NW + 10, sy[s] + max(h, 1.5) / 2 + 4, f'{s}', 'h', style='font-size:12.5px')
             + text(X_SRC + NW + 160, sy[s] + max(h, 1.5) / 2 + 4, f'{tot[s]:.2f}', style=f'{uml.MONO};font-size:11.5px'))

# notes under the chart
fy = Y1 + 34
for i, line in enumerate([
        'Other, built: ' + ', '.join(small_b) + '.   Other, planned: ' + ', '.join(small_p) + '.',
        'Dashed nodes have no code yet. BEA and Shiller are also planned: they share a solid node with BLS and French. The built order is in MarketDataService.',
        'Built names: sector = profile, etf_holdings = fund_holdings, us_macro and commodities = macro_series, global_macro = country_series, factor_history = factors,',
        'recession = recessions, earnings_calendar = earnings. ratios are computed from statements and prices. dividends has no feed. FRED is built as the last resort, live only.']):
    o.append(text(60, fy + i * 18, escape(line), style='font-size:11.5px'))

# legend
lyy = 182
o.append(f'<rect x="700" y="{lyy-10}" width="22" height="10" style="fill:{ACC};fill-opacity:.30"/>'
         + text(728, lyy, '1st layer', style='font-size:11.5px')
         + f'<rect x="800" y="{lyy-10}" width="22" height="10" style="fill:{INK};fill-opacity:.16"/>'
         + text(828, lyy, 'fallback', style='font-size:11.5px')
         + f'<rect x="900" y="{lyy-10}" width="22" height="10" style="fill:#fff;stroke:{INK};stroke-dasharray:4 3;stroke-width:1"/>'
         + text(928, lyy, 'planned, not built', style='font-size:11.5px')
         + f'<path d="M1070 {lyy-5} h22" style="stroke:{INK};stroke-dasharray:3 3;stroke-width:.8"/>'
         + text(1098, lyy, 'unanswered', style='font-size:11.5px')
         + text(X_SRC + NW + 160, lyy, 'answers', 't', style='font-size:10.5px'))

uml.finish(o, 'ds-waterfall', 'DS-02 WATERFALL', view='AXO 4/40')
