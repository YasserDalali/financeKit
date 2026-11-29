# UML-ER: where the data lives, flat 2D ER diagram. Every table and column comes from
# backend/app/src/main/resources/db/migration/V1__init.sql, the only migration. There is no `marketdata` schema:
# market data sits in market_cache (one row per resource and key). Resource names come from
# backend/app/.../lens/DataController.java (LAYERS) and backend/marketdata/.../store/MarketDataService.java.
import html
import blueprint as bp
bp.H = 1300
from blueprint import ACC, INK
import uml
from uml import line, note, package, table, text

o = uml.sheet('Where the data lives')
e = html.escape

# ---- APP context: one column, parent above child ---------------------------------------------
o.append(package(40, 160, 580, 880, 'APP  ·  PRIVATE TO EACH INVESTOR'))
X, W = 70, 440
USERS = [('PK', 'id', 'BIGINT'), ('UQ', 'email', 'VARCHAR(255)'), ('', 'password_hash', 'VARCHAR(100)'),
         ('UQ', 'external_id', 'VARCHAR(100)'), ('', 'display_name', 'VARCHAR(100)'), ('', 'role', 'VARCHAR(10)'),
         ('', 'created_at', 'TIMESTAMPTZ')]
ACCOUNTS = [('PK', 'id', 'BIGINT'), ('FK', 'user_id', 'BIGINT'), ('', 'account_name', 'VARCHAR(100)'),
            ('', 'cash_balance', 'NUMERIC(19,4)'), ('', 'currency', 'VARCHAR(3)'), ('', 'source', 'VARCHAR(10)'),
            ('', 'external_id', 'VARCHAR(100)'), ('', 'created_at', 'TIMESTAMPTZ')]
TRANS = [('PK', 'id', 'BIGINT'), ('FK UQ', 'account_id', 'BIGINT'), ('', 'symbol', 'VARCHAR(20)'),
         ('', 'transaction_type', 'VARCHAR(4)'), ('', 'quantity', 'INTEGER'), ('', 'unit_price', 'NUMERIC(19,4)'),
         ('', 'total_amount', 'NUMERIC(19,4)'), ('', 'currency', 'VARCHAR(3)'), ('', 'transaction_date', 'TIMESTAMPTZ'),
         ('UQ', 'external_id', 'VARCHAR(100)')]
RISK = [('PK FK', 'account_id', 'BIGINT'), ('', 'payload', 'TEXT'), ('', 'completed_at', 'TIMESTAMPTZ')]

y, box = 196, {}
for name, cols in [('users', USERS), ('accounts', ACCOUNTS), ('transactions', TRANS), ('risk_profiles', RISK)]:
    svg, b, rows = table(X, y, W, name, cols, group='APP')
    o.append(svg); box[name] = (b, rows); y = b[1] + b[3] + 46
app_bottom = y - 46

def edge(parent, child, col, lx):
    """Vertical FK line at x=lx: two bars at the parent, crow's foot at the child."""
    p, c = box[parent][0], box[child][0]
    o.append(line(f'M{lx} {p[1]+p[3]} V{c[1]}', start='one', end='many'))
    o.append(text(lx + 12, (p[1] + p[3] + c[1]) / 2 + 4, col, style=f'{uml.MONO};font-size:10.5px'))
edge('users', 'accounts', 'accounts.user_id', X + 40)
edge('accounts', 'transactions', 'transactions.account_id', X + 40)
# accounts -> risk_profiles is one to one: two bars at both ends, routed through the channel at the right
a, r = box['accounts'][0], box['risk_profiles'][0]
cx = X + W + 34
o.append(line(f'M{X+W} {a[1]+a[3]-22} H{cx} V{r[1]+19+8+4+15} H{X+W}', start='one', end='one'))
o.append(text(X, r[1] - 26, 'risk_profiles.account_id: one profile per account', style=f'{uml.MONO};font-size:10.5px'))
o.append(text(X, r[1] - 11, 'routed through the channel on the right', style='font-size:10.5px'))

