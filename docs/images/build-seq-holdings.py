# UML-SEQ-HOLDINGS: add a holding, import a CSV (dry run, then save), remove a holding, read holdings. Flat 2D sequence.
# Facts: docs/openapi/finrisk.yaml (/accounts/{accountId}/holdings, /holdings/{symbol}, /import),
# backend/app/.../portfolio/{AccountsController,Holdings,Ledger}.java, web/src/features/accounts/{editing,SetupHoldingsDialog}.tsx,
# backend/app/src/main/resources/db/migration/V1__init.sql (table transactions).
import html
import blueprint as bp
import uml
from blueprint import ACC, INK
from uml import MONO, note, text

e = html.escape
STEP = 28
X0, X1 = 56, 1494  # fragment edges

PARTS = [('inv', 'INVESTOR', 'in the browser'), ('web', 'WEB APP', 'React'), ('api', 'API', 'Spring Boot', 'accent'),
         ('pg', 'POSTGRES', 'transactions, securities'), ('md', 'MARKET DATA', 'stored prices, waterfall')]
s = uml.Seq(PARTS, x0=150, x1=1400, top=180, step=STEP)
s.x.update({'inv': 150, 'web': 430, 'api': 800, 'pg': 1110, 'md': 1400})
NAMES = {k: label for k, label, *_ in PARTS}
W = s.x

def m(a, b, label, kind='call'):
    s.msg(a, b, e(label), kind)

def ret(a, b, label):
    s.msg(a, b, e(label), 'return')

def me(a, label):
    s.self_call(a, e(label))
    s.gap(10)

def band(title):
    """Section heading: a white band across the lifelines, the title above the participant names."""
    s.y += 14
    y = s.y
    s.o.append(f'<rect x="{X0}" y="{y}" width="{X1-X0}" height="60" style="fill:#fff;stroke:{INK};stroke-width:1"/>')
    s.o.append(text(X0 + 12, y + 21, title, 't', style=f'font-size:12.5px;fill:{ACC}'))
    for k, x in W.items():
        s.o.append(text(x, y + 47, NAMES[k], 't', 'middle', 'font-size:9.5px;fill:#5b6270'))
    s.y = y + 60 + 34

def frame(kind, ops):
    """ops: [(guard, body)]. One combined fragment with dashed lines between the operands."""
    y0 = s.y - 10
    s.y = y0 + 46
    for i, (guard, body) in enumerate(ops):
        if i:
            ys = s.y - 16
            s.o.append(f'<line x1="{X0}" y1="{ys}" x2="{X1}" y2="{ys}" style="stroke:{INK};stroke-width:1;stroke-dasharray:6 4"/>')
            s.o.append(text(X0 + 12, ys + 17, f'[{e(guard)}]', style=f'{MONO};{uml.HALO};font-size:11px'))
            s.y = ys + 46
        body()
    y1 = s.y - 12
    s.frame(kind, e(ops[0][0]), y0, y1, 'inv', 'md')
    s.o.append(text(X0 + len(kind) * 9 + 20 + 16 + 4, y0 + 15, f'[{e(ops[0][0])}]', style=f'{MONO};{uml.HALO};font-size:11px'))
    s.y = y1 + 28

# ---- 1. add one holding ------------------------------------------------------------------------------------------
band('1  ADD ONE HOLDING = RECORD ONE BUY')
m('inv', 'web', 'pick symbol, type shares, date, price?')
m('web', 'api', 'POST /accounts/{accountId}/holdings')
m('api', 'pg', 'symbol in securities?')
m('api', 'md', 'profile(symbol), if not in securities')

def a1():
    ret('api', 'web', '404 NOT_FOUND')
    ret('web', 'inv', 'toast: we could not find that symbol')

def a2():
    m('api', 'md', 'close on date, 7-day look-back')
    ret('md', 'api', 'no close, stored or live')
    ret('api', 'web', '503 DATA_UNAVAILABLE')
    ret('web', 'inv', 'toast: enter the price you paid')
    m('inv', 'web', 'type the price, press Add holding')
    m('web', 'api', 'POST again, with unitPrice')

def a3():
    m('api', 'md', 'close on date, only if no unitPrice')
    ret('md', 'api', 'close')
    m('api', 'pg', 'INSERT transactions: one BUY')
    ret('api', 'web', '201 TransactionResponse')
    ret('web', 'inv', 'toast: Added N SYMBOL')

frame('alt', [('symbol unknown: not in securities, no profile', a1),
              ('symbol known, no unitPrice sent, no close found', a2),
              ('symbol known, and unitPrice sent or close found', a3)])

# ---- 2. CSV ------------------------------------------------------------------------------------------------------
band('2  UPLOAD A CSV: DRY RUN FIRST, THEN IMPORT')

def t1():
    m('inv', 'web', 'click Template')
    ret('web', 'inv', 'finrisk-import-template.csv')

frame('opt', [('template link: file built in the browser, no API call', t1)])
m('inv', 'web', 'choose a .csv file')
m('web', 'api', 'POST /accounts/{accountId}/import?dryRun=true')

