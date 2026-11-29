# UML-RISK: how one account's risk numbers are computed. Flat class diagram of the analytics classes and the ports they
# read, plus a numbered flow strip. Facts come from backend/app/.../analytics, portfolio, riskprofile, marketdata-api
# and docs/risk-profile.md. Only members that exist in the code are drawn.
import html
import blueprint as bp
bp.H = 1420
from blueprint import ACC, INK
import uml
from uml import klass, line, note, package, text, grid

e = html.escape
PRE = 'font-size:11px;fill:#0a0b1f'


def K(*a, **k):
    """Class box. Escapes text and keeps the spaces in code lines."""
    k['attrs'] = [e(x) for x in k.get('attrs', ())]
    k['ops'] = [e(x) for x in k.get('ops', ())]
    a = list(a); a[3] = e(a[3])
    svg, box = klass(*a, **k)
    return svg.replace(PRE, PRE + ';white-space:pre'), box


o = uml.sheet('Risk lens: from prices to the risk fit')
PKG_Y, PKG_H = 160, 930
o.append(package(50, PKG_Y, 260, PKG_H, 'PORTS  (MARKETDATA-API)'))
o.append(package(345, PKG_Y, 780, PKG_H, 'APP.PORTFOLIO + APP.ANALYTICS'))
o.append(package(1145, PKG_Y, 405, PKG_H, 'APP.RISKPROFILE'))

# --- ports ---------------------------------------------------------------------------------------------------------
y, port = 196, {}
for name, ops in [('PriceData', ['daily(symbol, from, to)']), ('ReferenceData', ['profile(symbol)', 'holdings(fund)']),
                  ('MacroData', ['factors()'])]:
    svg, b = K(62, y, 236, name, 'interface', ops=ops)
    o.append(svg); port[name] = b; y += b[3] + 16
svg, b = K(62, y, 236, 'Sourced<T>', 'record', attrs=['value: T', 'source: String', 'fetchedAt: Instant', 'stale: boolean'])
o.append(svg); y += b[3] + 22
o.append(note(62, y, 236, [e(s) for s in ['MarketDataService implements all', 'five *Data ports. It serves a', 'stored copy first, then a live', 'source. stale = true marks a', 'fallback copy.']]))

# --- column a: Ledger, Analytics, Context, Returns, RiskMath ---------------------------------------------------------------
X, W, GAP = 360, 270, 22
y, a = 196, {}
for key, args, kw in [
    ('Ledger', ('Ledger', 'component'), dict(ops=['owned(accountId)', 'positions(accountId)'])),
    ('Analytics', ('Analytics', 'component'), dict(accent=True, attrs=['BENCHMARK = "SPY"', 'MIN_POINTS = 60', 'recent: 3 min cache'],
                                                   ops=['load(positions, lookbackDays)', 'lookThrough(Context)', 'overlap(a, b, shared)'])),
    ('Context', ('Context', 'record'), dict(attrs=['positions: List<Pos>', 'total: double', 'returns: Returns', 'notices: List<DataNotice>'])),
    ('Returns', ('Returns', 'record'), dict(attrs=['symbols, weights, dates', 'series: List<double[]>', 'benchmark: double[]', 'portfolio: double[]'],
                                            ops=['usable()'])),
    ('RiskMath', ('RiskMath', 'utility'), dict(attrs=['YEAR = 252'], ops=['annualVol(x)', 'beta(asset, bench)', 'corr(a, b)', 'annualReturn(r)',
                                                                          'drawdowns(r)', 'downsideDeviation(r)', 'combine(series, weights)', 'ols(y, x)'])),
]:
    svg, b = K(X, y, W, args[0], args[1], **kw)
    o.append(svg); a[key] = b; y += b[3] + GAP
assert y - GAP <= PKG_Y + PKG_H - 12, y

# --- column b: RiskController ----------------------------------------------------------------------------------------------
GETS = [('getRiskScore()', 'min(100, vol / 40 % x 100)'), ('getPortfolioBeta()', 'cov(p, SPY) / var(SPY)'),
        ('getAlpha(riskFree)', 'rp - (rf + b x (rm - rf))'), ('getCorrelation()', 'average of pairwise corr'),
        ('getDrawdown(from, to)', 'value / running peak - 1'), ('getDownside()', 'downside dev, Sortino'),
        ('getRiskContributions()', 'w_i x (cov x w)_i / variance'), ('getFactorExposure(months)', 'FF3 OLS on MacroData.factors()'),
        ('getMonteCarlo(horizonDays, paths)', 'bootstrap, Random(42)'), ('getSectorExposure()', 'weight by profile sector'),
        ('getGeographyExposure()', 'weight by SEC domicile'), ('getDiversification()', '(1 - HHI) x 100')]
