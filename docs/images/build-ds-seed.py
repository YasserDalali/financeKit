# DS-05: pre-seed and refresh on visit. Top (3D): what a visit starts. Bottom (flat): the key and notes.
# Code: backend/app/.../WakeUpRefresh.java (wake-up walk), securities/{SecuritiesController.refreshIfDue,Seeder,SeedUniverse}.java,
# resources/seed-universe.txt, marketdata/.../store/Waterfall.java (stale refresh pool), marketdata/.../sources/Http.java (spend counters).
# There is no cron, no fetch_log table and no database lock: the in-flight set is in memory.
from html import escape
import blueprint as bp
bp.H = 970
bp.VIEW, bp.TILE_H = (4, 70), 24
from blueprint import ACC, INK, badge, card, face, platform, tile, wire
import uml
from uml import note, text

o = uml.sheet('Pre-seed, then refresh on visit')
PW, PD = 1260, 380
bp.fit(PW, PD, (60, 190, 1545, 600), h=24)
o.append(text(60, 178, 'WHAT A VISIT STARTS. NO CRON: WORK RUNS ONLY WHILE SOMEONE USES THE APP', 't'))
o.append(platform(0, PW, PD))
R1, R2, D = 25, 215, 150
tiles = [
    (0, R1, 160, D, card('user-round', 'VISIT', 'wakes Render'), False),
    (230, R1, 220, D, card('clock', 'WAKE-UP THREAD', 'ApplicationReady', lines=['WakeUpRefresh,', 'one daemon thread']), False),
    (520, R1, 200, D, card('list-checks', 'DIRECTORY', 'ticker list', lines=['reload if over a week,', 'nasdaqtrader, then sec']), False),
    (790, R1, 200, D, card('sprout', 'SEED WALK', 'seed-universe.txt', lines=['each symbol once,', 'through the waterfall']), False),
    (0, R2, 160, D, card('app-window', 'REQUEST', 'one resource'), False),
    (230, R2, 220, D, card('timer', 'STALE CHECK', 'fresh, stale, empty', lines=['stale: serve now,', 'queue a refresh']), False),
    (520, R2, 200, D, card('cpu', 'REFRESH POOL', '2 threads, fixed', lines=['in-flight set,', 'in memory']), False),
    (790, R2, 200, D, card('network', 'WATERFALL', 'fresh: no call', lines=['else live layers,', 'calls counted per source']), False),
    (1060, R2, 200, D, card('database', 'MARKET_CACHE', 'rows, fetched_at', ACC, lines=['fresh rows are', 'skipped: resumable']), True),
]
for x, y, w, d, inner, acc in sorted(tiles, key=lambda t: bp.depth(t[0], t[1])):
    o.append(tile(x, y, w, d, 0, inner, acc))
m1, m2 = R1 + 65, R2 + 65
o.append(face(bp.TILE_H) +
         wire(f'M160 {m1} H228') + wire(f'M450 {m1} H518') + wire(f'M720 {m1} H788') + wire(f'M890 {R1+D} V{R2-2}') +
         wire(f'M160 {m2} H228') + wire(f'M450 {m2} H518', 'stroke-dasharray:6 4') + wire(f'M720 {m2} H788', 'stroke-dasharray:6 4') +
         wire(f'M992 {m2} H1058') +
         badge(1, 194, m1) + badge(2, 484, m1) + badge(3, 754, m1) + badge(4, 890, 195) +
         badge(5, 194, m2) + badge(6, 484, m2) + badge(7, 754, m2) + badge(8, 1025, m2) + '</g>')

ky = 650
o.append(text(60, ky, 'KEY', 't'))
steps = [('A visit wakes the sleeping Render instance.', ''),
         ('On ApplicationReady, one daemon thread starts. No cron.', ''),
         ('It reloads the ticker directory when the stored copy is over a week old.', ''),
         ('It walks seed-universe.txt once: prices and profile for each symbol,', 'then holdings for a fund or annual statements for a stock.'),
         ('A request asks the waterfall for one resource and key.', ''),
         ('A row past its fresh TTL, inside max stale, is served flagged stale.', 'A refresh is queued. A second refresh of the same key waits.'),
         ('The pool runs the live layers in the background.', ''),
         ('The waterfall writes each answer to market_cache. A fresh row costs no call,', 'so a later walk fetches only what is due.')]
for i, (a, b) in enumerate(steps):
    col, row = divmod(i, 4)
    x, y = 60 + col * 740, ky + 26 + row * 38
    o.append(text(x, y, f'{i+1}', style=f'font-size:12.5px;font-weight:700;fill:{ACC}') + text(x + 22, y, escape(a), style='font-size:12.5px;fill:#0a0b1f'))
    if b:
        o.append(text(x + 22, y + 17, escape(b), style='font-size:12.5px;fill:#0a0b1f'))
o.append(note(60, ky + 195, 700, ['Each live call is counted per source (minute, hour, day, month). A spent budget skips',
                                  'that layer, as if the source were down. Counters live in memory and reset on restart.']))
o.append(note(790, ky + 195, 580, ['One-off seed: java -jar finrisk.jar --seed. It walks the same list with',
                                   'more resources (statements, filings, peers, insiders, ratings, macro series),',
                                   'pauses for Finnhub, and prints a report.']))
uml.finish(o, 'ds-seed', 'DS-05 SEED', view='AXO 4/70')
