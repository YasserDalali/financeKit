# UML-VALUATION: how a stock gets a fair value. Flat class diagram of the valuation module and the marketdata-api port.
# Facts come from backend/valuation (pom.xml, domain, application, web), backend/marketdata-api, and
# backend/marketdata/.../store/PortBackedMarketData.java. Endpoint list: docs/openapi/finrisk.yaml.
import html
import blueprint as bp
bp.H = 1330
from blueprint import ACC, INK
import uml
from uml import grid, klass, line, note, package, text

E = html.escape
o = uml.sheet('Valuation lens')


def K(x, y, w, name, stereo=None, attrs=(), ops=(), accent=False, step=None):
    """klass() with escaped text and an optional step number in the header."""
    nb = lambda t: E(t[:len(t) - len(t.lstrip())].replace(' ', '\u00a0') + t.lstrip())  # keep leading spaces
    svg, box = klass(x, y, w, E(name), stereo, [nb(a) for a in attrs], [nb(p) for p in ops], accent, lh=17)
    if step:
        svg += text(x + w - 10, y + (34 if stereo else 20), str(step), anchor='end',
                    style=f'font-size:13px;font-weight:700;fill:{ACC}')
    o.append(svg)
    return box


# --- column A: marketdata-api, what the module sees ----------------------------------------------
AX, AW = 50, 380
o.append(package(AX, 160, AW, 670, 'MARKETDATA-API  (PURE JAVA, NO VENDOR)'))
md = K(66, 196, 348, 'MarketData', 'interface port', ops=[
    'fetchProfile(symbol): CompanyProfile',
    'fetchPeers(symbol, limit): List<Peer>',
    'fetchMetric(symbol, metric):',
    '   Optional<BigDecimal>',
    'fetchQuote(symbol): Optional<Quote>',
    'fetchFundamentals(symbol):',
    '   Optional<Fundamentals>',
    'also: fetchDailyPrices, fetchEtfHoldings'])
y = md[1] + md[3] + 16
q = K(66, y, 168, 'Quote', 'record', attrs=['symbol', 'price', 'sharesOutstanding', 'lastDividend'])
f = K(246, y, 168, 'Fundamentals', 'record', attrs=['freeCashFlow', 'sharesOutstanding', 'eps', 'epsGrowth'])
y2 = y + max(q[3], f[3]) + 16
p = K(66, y2, 168, 'CompanyProfile', 'record', attrs=['symbol', 'sector', 'industry', 'companyName'])
pe = K(246, y2, 168, 'Peer', 'record', attrs=['symbol', 'companyName'])
vm = K(246, y2 + pe[3] + 12, 168, 'ValuationMetric', 'enum', attrs=['PE, PB, PS', 'EV_EBITDA'])
a_bottom = max(p[1] + p[3], vm[1] + vm[3])
o.append(text(70, a_bottom + 22, 'Quote and Fundamentals fields may all be null.', style='font-size:11.5px'))
o.append(text(70, a_bottom + 39, 'Empty Optional or list = no data, never an error.', style='font-size:11.5px'))

# --- column B: web and application ----------------------------------------------------------------
BX, BW = 480, 330
o.append(package(BX - 16, 160, BW + 32, 670, 'VALUATION  WEB  AND  APPLICATION'))
ctl = K(BX, 196, BW, 'ValuationController', 'RestController /api/v1/valuation', ops=[
    'POST /dcf     -> DcfOutcome',
    'POST /ddm     -> DdmOutcome',
    'POST /lynch   -> LynchOutcome',
    'POST /analyze -> PeerOutcome',
    'POST /compare -> CompareOutcome'], step=1)
sy = ctl[1] + ctl[3] + 34
svc = K(BX, sy, BW, 'ValuationService', 'Service', attrs=['marketData: MarketData', 'PEER_LIMIT = 50'], ops=[
    'dcf(DcfCommand): DcfOutcome',
    'ddm(DdmCommand): DdmOutcome',
    'lynch(LynchCommand): LynchOutcome',
    'analyze(PeerCommand): PeerOutcome',
    'compare(CompareCommand): CompareOutcome'], accent=True, step='2 3 4 5 6')