ops = [f'{n:<34}{f}' for n, f in GETS] + [''] + ['positions(accountId)', 'context(accountId)', 'monteCarlo(hist, start, horizon, paths)',
                                                'contributions(Returns)', 'pairs(LookThrough)', 'avgCorrelation(Returns)', 'geography(Context, LookThrough)']
BX, BW = 660, 450
svg, rc = K(BX, 196, BW, 'RiskController', 'controller', attrs=['LOOKBACK_DAYS = 400'], ops=ops)
o.append(svg)
svg, ac = K(BX, rc[1] + rc[3] + 22, BW, 'RiskControllerAccess', 'utility', ops=['monteCarlo(hist, start, horizon, paths)', 'pairs(LookThrough)', 'avgCorrelation(Returns)'])
o.append(svg)

wy = ac[1] + ac[3] + 24
o.append(text(BX, wy, 'DATA WINDOW  (CLOSES USED)', 't'))
rows = [['vol, beta, alpha, corr, downside', '400 days'], ['risk contributions, Monte Carlo', '400 days'], ['drawdown', 'from date, else 400 days'],
        ['factor exposure', 'months x 31 + 40 days'], ['risk fit: history; Monte Carlo', '400 days; 252 days, 2000 paths']]
g, gh = grid(BX, wy + 8, [230, 220], ['METRIC', 'HISTORY'], [[e(c) for c in r] for r in rows], rh=22, hh=28, size=11.5)
o.append(g)
ky = wy + 8 + gh + 36
o.append(text(BX, ky, 'KEY', 't'))
o.append(line(f'M{BX} {ky+24} H{BX+44}', 'dashed', end='open')); o.append(text(BX + 58, ky + 28, 'uses', style='font-size:12px'))
o.append(line(f'M{BX+120} {ky+24} H{BX+164}', start='dia')); o.append(text(BX + 178, ky + 28, 'owns', style='font-size:12px'))

# --- risk profile ------------------------------------------------------------------------------------------------------------
PX, PW = 1157, 381
svg, rp = K(PX, 196, PW, 'RiskProfileController', 'controller', accent=True,
            attrs=['VERSION = 1', 'QUESTIONS: List<Q>, 15 items', 'LIMITS: 5 bands x 6 limits'],
            ops=['getRiskQuestionnaire()', 'saveRiskProfile(accountId, req)', 'getRiskFit(accountId)', 'score(accountId, answers, now)',
                 'row(metric, label, value, limit, note)'])
o.append(svg)
y = rp[1] + rp[3] + 22
o.append(text(PX, y, 'WIZARD SCORE  (15 QUESTIONS: A1-A6, B1-B7, C1-C2)', 't', style='font-size:10px')); y += 6
rows = [['capacity', 'mean(A1..A6) / 4 x 100'], ['', 'capped at 40 if A1 or A2 scores 0'], ['willingness', '50 % mean(B1, B2, B6, B7)'],
        ['', '30 % ladder B3 to B5: 0, 1, 3, 4 points'], ['', '20 % mean(C1, C2); total / 4 x 100'], ['tolerance', 'min(capacity, willingness): the LOWER governs']]
g, gh = grid(PX, y, [95, 286], ['SCORE', 'HOW IT COMBINES'], [[e(c) for c in r] for r in rows], rh=21, hh=28, size=11, tint_rows=(5,))
o.append(g); y += gh + 22
o.append(text(PX, y, 'TOLERANCE TO BAND', 't')); y += 6
rows = [['up to 20', 'Very low', '8 %', '5 %'], ['to 40', 'Low', '14 %', '8 %'], ['to 60', 'Moderate', '22 %', '12 %'],
        ['to 80', 'Moderate to high', '32 %', '16 %'], ['above 80', 'High', '45 %', '21 %']]
g, gh = grid(PX, y, [70, 103, 120, 88], ['SCORE', 'BAND', 'MAX DRAWDOWN', 'TARGET VOL'], rows, rh=21, hh=28, size=11, head_size=9.5)
o.append(g); y += gh + 22
o.append(text(PX, y, 'RISK FIT  (ACCOUNT METRIC VERSUS BAND LIMIT)', 't', style='font-size:10px')); y += 6
rows = [['annual volatility', 'target volatility'], ['max drawdown', 'max drawdown'], ['current drawdown', 'max drawdown'],
        ['1-year 95 % loss (Monte Carlo)', 'max drawdown'], ['average correlation', 'correlation limit'], ['largest fund overlap', 'overlap limit'],
        ['largest holding', 'holding limit'], ['top three holdings', 'top-3 limit']]
g, gh = grid(PX, y, [215, 166], ['ACCOUNT METRIC', 'COMPARED WITH'], rows, rh=21, hh=28, size=11, head_size=9.5)
o.append(g); y += gh + 22
o.append(text(PX, y, 'WITHIN: up to 90 % of the limit.  NEAR: above 90 %, up to the limit.', style='font-size:11.5px'))
o.append(text(PX, y + 17, 'ABOVE: over the limit.  UNKNOWN: an input is missing.', style='font-size:11.5px'))

