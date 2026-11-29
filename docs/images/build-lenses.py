# UML-STRESS-XRAY: stress test (top) and X-Ray look-through and overlap (bottom), flat UML.
# Facts come from backend/app/.../analytics/StressController.java, Analytics.java, RiskController.java,
# backend/marketdata/.../sources/NportSource.java, store/MarketDataService.java, store/Waterfall.java,
# docs/openapi/finrisk.yaml and web/src/features/{stress,xray}.
import html
import blueprint as bp
bp.H = 1640
from blueprint import ACC, INK
import uml
from uml import Seq, grid, klass, line, note, text

E = html.escape
MONO = uml.MONO
o = uml.sheet('Stress test and X-Ray')


def frame(x0, x1, y0, y1, kind, guard):
    """Combined fragment with its own width (Seq.frame is fixed to lifeline +-90)."""
    w = len(kind) * 9 + 20
    return (f'<rect x="{x0}" y="{y0}" width="{x1-x0}" height="{y1-y0}" style="fill:none;stroke:{INK};stroke-width:1"/>'
            f'<path d="M{x0} {y0+20} H{x0+w} L{x0+w+8} {y0+12} V{y0}" style="fill:#fff;stroke:{INK};stroke-width:1"/>'
            + text(x0 + 8, y0 + 15, kind, 't', style='font-size:10px')
            + text(x0 + w + 16, y0 + 15, E(f'[{guard}]'), style=f'{MONO};font-size:11px'))


def divider(x0, x1, y, label):
    return (f'<line x1="{x0}" y1="{y}" x2="{x1}" y2="{y}" style="stroke:{INK};stroke-width:1;stroke-dasharray:6 4"/>'
            + text(x0 + 8, y + 14, E(f'[{label}]'), style=f'{MONO};font-size:11px'))


# =========================================================================================================
# 1. STRESS TEST (top half)
# =========================================================================================================
o.append(text(60, 160, '1  STRESS TEST   ONE RESULT PER HOLDING', 't'))
o.append(text(60, 178, E('GET /stress/scenarios    POST /accounts/{accountId}/stress'), style=f'{MONO};font-size:11.5px;fill:{INK}'))

s = Seq([('web', 'StressPage', 'web app'), ('sc', 'StressController', 'analytics', 'accent'),
         ('an', 'Analytics', 'analytics'), ('md', 'MarketData', 'PriceData, ReferenceData')],
        x0=130, x1=690, top=196, bottom=650, step=28)
s.msg('web', 'sc', E('POST accounts/{id}/stress'))
s.self_call('sc', 'risk.positions(id)')
s.self_call('sc', 'scenario or shocks')
s.msg('sc', 'an', 'load(pos, 400 days)')
s.msg('an', 'md', 'daily(sym, from)')
s.msg('an', 'sc', 'returns, notices', 'return')
s.gap(16)
loop0 = s.y - 36
s.self_call('sc', 'beta = cov / var, SPY')
s.gap(20)
alt0 = s.y - 36
s.msg('sc', 'md', E('daily(sym, start-7d, end)'))
s.msg('md', 'sc', 'closes', 'return')
alt_mid = s.y - 4
s.gap(32)
s.msg('sc', 'md', 'profile(sym).sector')
s.msg('md', 'sc', 'sector', 'return')
alt1 = s.y - 8
s.gap(16)
s.self_call('sc', 'cap -100%, add pnl')
loop1 = s.y - 12
s.gap(14)
s.msg('sc', 'web', 'StressResultResponse', 'return')
bottom_y = s.y - 10
s.bottom = bottom_y + 6
o += s.svg()
xs = s.x
o.append(frame(xs['sc'] - 82, xs['md'] + 84, loop0, loop1, 'loop', 'each holding'))
o.append(frame(xs['sc'] - 70, xs['md'] + 72, alt0, alt1, 'alt', 'kind = HISTORICAL'))
o.append(divider(xs['sc'] - 70, xs['md'] + 72, alt_mid, 'else FACTOR_SHOCK or custom shocks'))
stress_bottom = s.bottom

# right of the sequence: methods, scenarios, sensitivity
RX = 800
o.append(text(RX, 218, 'ONE HOLDING, THREE METHODS   (HoldingStress.method)', 't'))
g, gh = grid(RX, 228, [128, 232, 392],
             ['METHOD', 'WHEN', 'ESTIMATED RETURN'],
             [['OWN_HISTORY', 'historical, prices cover the window', 'close(end) / close(start) - 1'],
              ['BETA_PROXY', 'historical, no prices of its own', 'beta * SPY return over the window'],
              ['FACTOR_MODEL', 'factor shock or custom shocks', E('beta*market + sR*rates + sO*oil + sI*infl')]],
             rh=26, hh=30, size=12, mono_cols=(0, 2), tint_rows=(2,))