def d1():
    ret('api', 'web', '400 VALIDATION_ERROR')
    ret('web', 'inv', 'shows the error message')

def d2():
    me('api', 'parse every row: date, symbol, side, quantity, price')
    m('api', 'pg', 'symbols known? quantity held per symbol')
    m('api', 'md', 'profile(symbol), for symbols not in securities')
    me('api', 'replay rows in date order: SELL above held = error')
    s.o.append(text(W['api'] + 12, s.y - 4, 'dryRun = true: no INSERT, nothing is saved', style=f'font-size:11px;font-weight:700;fill:{ACC};{uml.HALO}'))
    s.gap(26)
    ret('api', 'web', '200 {imported: N, dryRun: true, errors}')
    ret('web', 'inv', 'N rows ready, problem lines listed')

frame('alt', [('file rejected: wrong header, over 1 MB, over 5000 rows', d1),
              ('file accepted: every row checked, none saved', d2)])

def i1():
    m('inv', 'web', 'press Import N rows')
    m('web', 'api', 'POST /accounts/{accountId}/import?dryRun=false')
    me('api', 'same checks again on the same file')
    m('api', 'pg', 'INSERT transactions: good rows only')
    ret('api', 'web', '200 {imported: N, dryRun: false}')
    ret('web', 'inv', 'toast: Imported N rows')

def i2():
    m('inv', 'web', 'press Cancel')
    ret('web', 'inv', 'file dropped, no API call')

frame('alt', [('investor imports: N is at least 1', i1), ('investor cancels', i2)])

# ---- 3. remove ---------------------------------------------------------------------------------------------------
band('3  REMOVE A HOLDING')
m('inv', 'web', 'press the bin, confirm Remove SYMBOL')
m('web', 'api', 'DELETE /accounts/{accountId}/holdings/{symbol}')
m('api', 'pg', 'DELETE transactions of the symbol')

def r1():
    ret('api', 'web', '204')
    ret('web', 'inv', 'toast: SYMBOL removed')

def r2():
    ret('api', 'web', '404 NOT_FOUND')
    ret('web', 'inv', 'toast: error message')

frame('alt', [('at least one row deleted', r1), ('no trade of that symbol in the account', r2)])

# ---- 4. derived holdings -----------------------------------------------------------------------------------------
band('4  HOLDINGS ARE DERIVED FROM TRADES ON EVERY READ')
me('web', 'after each edit: refetch all queries')
m('web', 'api', 'GET /accounts/{accountId}/portfolio')
m('api', 'pg', 'SELECT transactions ORDER BY date, id')
me('api', 'sum BUY and SELL per symbol, average cost')
m('api', 'md', 'latest close per symbol')
ret('api', 'web', '200 holdings with quantity, value')
ret('web', 'inv', 'holdings table updates')

# ---- strip -------------------------------------------------------------------------------------------------------
s.bottom = s.y - 8
ky = s.bottom + 30
o_notes = [
    text(60, ky, 'WHAT THE CODE DOES', 't'),
    note(60, ky + 14, 430, [
        'The account stores trades, not holdings.',
        'Table transactions: symbol, BUY or SELL, quantity,',
        'unit price, date. Cash is never changed.',
        'The API derives a holding on every read: it sums',
        'the trades per symbol and keeps average cost.',
        'A symbol with quantity zero or less is hidden.'], accent=True),
    note(510, ky + 14, 430, [
        'Add holding needs a symbol and shares (whole number,',
        'at least 1). Date defaults to today. Future date: 400.',
        'Price defaults to the close on the date, or on the',
        'last trading day before it (7-day look-back).',
        'A price of zero or less: 400.',
        'Remove holding deletes every trade of that symbol.']),
    note(960, ky + 14, 400, [
        'CSV header: date,symbol,side,quantity,price.',
        'Limits: 1 MB, 5000 rows. date: YYYY-MM-DD, not future.',
        'side: BUY or SELL. quantity: whole number, 1 or more.',
        'price: above 0. A SELL above the quantity held on',
        'that date is an error. Problem rows are skipped.',
        'Good rows are kept.']),
]
bp.H = ky + 14 + 16 + 18 * 6 + 64
if bp.H < 1000:
    bp.H = 1000

o = uml.sheet('Holdings and CSV import')
o.append(text(60, 156, 'Paths start with /api/v1. Add, remove and import check that the account belongs to the caller. Another user\'s account gives 404.',
              style='font-size:12.5px'))
# legend, top right
o.append(f'<path d="M1330 150 H1368" class="ink" marker-end="url(#ae)"/>' + text(1378, 154, 'request', style='font-size:12px'))
o.append(f'<path d="M1448 150 H1486" class="ink" style="stroke-dasharray:6 4" marker-end="url(#open)"/>' + text(1496, 154, 'reply', style='font-size:12px'))
o.extend(s.svg())
o.extend(o_notes)
uml.finish(o, 'seq-holdings', 'UML-SEQ-HOLDINGS', view='UML SEQ')