# ---- MARKET DATA context: shared by every investor ---------------------------------------------
MX, MW = 680, 420
o.append(package(650, 160, 910, 530, 'MARKET DATA  ·  SHARED, STORED ONCE'))
CACHE = [('PK', 'resource', 'VARCHAR(40)'), ('PK', 'cache_key', 'VARCHAR(120)'), ('', 'payload', 'TEXT'),
         ('', 'source', 'VARCHAR(30)'), ('', 'fetched_at', 'TIMESTAMPTZ')]
SEC = [('PK', 'symbol', 'VARCHAR(20)'), ('', 'name', 'VARCHAR(300)'), ('', 'type', 'VARCHAR(5)'),
       ('', 'exchange', 'VARCHAR(20)')]
svg, cb, _ = table(MX, 196, MW, 'market_cache', CACHE, accent=True, group='MARKET')
o.append(svg)
sy = cb[1] + cb[3] + 90
svg, sb, _ = table(MX, sy, MW, 'securities', SEC, group='MARKET')
o.append(svg)
lx = MX + 60
o.append(line(f'M{lx} {sb[1]} V{cb[1]+cb[3]}', 'dotted'))
o.append(text(lx + 12, cb[1] + cb[3] + 40, "refresh writes one row: resource 'securities', cache_key 'all'", style='font-size:11px'))
o.append(text(lx + 12, cb[1] + cb[3] + 56, 'no foreign key between the two tables', style='font-size:11px'))

# resource names stored in market_cache.resource
RES = ['prices', 'risk_free', 'profile', 'logo', 'peers', 'fund_holdings', 'statements', 'macro_series', 'country_series',
       'factors', 'recessions', 'trade_flows', 'insiders', 'institutional', 'filings', 'ratings', 'earnings', 'securities']
px, py = 1130, 196
o.append(f'<rect x="{px}" y="{py}" width="400" height="{40+9*22+20}" style="fill:#fff;stroke:{INK};stroke-width:1.5"/>')
o.append(text(px + 12, py + 22, 'VALUES OF market_cache.resource', 't'))
o.append(text(px + 12, py + 40, '18 names: one row per key, JSON in payload', style='font-size:11px'))
o.append(f'<line x1="{px}" y1="{py+50}" x2="{px+400}" y2="{py+50}" style="stroke:{INK};stroke-width:1"/>')
for i, rname in enumerate(RES):
    col, row = divmod(i, 9)
    o.append(text(px + 14 + col * 200, py + 74 + row * 22, rname, style=f'{uml.MONO};font-size:11.5px;fill:#0a0b1f'))

# ---- key for the tags ----------------------------------------------------------------------------
ky = 590
o.append(text(680, ky, 'KEY', 't'))
for dx, t in [(0, 'PK  primary key'), (150, 'FK  foreign key'), (300, 'UQ  unique (a composite key marks each column)')]:
    o.append(text(680 + dx, ky + 24, e(t), style='font-size:12px'))
o.append(line(f'M680 {ky+52} H730', start='one', end='many'))
o.append(text(745, ky + 56, 'one to many: two bars on the one side, crow’s foot on the many side', style='font-size:12px'))
o.append(line(f'M680 {ky+78} H730', 'dotted'))
o.append(text(745, ky + 82, 'logical link, no foreign key', style='font-size:12px'))

# ---- three notes under the diagram ---------------------------------------------------------------
ny = 1085
o.append(note(60, ny, 470, ['Money is NUMERIC(19,4): cash_balance, unit_price,', 'total_amount. cash_balance has CHECK (>= 0),',
                            'quantity has CHECK (> 0).']))
o.append(note(555, ny, 470, ['Unique: users.email, users.external_id and', 'transactions (account_id, external_id), which',
                             'deduplicates synced broker trades.']))
o.append(note(1050, ny, 470, ['No marketdata schema. Every market_cache row', 'records its source and fetched_at. Prices are a',
                              'JSON list of closes, not dividend or split tables.'], accent=True))
o.append(text(60, 1060, 'NOTES', 't'))

uml.finish(o, 'er', 'UML-ER', view='ER 2D')