cy = svc[1] + svc[3] + 22
cmp_ = K(BX, cy, BW, 'Compare and Peer records', 'records', attrs=[
    'CompareCommand(peer: PeerCommand,', '                dcf: DcfCommand)',
    'CompareOutcome(peer: PeerOutcome, price,', '               dcf: DcfResult, verdict)',
    'PeerOutcome(ticker, sector, metric, value,', '            quartiles, signal)'])
o.append(line(f'M{BX + BW/2} {ctl[1]+ctl[3]} V{svc[1]-2}', 'dashed', end='open'))
o.append(text(BX + BW/2 + 10, ctl[1] + ctl[3] + 28, 'calls', style='font-size:11px'))
# service -> MarketData (port), straight across the channel
sy_arrow = md[1] + md[3] - 12
o.append(line(f'M{BX} {sy_arrow} H{md[0]+md[2]+2}', 'dashed', end='open'))
o.append(text(AX + AW + 8, sy_arrow - 8, 'uses', style='font-size:11px;fill:#0a0b1f'))

# --- columns C and D: domain ------------------------------------------------------------------------
DX = 860
o.append(package(DX, 160, 690, 670, 'VALUATION.DOMAIN  (PLAIN JAVA, STATIC FUNCTIONS, NO SPRING)'))
CX, CW = DX + 16, 322
DX2 = CX + CW + 16
dcf = K(CX, 196, CW, 'DcfModel', 'multi-stage cash flow', attrs=[
    'in  fcf, sharesOutstanding',
    'in  stages: GrowthStage(years, rate)',
    'in  discountRate, terminalGrowthRate',
    'in  price (optional)'], ops=[
    'compute(DcfInput): DcfResult',
    'terminal = FCF x (1+g) / (r - g)',
    'out intrinsicValue, pvFcf, pvTerminal',
    'out upside = (value - price) / price'], step=5)
ddm = K(CX, dcf[1] + dcf[3] + 14, CW, 'DdmModel', 'dividend discount', attrs=[
    'in  dividendPerShare (D0, > 0)',
    'in  discountRate, terminalGrowthRate',
    'in  highGrowthYears, highGrowthRate',
    '    (both or neither, 1 to 100 years)',
    'in  price (optional)'], ops=[
    'compute(DdmInput): DdmResult',
    'no high growth = Gordon growth',
    'with high growth = two-stage',
    'out intrinsicValue, pvDividends,',
    '    pvTerminal, upside'])
rates = K(CX, ddm[1] + ddm[3] + 14, CW, 'Rates', 'static', ops=[
    'requireDiscountAboveTerminal(r, g)',
    'used by DcfInput, DdmInput, service'])
ly = K(DX2, 196, CW, 'LynchModel', 'Peter Lynch fair value', attrs=[
    'in  eps (> 0)',
    'in  growthRate (> 0, 0.15 = 15%)',
    'in  dividendYield',
    'in  price (optional)'], ops=[
    'compute(LynchInput): LynchResult',
    'fairValue = eps x growthRate x 100',
    'out pe, peg, lynchRatio, upside',
    '    null when no price is known'])
ps = K(DX2, ly[1] + ly[3] + 14, CW, 'PeerStats', 'peer quartiles', attrs=[
    'in  List<Double> of peer values',
    '    needs 4 values that are not null'], ops=[
    'of(values): PeerStats',
    'quartiles(): q1, median, q3',
    'signal(value): ValuationSignal',
    '   < q1 UNDERVALUED, > q3 OVERVALUED,',
    '   else FAIRLY_VALUED'], step=4)
vd = K(DX2, ps[1] + ps[3] + 14, CW, 'Verdict', 'enum, 9 values', attrs=[
    'STRONG_BUY .. HOLD .. STRONG_SELL'], ops=[
    'of(signal, upside): Verdict',
    'upside beyond +/-10% moves one notch',
    'null upside counts as 0'], step=6)
