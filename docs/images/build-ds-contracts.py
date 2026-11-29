# DS-03: the data ports, the waterfall and the sources, as built. Flat UML class diagram.
# Code: backend/marketdata-api/.../{PriceData,ReferenceData,FundamentalsData,MacroData,SignalsData,MarketData,Sourced}.java and
# backend/marketdata/.../store/{MarketDataService,Waterfall,MarketStore,PortBackedMarketData}.java, sources/*.java, yahoo/YahooSource.java.
# Not built (dashed box): Alpaca, SEC Form 4 / 13F / N-PORT bulk sets, BEA, IMF, OECD, Shiller (header of MarketDataService.java).
from html import escape
import blueprint as bp
bp.H = 1190
from blueprint import ACC, INK
import uml
from uml import klass, line, note, package, text

o = uml.sheet('Ports, sources and the waterfall')

# --- marketdata-api: what the domain sees -------------------------------------------------
o.append(package(50, 160, 440, 880, 'MARKETDATA-API  (PURE JAVA, NO VENDORS)'))
API = [('PriceData', ['daily(symbol, from, to)', 'riskFree(tenor, from, to)']),
       ('ReferenceData', ['profile(symbol)', 'peers(symbol, limit)', 'holdings(fund)', 'logo(symbol)']),
       ('FundamentalsData', ['statements(symbol, periodType, years)']),
       ('MacroData', ['series(id)', 'country(iso3, indicator)', 'factors()', 'recessions()', 'trade(reporter, partner, year, hs)']),
       ('SignalsData', ['insiders(symbol)', 'institutional(symbol)', 'filings(symbol)', 'recommendations(symbol)', 'nextEarnings(symbol)'])]
y, api_mid = 196, []
for name, ops in API:
    svg, (x, yy, w, h) = klass(70, y, 300, name, 'interface', ops=ops, lh=16)
    o.append(svg); api_mid.append(yy + h / 2); y += h + 12
svg, (x, yy, w, h) = klass(70, y, 300, 'MarketData', 'interface: valuation port', ops=[
    'fetchDailyPrices, fetchProfile,', 'fetchQuote, fetchFundamentals,', 'fetchMetric, fetchPeers,', 'fetchEtfHoldings'], lh=16)
o.append(svg)
md_mid, md_bottom = yy + h / 2, yy + h
o.append(line(f'M370 {api_mid[0]} H420 V{api_mid[-1]} H370'))
for m in api_mid[1:-1]:
    o.append(line(f'M370 {m} H420'))
o.append(text(70, md_bottom + 22, 'Every answer is Sourced<T>(value, source, fetchedAt, stale),'.replace('<', '&lt;').replace('>', '&gt;'), style='font-size:12px'))
o.append(text(70, md_bottom + 39, 'with canonical records: Close, Profile, Statement, Point, ...', style='font-size:12px'))

# --- marketdata: store, waterfall, sources ---------------------------------------------------
o.append(package(530, 160, 1020, 880, 'MARKETDATA  (STORE, WATERFALL, SOURCES; THE DOMAIN NEVER IMPORTS THIS)'))
svg, ms = klass(570, 196, 360, 'MarketDataService', ops=['implements the five ports', 'one Waterfall.get per resource', 'layer order set per method',
                                                         'sourceAvailability(), freshFor()'], accent=True, lh=16)
o.append(svg)
svg, wf = klass(570, 350, 360, 'Waterfall', attrs=['Layer(source, available, call)', 'Policy(fresh, maxStale, storable)', 'Policy.LIVE_ONLY: never stored'], ops=[
    'get(resource, key, Policy, type, layers)', 'stored copy inside fresh TTL: serve it', 'past TTL, inside max stale: serve stale,',
    '  refresh on a pool of 2 threads', 'else live layers, first non-empty wins', 'else stored copy up to max stale'], accent=True, lh=16)