o.append(g)
y = 228 + gh + 26
o.append(text(RX, y, 'GET /stress/scenarios   SIX SCENARIOS', 't'))
g2, g2h = grid(RX, y + 10, [136, 108, 206],
               ['ID', 'KIND', 'WINDOW  |  SHOCKS'],
               [['COVID_2020', 'HISTORICAL', '2020-02-19 to 2020-03-23'],
                ['BEAR_2022', 'HISTORICAL', '2022-01-03 to 2022-10-12'],
                ['Q4_2018', 'HISTORICAL', '2018-09-20 to 2018-12-24'],
                ['MARKET_DOWN_20', 'FACTOR_SHOCK', '-0.20, 0, 0, 0'],
                ['RATES_UP_200BP', 'FACTOR_SHOCK', '-0.05, 0.02, 0, 0'],
                ['OIL_SPIKE', 'FACTOR_SHOCK', '-0.05, 0, 0.60, 0.01']],
               rh=24, hh=28, size=11.5, mono_cols=(0,), tint_rows=())
o.append(g2)
o.append(text(RX, y + 10 + g2h + 16, 'Shocks are {market, rates, oil, inflation} as decimals.', style='font-size:11.5px'))
sens_svg, sb = klass(RX + 470, y + 10, 280, 'SENSITIVITY', 'rule of thumb, not estimated',
                     ops=['sector       rates   oil  infl',
                          'REAL_ESTATE     -6     0    -1',
                          'UTILITIES       -5     0    -1',
                          'FINANCIALS       2     0     0',
                          'ENERGY          -1   0.4     1',
                          'INFO_TECH       -4 -0.05    -2',
                          'CONS_DISCR      -3  -0.1    -2',
                          'BOND            -6     0    -3',
                          'other           -2 -0.03    -1'], lh=16)
o.append(sens_svg.replace('font-size:11px;fill:#0a0b1f', 'font-size:10.5px;fill:#0a0b1f;white-space:pre'))
o.append(text(RX + 470, sb[1] + sb[3] + 16, 'INFO_TECH: INFORMATION_TECHNOLOGY', style=f'{MONO};font-size:10px;fill:#5b6270'))
o.append(text(RX + 470, sb[1] + sb[3] + 30, 'CONS_DISCR: CONSUMER_DISCRETIONARY', style=f'{MONO};font-size:10px;fill:#5b6270'))
o.append(text(RX + 470, sb[1] + sb[3] + 46, 'ret += s[0]*rates + s[1]*oil + s[2]*infl', style=f'{MONO};font-size:10.5px;fill:{INK}'))

# note 1: verified fact for the stress half
n1y = sb[1] + sb[3] + 66
o.append(note(RX, n1y, 750, [
    'The page sends sliders only: market, 10-year rate, oil, inflation. It never sends a scenarioId.',
    'Rates and inflation move in points (0.01 = 1 point). Market and oil move in percent.',
    'The scenario list also feeds the crisis presets, but no preset key matches a scenario id yet.'], accent=True))

# =========================================================================================================
# 2. X-RAY (bottom half)
# =========================================================================================================
Y2 = max(stress_bottom, n1y + 16 + 18 * 3) + 38
o.append(f'<line x1="60" y1="{Y2-22}" x2="1540" y2="{Y2-22}" style="stroke:{INK};stroke-width:1;stroke-dasharray:7 5"/>')
o.append(text(60, Y2 + 4, '2  X-RAY   WHAT YOU OWN THROUGH FUNDS, AND WHERE FUNDS OVERLAP', 't'))
o.append(text(60, Y2 + 22, E('GET /accounts/{accountId}/etf-look-through    GET /accounts/{accountId}/etf-overlap'), style=f'{MONO};font-size:11.5px;fill:{INK}'))

# --- sequence A: the call path -------------------------------------------------
a = Seq([('cl', 'API client', 'GET'), ('rc', 'RiskController', 'analytics'),
         ('an', 'Analytics', 'analytics', 'accent'), ('md', 'MarketData', 'ReferenceData')],
        x0=130, x1=690, top=Y2 + 40, bottom=0, step=28)
a.msg('cl', 'rc', 'GET /etf-look-through')
a.self_call('rc', 'positions(account)')
a.msg('rc', 'an', 'lookThrough(ctx)')
a.gap(16)
l0 = a.y - 36
a.msg('an', 'md', 'holdings(etf)')
a.msg('md', 'an', 'FundHoldings', 'return')
a.self_call('an', 'viaEtf += w * wt')
l1 = a.y - 12
a.gap(16)
a.msg('an', 'rc', 'LookThrough', 'return')
a.gap(16)
p0 = a.y - 36
a.self_call('rc', 'pairs(lt)')
p1 = a.y - 12
a.gap(16)
a.msg('rc', 'cl', 'exposures, unresolved', 'return')
a.bottom = a.y - 10
o += a.svg()
ax = a.x
o.append(frame(ax['rc'] - 82, ax['md'] + 84, l0, l1, 'loop', 'each ETF or FUND'))
o.append(frame(ax['rc'] - 70, ax['an'] + 72, p0, p1, 'opt', 'GET /etf-overlap'))
a_bottom = a.bottom