# the service reaches every domain class: one arrow to the package edge
o.append(line(f'M{BX+BW} {svc[1]+60} H{DX-2}', 'dashed', end='open'))
o.append(text(BX + BW + 17, svc[1] + 46, 'calls', style='font-size:10.5px'))
dom_bottom = max(rates[1] + rates[3], vd[1] + vd[3])
o.append(text(CX, dom_bottom + 26, 'in = input record field.  out = result record field.', style='font-size:11.5px'))
o.append(text(CX, dom_bottom + 43, 'Rates fail with IllegalArgument: HTTP 400.', style='font-size:11.5px'))

# --- feed table ---------------------------------------------------------------------------------------
GY = 872
o.append(text(60, GY, 'WHAT FEEDS EACH MODEL  (PortBackedMarketData, module marketdata, implements the port)', 't'))
rows = [
    ['DCF', 'discountRate, terminalGrowthRate, growthRate or stages, projectionYears (default 10)',
     'fcf, sharesOutstanding, price',
     'FCF = OPERATING_CASH_FLOW - CAPEX. Shares = SHARES_DILUTED. Price = last close.'],
    ['DDM', 'discountRate, terminalGrowthRate, highGrowthYears with highGrowthRate',
     'dividendPerShare, price',
     'DIVIDENDS_PER_SHARE of the latest ANNUAL statement. Price = last close.'],
    ['LYNCH', 'eps, growthRate, dividendPerShare (all optional)',
     'eps, growthRate, dividend, price',
     'EPS_DILUTED. Growth = EPS CAGR over up to 5 fiscal years (null if an end is not positive).'],
    ['PEERS', 'ticker, metric: PE, PB, PS or EV_EBITDA',
     'up to 50 peers, peer metrics, own metric',
     'PE = price / EPS_DILUTED. PB, PS: market cap over EQUITY, REVENUE. EV_EBITDA from debt, cash.'],
]
gsvg, gh = grid(60, GY + 14, [70, 520, 290, 600], ['MODEL', 'YOU SEND', 'LOOKED UP WHEN MISSING', 'VALUE COMES FROM'],
                [[E(c) for c in r] for r in rows], rh=28, size=11.5)
o.append(gsvg)

# --- flow ---------------------------------------------------------------------------------------------------
FY = GY + 14 + gh + 44
o.append(text(60, FY, 'FLOW: POST /api/v1/valuation/compare', 't'))
steps = [
    'Controller checks CompareRequest, upper-cases the ticker, reads the metric, sets projectionYears to 10 if missing.',
    'compare() runs analyze(): fetchProfile. An unknown ticker gives 404.',
    'fetchPeers(ticker, 50). One fetchMetric per peer, in parallel. A failed peer counts as null.',
    'PeerStats.of needs 4 values. fetchMetric(ticker, metric) gives the value. signal(value) gives the signal.',
    'compare() runs dcf(): fetchQuote, fetchFundamentals if needed, then DcfModel.compute.',
    'Verdict.of(signal, DCF upside) gives CompareOutcome with the peer result, price and DCF result.',
]
for i, s in enumerate(steps):
    yy = FY + 26 + i * 24
    o.append(text(60, yy, str(i + 1), style=f'font-size:13px;font-weight:700;fill:{ACC}'))
    o.append(text(82, yy, E(s), style='font-size:12px;fill:#0a0b1f'))

# --- notes ---------------------------------------------------------------------------------------------------
NX = 1000
o.append(text(NX, FY, 'VERIFIED', 't'))
o.append(note(NX, FY + 10, 360, [
    'pom.xml: marketdata-api, Spring web, validation.',
    'No vendor module. Domain imports java.util only.',
    'Risk-free rate: not used. You send discountRate.',
    'Defaults: 10 years, DCF growth 0, 50 peers.',
], accent=True))
o.append(text(NX, FY + 116, 'LIMIT', 't'))
o.append(note(NX, FY + 126, 360, [
    'Missing or non-positive FCF, dividend, EPS or',
    'growth gives 422. Under 4 peers gives 422.',
    'compare is all or nothing: no DCF, no verdict.',
    'One discount rate. Growth is one rate per stage.',
]))

uml.finish(o, 'valuation', 'UML-VALUATION', view='UML')
