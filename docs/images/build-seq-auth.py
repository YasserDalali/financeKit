# UML-SEQ-AUTH: sign-in and private data, flat 2D sequence diagram.
# Facts from: security/SecurityConfig, CurrentUser, RateLimitFilter, identity/AuthController (backend),
# web/src/auth/*, web/src/api/client.ts, portfolio/AccountsController + Ledger.owned.
import html
import blueprint as bp
bp.H = 1040
import uml
from uml import ACC, INK, Seq, note, text

e = html.escape
o = uml.sheet('Sign-in and private data')
s = Seq([('b', 'BROWSER', 'React app on Vercel'),
         ('c', 'CLERK', 'sign-in and JWKS'),
         ('a', 'API', 'Spring Boot on Render'),
         ('p', 'POSTGRES', 'users, accounts')],
        x0=200, x1=1130, top=170, bottom=940)

def msg(a, b, label, kind='call'):
    s.msg(a, b, e(label), kind)

# --- 1-7: two ways to get a token ------------------------------------------
s.y = 268
y0 = s.y - 40
msg('b', 'c', 'sign in (SignIn page, /login)')
msg('c', 'b', 'session', 'return')
msg('b', 'c', 'getToken()')
msg('c', 'b', 'session JWT (RS256)', 'return')
div = s.y - 12
s.y = div + 44
msg('b', 'a', 'POST /api/v1/auth/register | login')
msg('a', 'p', 'find or insert users (bcrypt)')
msg('a', 'b', 'token (HS256 JWT, 12 h)', 'return')
y1 = s.y - 36 + 22
s.frame('alt', 'VITE_CLERK_PUBLISHABLE_KEY set: Clerk sign-in', y0, y1, 'b', 'p')
halo = lambda x, y, g: s.o.append(text(x, y, e(g), style=f'{uml.MONO};{uml.HALO};font-size:11px'))
halo(s.x['b'] - 90 + 3 * 9 + 20 + 16, y0 + 15, '[VITE_CLERK_PUBLISHABLE_KEY set: Clerk sign-in]')
fx0, fx1 = s.x['b'] - 90, s.x['p'] + 90
s.o.append(f'<line x1="{fx0}" y1="{div}" x2="{fx1}" y2="{div}" class="dash"/>')
s.o.append(text(fx0 + 12, div + 17, e('[else: no Clerk key, local email and password]'), style=f'{uml.MONO};{uml.HALO};font-size:11px'))

# --- 8-16: one API call, same for both tokens -------------------------------
s.y = 590
msg('b', 'a', 'GET /api/v1/accounts + Bearer JWT')
s.y += 22
y0 = s.y - 40
msg('a', 'c', 'GET CLERK_JWKS_URL')
msg('c', 'a', 'public keys (JWKS)', 'return')
msg('a', 'p', 'find user by external_id = sub')
msg('a', 'p', 'first visit: INSERT users (USER)')
msg('p', 'a', 'user id', 'return')
msg('a', 'p', 'SELECT accounts WHERE user_id = id')
msg('p', 'a', 'rows of this user only', 'return')
y1 = s.y - 36 + 22
s.frame('opt', 'Clerk token: sub is user_...', y0, y1, 'c', 'p')
halo(s.x['c'] - 90 + 3 * 9 + 20 + 16, y0 + 15, '[Clerk token: sub is user_...]')
s.y = y1 + 44
msg('a', 'b', '200 page of accounts', 'return')

o += s.svg()

# --- notes (right column) ----------------------------------------------------
NX, NW = 1262, 278
o.append(note(NX, 228, NW, ['Browser keeps the local token in', 'localStorage (finrisk.token) and sends', 'it as Bearer on every call.']))
o.append(note(NX, 322, NW, ['ADMIN_EMAIL: registering with that', 'email gives role ADMIN, else USER.', 'Clerk users are always USER.', 'The role rides in the token. Only', 'the web UI label reads it today.']))
o.append(note(NX, 440, NW, ['Limit: 10 requests per minute per IP', 'on /api/v1/auth/*. Over it: 429', 'RATE_LIMITED. Other calls: 120 per', 'minute per token.'], accent=True))
o.append(note(NX, 604, NW, ['The API tries the local HS256 key', 'first. If that fails, it checks the', 'token against the Clerk keys. Bad', 'token: 401 UNAUTHENTICATED.']))
o.append(note(NX, 700, NW, ['Local token: sub is a number, used', 'as is. Steps 9 to 13 are skipped.', 'Clerk id is cached per sub in API', 'memory after the first lookup.']))
o.append(note(NX, 796, NW, ['Honest limit: if the token has no', e('email claim, the user is stored as'), e('"Investor" with <sub>@clerk.local.'), 'Claims are read once, on first visit.'], accent=True))
o.append(note(214, 700, 198, ['Scope: every account query', 'uses user_id from the token.', 'Another user\'s account id', 'returns 404.'], accent=True))

uml.finish(o, 'seq-auth', 'UML-SEQ-AUTH')