# --- sequence B: how holdings are fetched ---------------------------------------
BX0, BX1 = 880, 1440
b = Seq([('wf', 'Waterfall', 'fund_holdings'), ('np', 'NportSource', 'layer sec-nport'),
         ('sec', 'SEC EDGAR', 'external'), ('fg', 'OpenFIGI', 'external'), ('yh', 'Yahoo', 'layer yahoo')],
        x0=BX0, x1=BX1, top=Y2 + 40, bottom=0, step=28)
b.n = 0
b.msg('wf', 'np', 'holdings(fund)')
b.msg('np', 'sec', 'fund series id')
b.msg('np', 'sec', 'latest NPORT-P')
b.msg('np', 'sec', 'primary_doc.xml')
b.msg('sec', 'np', 'equity rows', 'return')
b.msg('np', 'fg', 'POST /v3/mapping')
b.msg('fg', 'np', 'ticker per CUSIP', 'return')
b.msg('np', 'wf', 'FundHoldings', 'return')
b.gap(16)
bal0 = b.y - 36
b.msg('wf', 'yh', 'topHoldings')
b.msg('yh', 'wf', 'FundHoldings', 'return')
bal1 = b.y - 10
b.bottom = bal1 + 6
o += b.svg()
bx = b.x
o.append(frame(bx['wf'] - 50, bx['yh'] + 52, bal0, bal1, 'alt', 'sec-nport returns nothing'))
b_bottom = b.bottom

# --- class diagram: what the call builds ----------------------------------------
CY = max(a_bottom, b_bottom) + 28
C0 = 800
fh_svg, fh = klass(C0, CY, 210, 'FundHoldings', 'record', attrs=['fund: String', 'asOf: LocalDate', 'coverage: double', 'holdings: List<Holding>'.replace('<', '&lt;').replace('>', '&gt;')],
                   ops=['Holding(symbol, name, weight)'], lh=17)
lt_svg, lt = klass(C0 + 270, CY, 230, 'LookThrough', 'record', attrs=['exposures: Map&lt;symbol, Exposure&gt;', 'funds: Map&lt;etf, FundHoldings&gt;', 'unresolved: List&lt;String&gt;'],
                   lh=17, accent=True)
ex_svg, ex = klass(C0 + 560, CY, 190, 'Exposure', 'record', attrs=['symbol, name', 'direct: double', 'viaEtf: Map&lt;etf, double&gt;'],
                   ops=['effective()'], lh=17)
o += [fh_svg, lt_svg, ex_svg]
mid = CY + 52
o.append(line(f'M{C0+270} {mid} H{C0+212}', 'dashed', end='open'))
o.append(line(f'M{C0+500} {mid} H{C0+560}', start='dia'))
o.append(text(C0 + 241, mid - 8, 'uses', 'cls' if False else 's', 'middle', 'font-size:10.5px'))
o.append(text(C0 + 530, mid - 8, 'owns', 's', 'middle', 'font-size:10.5px'))
o.append(text(1535, CY + ex[3] + 16, 'effective = direct + sum(viaEtf)', anchor='end', style=f'{MONO};font-size:10.5px;fill:{INK}'))
o.append(text(C0, CY + fh[3] + 16, 'overlap(A, B) = sum of min(wA, wB) over shared symbols', style=f'{MONO};font-size:10.5px;fill:{INK}'))
cls_bottom = CY + max(fh[3], lt[3], ex[3]) + 16

# --- XRayPage (web) ----------------------------------------------------------------
wy = a_bottom + 28
wp_svg, wp = klass(60, wy, 700, 'XRayPage', 'web app, read-only',
                   ops=[E('GET /accounts/{id}/portfolio'),
                        E('POST /portfolios/analyze   {positions, taxRate, benchmark: VT}'),
                        'XRayController runs the same Analytics.lookThrough. Nothing is saved.',
                        'No write call. "Edit positions" links to account settings.'], lh=17)
o.append(wp_svg.replace('font-size:11px;fill:#0a0b1f', 'font-size:11px;fill:#0a0b1f'))

# --- notes ----------------------------------------------------------------------------
ny = max(wy + wp[3], cls_bottom) + 24
o.append(note(60, ny, 700, [
    'Look-through loads no prices. It reads positions and stored fund holdings only.',
    'Holdings are fresh for 30 days. Up to 180 days they are served as stale while a refresh runs.',
    'A fund that no layer can resolve goes to unresolvedEtfs with a data notice.'], accent=True))
o.append(note(800, ny, 560, [
    'Limit: N-PORT reports reach the public about 60 days after the period',
    'ends (see asOf), so look-through shows the fund as it was then.',
    'Unit investment trusts such as SPY and DIA file no N-PORT. Yahoo then',
    'supplies topHoldings, and coverage shows the share of the fund it covers.',
    'CUSIPs that OpenFIGI cannot map drop out, so coverage falls below 1.'], accent=False))

uml.finish(o, 'lenses', 'UML-STRESS-XRAY', view='UML')
print('end y', ny + 16 + 18 * 5, 'H', bp.H)
