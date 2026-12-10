#!/usr/bin/env python3
"""Build the README banner: light/dark SVG+PNG in docs/readme.

One band only, the same band the paper READMEs open with: kicker on the left,
a right-hand label, then the title and its subtitle. The words come from this
repository's own README, so nothing in the body or the diagrams moves.
"""
import base64, html, io, json, re, shutil, subprocess, sys, tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
W, PAD = 1000, 32
FONTS = {"m": ("YD Mono", "GeistMono-Regular.ttf", "GeistMono-Bold.ttf"),
         "s": ("YD Sans", "InstrumentSans-Regular.ttf", "InstrumentSans-Regular.ttf"),
         "d": ("YD Display", "BricolageGrotesque-Bold.ttf", "BricolageGrotesque-Bold.ttf")}
THEMES = {
 "light": dict(bg="#ffffff", ink="#111827", soft="#4b5563", faint="#6b7280", rule="#d1d5db", accent="#dc2626"),
 "dark":  dict(bg="#0d1117", ink="#e6edf3", soft="#9ca3af", faint="#8b949e", rule="#30363d", accent="#f87171"),
}
CHARW = {"m": 0.60, "s": 0.50, "d": 0.54}
USED = {}

BANNER = {
    "kicker": "PROJECT · PORTFOLIO RISK",
    "right": "FINRISK",
    "title": "FinRisk",
    "subtitle": "Portfolio risk and stock valuation on free market data, heavily cached.",
    "alt": "FinRisk: portfolio risk and stock valuation on free market data, heavily cached.",
}


def esc(s): return html.escape(str(s), quote=False)


def tw(s, size, font="m", bold=False, ls=0.0):
    return len(str(s)) * size * CHARW[font] * (1.06 if bold else 1.0) + len(str(s)) * ls


def wrap(s, size, maxw, font="s", bold=False):
    words, lines, cur = str(s).split(), [], ""
    for w in words:
        t = (cur + " " + w).strip()
        if tw(t, size, font, bold) <= maxw or not cur:
            cur = t
        else:
            lines.append(cur); cur = w
    if cur:
        lines.append(cur)
    return lines


def T(x, y, s, size=13, cls="ink", font="m", weight=None, anchor=None, ls=None):
    bold = weight in ("600", "700")
    USED.setdefault((font, "700" if bold else "400"), set()).update(str(s))
    a = f'x="{x:.1f}" y="{y:.1f}" font-size="{size}" class="{font} {cls}"'
    if weight:
        a += f' font-weight="{weight}"'
    if anchor:
        a += f' text-anchor="{anchor}"'
    if ls:
        a += f' letter-spacing="{ls}"'
    return f"<text {a}>{esc(s)}</text>"


def subset_woff(path, chars):
    from fontTools import subset as ft_subset
    from fontTools.ttLib import TTFont
    font = TTFont(str(path))
    opts = ft_subset.Options()
    opts.flavor = "woff"
    opts.notdef_outline = True
    sub = ft_subset.Subsetter(options=opts)
    sub.populate(text="".join(sorted(chars)))
    sub.subset(font)
    font.flavor = "woff"
    buf = io.BytesIO()
    font.save(buf)
    return base64.b64encode(buf.getvalue()).decode()


def font_faces():
    out = []
    for key, (fam, reg, bold) in FONTS.items():
        for fname, wght in ((reg, 400), (bold, 700)):
            p = ROOT / "fonts" / fname
            chars = USED.get((key, "700" if wght == 700 else "400"), set())
            if not p.exists() or not chars:
                continue
            b64 = subset_woff(p, chars)
            out.append(f'@font-face{{font-family:"{fam}";font-weight:{wght};src:url(data:font/woff;base64,{b64}) format("woff")}}')
    return "\n".join(out)


def css(t):
    return f"""<style>/*FONTS*/
.m{{font-family:"YD Mono",monospace}} .s{{font-family:"YD Sans",sans-serif}} .d{{font-family:"YD Display",sans-serif}}
.ink{{fill:{t['ink']}}} .soft{{fill:{t['soft']}}} .faint{{fill:{t['faint']}}} .acc{{fill:{t['accent']}}}
</style>"""


def svg_open(t, h, label, w=W):
    return [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}" fill="none" role="img" aria-label="{esc(label)}">',
            css(t), f'<rect width="{w}" height="{h}" fill="{t["bg"]}"/>']


def banner(t, D):
    tsize = next((s for s in (50, 46, 42, 38, 34) if tw(D["title"], s, "s", True) <= W - 2 * PAD), 32)
    tlines = wrap(D["title"], tsize, W - 2 * PAD, "s", True)
    sub = wrap(D.get("subtitle", ""), 17, W - 2 * PAD, "s")
    y = 108
    h = int(y + (len(tlines) - 1) * (tsize + 6) + 34 + len(sub) * 26 + 8)
    o = svg_open(t, h, D["alt"])
    o.append(T(PAD, 34, D["kicker"], 11, "faint", ls=2.5))
    o.append(T(W - PAD, 34, D["right"], 11, "faint", anchor="end", ls=2.5))
    for line in tlines:
        o.append(T(PAD, y, line, tsize, "ink", font="s", weight="700")); y += tsize + 6
    y = y - (tsize + 6) + 34
    for line in sub:
        o.append(T(PAD, y, line, 17, "soft", font="s")); y += 26
    o.append("</svg>")
    return "\n".join(o)


def render_pngs():
    chrome = shutil.which("google-chrome") or shutil.which("chromium")
    if not chrome:
        print("no chrome, PNGs skipped")
        return
    for theme in THEMES:
        src = ROOT / "docs" / "readme" / theme / "header.svg"
        svg = src.read_text()
        w, h = map(int, re.search(r'viewBox="0 0 (\d+) (\d+)"', svg).groups())
        tmp = Path(tempfile.mkdtemp())
        page = tmp / "p.html"
        page.write_text(f'<!doctype html><meta charset="utf-8"><body style="margin:0">{svg}</body>')
        png = tmp / "p.png"
        subprocess.run([chrome, "--headless", "--no-sandbox", "--disable-gpu", "--hide-scrollbars",
                        f"--user-data-dir={tmp}/prof", "--virtual-time-budget=400",
                        "--force-device-scale-factor=2", f"--window-size={w},{h}",
                        f"--screenshot={png}", page.as_uri()], check=True, capture_output=True)
        shutil.copy(png, src.with_suffix(".png"))
    print("rendered PNGs")


def main():
    for theme, t in THEMES.items():
        out = ROOT / "docs" / "readme" / theme
        out.mkdir(parents=True, exist_ok=True)
        USED.clear()
        body = banner(t, BANNER).replace("/*FONTS*/", font_faces(), 1)
        (out / "header.svg").write_text(body + "\n")
    if "--no-png" not in sys.argv:
        render_pngs()
    print("built the banner in both themes")


if __name__ == "__main__":
    main()