# --- arrows --------------------------------------------------------------------------------------------------------------------
cx = X + W / 2
mid = lambda b: b[1] + b[3] / 2
# ports: Ledger and Analytics read PriceData and ReferenceData
o.append(line(f'M{X} {mid(a["Ledger"])} H330'))
o.append(line(f'M{X} {mid(a["Analytics"])} H330'))
o.append(line(f'M330 {mid(port["PriceData"])} V{mid(a["Analytics"])}'))
for k in ('PriceData', 'ReferenceData'):
    o.append(line(f'M330 {mid(port[k])} H299', 'dashed', end='open'))
# column a
o.append(line(f'M{cx} {a["Analytics"][1]+a["Analytics"][3]} V{a["Context"][1]-2}', 'dashed', end='open'))
o.append(line(f'M{cx} {a["Context"][1]+a["Context"][3]} V{a["Returns"][1]-2}', start='dia'))
# RiskController uses Ledger, Analytics, RiskMath
for k in ('Ledger', 'Analytics'):
    o.append(line(f'M{BX} {mid(a[k])} H{X+W+2}', 'dashed', end='open'))
rmy = mid(a['RiskMath'])
o.append(line(f'M{BX} {rc[1]+rc[3]-30} H645 V{rmy} H{X+W+2}', 'dashed', end='open'))
# Access delegates to RiskController; RiskProfileController uses Access
o.append(line(f'M{BX+BW/2} {ac[1]} V{rc[1]+rc[3]+2}', 'dashed', end='open'))
o.append(line(f'M{PX} {mid(rp)} H1135 V{mid(ac)} H{BX+BW+2}', 'dashed', end='open'))

# --- flow strip ----------------------------------------------------------------------------------------------------------------
fy = PKG_Y + PKG_H + 30
o.append(text(60, fy, 'ONE RISK REQUEST', 't'))
STEPS = [('OWN AND POSITIONS', ['Ledger.owned: 404 if not yours', 'Ledger.positions: average cost', 'price: last close, else last trade']),
         ('LOAD PRICES', ['Analytics.load(positions, 400)', 'PriceData.daily per holding, SPY', 'reused for 3 minutes']),
         ('CLEAN AND ALIGN', ['under 60 closes: dropped, notice', 'stale or missing: DataNotice', 'common dates; daily returns']),
         ('PORTFOLIO SERIES', ['weights renormalised on kept', 'RiskMath.combine: sum of w x r', 'usable() needs 20+ days']),
         ('METRIC', ['RiskMath: vol x sqrt(252), beta,', 'drawdown, downside, OLS, or', 'look-through, HHI, bootstrap']),
         ('RISK FIT', ['limit = LIMITS[band]', 'WITHIN, NEAR, ABOVE, or', 'UNKNOWN if an input is missing'])]
bw, bg, by = 225, 26, fy + 14
for i, (title, ls) in enumerate(STEPS):
    x = 60 + i * (bw + bg)
    o.append(f'<rect x="{x}" y="{by}" width="{bw}" height="98" style="fill:#fff;stroke:{INK};stroke-width:1.5"/>')
    o.append(text(x + 12, by + 24, f'{i+1}', style=f'font-size:15px;font-weight:700;fill:{ACC}'))
    o.append(text(x + 32, by + 24, title, 'h', style='font-size:12.5px'))
    for j, l in enumerate(ls):
        o.append(text(x + 14, by + 48 + j * 18, e(l), style='font-size:12px;fill:#0a0b1f'))
    if i < len(STEPS) - 1:
        o.append(line(f'M{x+bw+3} {by+49} H{x+bw+bg-3}', end='ae'))

# --- notes ---------------------------------------------------------------------------------------------------------------------
ny = by + 98 + 24
o.append(note(60, ny, 420, [e(s) for s in [
    'Prices come from the PriceData port, never a vendor.', 'Window: LOOKBACK_DAYS = 400 calendar days, about a year',
    'of closes. Volatility, beta, alpha, correlation, downside,', 'contributions and the Monte Carlo history share it.']], accent=True))
o.append(note(495, ny, 420, [e(s) for s in [
    'Alpha = rp - (rf + beta x (rm - rf)) against SPY. The', 'riskFree query defaults to 0.0 and the page sends none.',
    'Monte Carlo bootstraps daily returns with Random(42), so', 'one account gives the same paths every time.']]))
o.append(note(930, ny, 420, [e(s) for s in [
    'Limit: the wizard weights and band limits are starting', 'points the author chose. They are not statistically',
    'validated (docs/risk-profile.md). A planning aid, not advice.', "Metrics replay today's holdings over past prices."]]))

uml.finish(o, 'risk', 'UML-RISK', view='UML')