o.append(svg)
svg, st = klass(570, 584, 360, 'MarketStore', attrs=['Caffeine: 5000 rows, 5 minutes', 'table market_cache (resource, cache_key,', '  payload TEXT, source, fetched_at)'],
                ops=['get(resource, key)', 'put(resource, key, payload, ...)', 'summary()'], lh=16)
o.append(svg)
svg, pb = klass(570, md_mid - 41, 360, 'PortBackedMarketData', ops=['reads PriceData, ReferenceData,', 'FundamentalsData; computes quote, ratios'], lh=16)
o.append(svg)
ms_mid = ms[1] + ms[3] / 2
# implements (dashed, hollow triangle)
o.append(line(f'M570 {ms_mid} H510 V{api_mid[2]} H424', 'dashed', end='tri'))
o.append(text(426, api_mid[2] - 12, 'implements', style='font-size:10.5px'))
o.append(line(f'M570 {md_mid} H372', 'dashed', end='tri'))
o.append(text(402, md_mid - 8, 'implements', style='font-size:10.5px'))
# uses
o.append(line(f'M760 {ms[1]+ms[3]} V{wf[1]-2}', 'dashed', end='open'))
o.append(text(770, ms[1] + ms[3] + 26, 'get()', style='font-size:11px'))
o.append(line(f'M760 {wf[1]+wf[3]} V{st[1]-2}', 'dashed', end='open'))
o.append(text(770, wf[1] + wf[3] + 26, 'reads, writes', style='font-size:11px'))

# sources, one column; MarketDataService builds one Layer per source
SRC = [('SecSource', ['profile, filings, statements,', 'insiders']),
       ('TiingoSource', ['daily prices (needs a key)']),
       ('YahooSource', ['prices, profile, ETF holdings,', 'institutional']),
       ('FinnhubSource', ['logo, peers, insiders, ratings,', 'earnings (needs a key)']),
       ('TreasurySource', ['yields by tenor']),
       ('MacroSources', ['BLS, NY Fed, EIA, FRED,', 'World Bank, French, NBER,', 'Comtrade']),
       ('NportSource', ['fund holdings (SEC N-PORT)'])]
y, smid = 196, []
for name, feeds in SRC:
    svg, (x, yy, w, h) = klass(1020, y, 270, name, attrs=feeds, lh=16)
    o.append(svg); smid.append(yy + h / 2); y += h + 10
o.append(line(f'M930 {ms_mid} H995'))
o.append(line(f'M995 {smid[0]} V{smid[-1]}'))
o.append(text(938, ms_mid - 8, 'layers', style='font-size:11px'))
for m in smid:
    o.append(line(f'M995 {m} H1018', 'dashed', end='open'))
    o.append(line(f'M1290 {m} H1312'))
o.append(line(f'M1312 {smid[0]} V{smid[-1]}'))
svg, hp = klass(1330, 196, 210, 'Http', ops=['spend(source): counts calls', 'per minute, hour, day,', 'month; over budget it throws', 'SourceUnavailableException'], lh=16)
o.append(svg)
o.append(line(f'M1312 {196 + hp[3] / 2} H1328', 'dashed', end='open'))

# not built
PX, PY = 1330, 350
o.append(f'<rect x="{PX}" y="{PY}" width="210" height="136" style="fill:#fff;stroke:{INK};stroke-width:1;stroke-dasharray:4 3"/>')
o.append(text(PX + 12, PY + 22, 'PLANNED, NOT BUILT', 't'))
for i, t in enumerate(['Alpaca (prices)', 'SEC Form 4, 13F, N-PORT', 'bulk sets', 'BEA, IMF, OECD', 'Shiller']):
    o.append(text(PX + 12, PY + 46 + i * 18, escape(t), style='font-size:12px;fill:#0a0b1f'))
o.append(note(1020, 890, 340, ['One Layer per source in each list. The order follows', 'waterfall.md, minus the planned sources.']))

uml.finish(o, 'ds-contracts', 'DS-03 CONTRACTS', view='UML')
