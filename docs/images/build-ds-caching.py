# DS-04: what we store, how long it stays valid, and what we may keep. Top (3D): the read order of Waterfall.get.
# Bottom (flat): freshness per resource, as built in MarketDataService (Policy per resource) and DataController (layers).
# Code: backend/marketdata/.../store/{Waterfall,MarketStore,MarketDataService}.java, db/migration/V1__init.sql.
# One table holds everything: market_cache(resource, cache_key, payload TEXT json, source, fetched_at). No delta fetch.
from html import escape
import blueprint as bp
bp.H = 1020
bp.VIEW, bp.TILE_H = (8, 60), 26
from blueprint import ACC, INK, badge, card, face, platform, tile, wire
import uml
from uml import grid, text

o = uml.sheet('What we store, and for how long')
PW, PD = 1100, 400
bp.fit(PW, PD, (60, 170, 1545, 525), h=26)
o.append(platform(0, PW, PD))
H = bp.TILE_H
RA, RB, D = 25, 225, 150
tiles = [
    (0, RA, 160, D, card('app-window', 'CALLER', 'resource and key', lines=['PriceData.daily,', 'and four ports']), False),
    (240, RA, 220, D, card('git-fork', 'WATERFALL', 'Waterfall.get', lines=['one Policy per resource']), False),
    (540, RA, 200, D, card('cpu', 'CAFFEINE', 'in MarketStore', lines=['5000 rows, 5 min', 'saves db reads']), False),
    (820, RA, 240, D, card('database', 'MARKET_CACHE', 'one table, all resources', ACC, lines=['payload JSON text', 'source, fetched_at']), True),
    (240, RB, 220, D, card('cpu', 'REFRESH POOL', '2 threads, fixed', lines=['in-flight set in memory', 'one refresh per key']), False),
    (820, RB, 240, D, card('network', 'LIVE LAYERS', 'in order', lines=['first non-empty', 'answer wins']), False),
]
for x, y, w, d, inner, acc in sorted(tiles, key=lambda t: bp.depth(t[0], t[1])):
    o.append(tile(x, y, w, d, 0, inner, acc))
m = RA + 70
dash = 'stroke-dasharray:6 4'
o.append(face(H) +
         wire(f'M160 {m} H238') + wire(f'M460 {m} H538') + wire(f'M740 {m} H818') +
         wire(f'M300 {RA+D} V{RB-2}', dash) + wire(f'M460 {RB+70} H818', dash) +
         wire(f'M400 {RA+D} V{RA+D+15} H900 V{RB-2}') + wire(f'M1000 {RB-2} V{RA+D+2}') +
         badge(1, 199, m) + badge(2, 499, m) + badge(3, 300, RA + D + 15) + badge(4, 640, RB + 70) +
         badge(5, 650, RA + D + 15) + badge(6, 1000, RA + D + 15) + '</g>')

ky = 560
o.append(text(60, ky, 'READ ORDER', 't'))
steps = ['The caller asks the waterfall for one resource and key.',
         'The store reads Caffeine, then market_cache. A row inside its fresh TTL is served.',
         'Past the TTL, inside max stale: the row is served at once with stale=true.',
         'A refresh is queued on the pool. The pool runs the live layers in the background.',
         'No usable row: the live layers run in order. The first non-empty answer wins.',
         'That answer is written to market_cache and Caffeine. FRED is never written.']
for i, s in enumerate(steps):
    col, row = divmod(i, 3)
    x, y = 60 + col * 700, ky + 26 + row * 22
    o.append(text(x, y, f'{i+1}', style=f'font-size:12.5px;font-weight:700;fill:{ACC}') + text(x + 22, y, escape(s), style='font-size:12.5px;fill:#0a0b1f'))
o.append(text(60, ky + 26 + 3 * 22 + 4,
              'All layers fail: the stored copy is served up to max stale, flagged stale. Past that, the answer is empty. '
              'Prices: the whole adjusted 10-year window is fetched again on refresh.', style='font-size:12.5px;fill:#0a0b1f'))

# freshness per resource: (resource, layers, fresh, max stale)
ROWS = [('prices', 'tiingo, yahoo', '1 day', '14 days'), ('risk_free', 'treasury', '1 day', '30 days'),
        ('profile', 'sec, yahoo', '90 days', '365 days'), ('logo', 'finnhub', '365 days', '3650 days'),
        ('peers', 'finnhub', '30 days', '365 days'), ('fund_holdings', 'sec-nport, yahoo', '30 days', '180 days'),
        ('statements', 'sec', '7 days', '365 days'), ('macro_series', 'bls, nyfed, treasury, eia', '30 days', '90 days'),
        ('macro_series_fred', 'fred (last resort)', 'live only', 'none'),
        ('country_series', 'worldbank', '30 days', '730 days'), ('factors', 'french', '30 days', '365 days'),
        ('recessions', 'nber', '180 days', '3650 days'), ('trade_flows', 'comtrade', '30 days', '730 days'),
        ('insiders', 'sec, finnhub', '1 day', '30 days'), ('institutional', 'yahoo', '90 days', '180 days'),
        ('filings', 'sec', '1 day', '30 days'), ('ratings', 'finnhub', '7 days', '90 days'),
        ('earnings', 'finnhub', '1 day', '30 days')]
head = ['RESOURCE', 'LAYERS, IN ORDER', 'FRESH', 'MAX STALE']
widths = [135, 180, 70, 95]
y0 = 700
o.append(text(60, y0 - 14, 'FRESHNESS PER RESOURCE', 't'))
for k in range(3):
    part = ROWS[k * 6:(k + 1) * 6]
    svg, _ = grid(60 + k * 500, y0, widths, head, [[escape(c) for c in r] for r in part], rh=24, hh=30, size=12, mono_cols=(0, 1),
                  tint_rows=([2] if k == 1 else []))
    o.append(svg)
uml.finish(o, 'ds-caching', 'DS-04 CACHING', view='AXO 8/60')
