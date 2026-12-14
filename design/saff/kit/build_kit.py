"""Saff kit: wordmark outlines, lockups (LTR/RTL/stacked), colour versions, app & notification icons."""
import math
from build_mark import mark, rrect, circ

INDIGO, NIGHT, DAWN, MIST = "#23306B", "#121833", "#F2A65A", "#F4F5F9"

def sector(cx, cy, r, w, a0, a1, cw):
    """Stroke-outline of an arc from angle a0 to a1 (degrees, screen coords), with round caps."""
    h = w / 2; ro, ri = r + h, r - h
    p = lambda rad, a: (cx + rad * math.cos(math.radians(a)), cy + rad * math.sin(math.radians(a)))
    large = 1 if abs(a1 - a0) > 180 else 0
    s = 1 if cw else 0
    o0, o1, i1, i0 = p(ro, a0), p(ro, a1), p(ri, a1), p(ri, a0)
    d = (f"M{o0[0]:.2f} {o0[1]:.2f} A{ro} {ro} 0 {large} {s} {o1[0]:.2f} {o1[1]:.2f} "
         f"L{i1[0]:.2f} {i1[1]:.2f} A{ri} {ri} 0 {large} {1-s} {i0[0]:.2f} {i0[1]:.2f} Z")
    c0, c1 = p(r, a0), p(r, a1)
    return f'<path d="{d}"/><circle cx="{c0[0]:.2f}" cy="{c0[1]:.2f}" r="{h}"/><circle cx="{c1[0]:.2f}" cy="{c1[1]:.2f}" r="{h}"/>'

def wordmark(color="#000", w=16.0):
    h = w / 2
    p = []
    # s: two arcs, top bowl counter-clockwise, bottom bowl clockwise (3 deg overlap at the spine)
    p.append(sector(50, 115, 15, w, -40, -273, cw=False))
    p.append(sector(50, 145, 15, w, -93, 140, cw=True))
    # a: bowl ring + stem
    p.append(f'<path fill-rule="evenodd" d="{circ(111,130,27+h)} {circ(111,130,27-h)}"/>')
    p.append(f'<rect x="{138-h}" y="{104-h}" width="{w}" height="{56+w}" rx="{h}"/>')
    # f f: stems, hooks, one shared crossbar
    for x in (174, 222):
        p.append(f'<rect x="{x-h}" y="84" width="{w}" height="76"/><circle cx="{x}" cy="160" r="{h}"/>')
        p.append(sector(x + 22, 88, 22, w, 180, 270, cw=True).split('<circle')[0])  # hook without start cap
        p.append(f'<rect x="{x+22-0.5}" y="{66-h}" width="6.5" height="{w}"/><circle cx="{x+28}" cy="66" r="{h}"/>')
    p.append(f'<rect x="158" y="{102-h}" width="92" height="{w}"/><circle cx="158" cy="102" r="{h}"/><circle cx="250" cy="102" r="{h}"/>')
    return f'<g fill="{color}">' + "".join(p) + "</g>"

def svg(vb, body, title):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}"><title>{title}</title>{body}</svg>\n'

def colored_mark(color, dot=None, w=17.0):
    g = mark(w, color)
    if dot:  # recolour only the ف dot (last circle)
        g = g.replace('<circle cx="86" cy="104" r="12"/>', f'<circle cx="86" cy="104" r="12" fill="{dot}"/>')
    return g

MS = 0.94  # mark scale in lockups so stroke weights match the lettering
def horizontal(color, dot=None, rtl=False, w=17.0):
    m = f'<g transform="translate({{mx}},-5.4) scale({MS})">{colored_mark(color, dot, w)}</g>'
    wm = f'<g transform="translate({{wx}},0)">{wordmark(color)}</g>'
    if not rtl:   # صف first (left), then saff
        body = m.format(mx=-10.2) + wm.format(wx=213)
    else:         # RTL reading order: صف on the right
        body = wm.format(wx=-13) + m.format(mx=275 - 21.5 * MS)
    return svg("0 48 " + ("489" if rtl else "481") + " 130", body, "Saff logo, horizontal" + (" (RTL)" if rtl else ""))

def stacked(color, dot=None, w=17.0):
    # mark centred above the wordmark
    mk = f'<g transform="translate({140 - 128*1.0},-58)">{colored_mark(color, dot, w)}</g>'
    wm = f'<g transform="translate({140 - 142.5},92)">{wordmark(color)}</g>'
    return svg("0 22 280 250", mk + wm, "Saff logo, stacked")

def app_icon(bg=INDIGO, fg=MIST, dot=DAWN, round_=False):
    x0, y0, x1, y1 = 21.5, 92.0, 234.5, 184.5
    s = 0.62 * 256 / (x1 - x0)          # mark takes ~62% of the tile width (adaptive-icon safe zone)
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    tile = f'<circle cx="128" cy="128" r="128" fill="{bg}"/>' if round_ else f'<rect width="256" height="256" rx="56" fill="{bg}"/>'
    m = f'<g transform="translate(128,{128-4}) scale({s:.4f}) translate({-cx},{-cy})">{colored_mark(fg, dot, 15.5)}</g>'
    return svg("0 0 256 256", tile + m, "Saff app icon")

def adaptive_foreground(fg=MIST, dot=DAWN):
    # 108dp canvas, safe zone = central 66dp circle -> mark width ~ 60dp
    x0, y0, x1, y1 = 21.5, 92.0, 234.5, 184.5
    s = 60 / (x1 - x0); cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    return svg("0 0 108 108", f'<g transform="translate(54,52.5) scale({s:.4f}) translate({-cx},{-cy})">{colored_mark(fg, dot, 15.5)}</g>', "Saff adaptive icon foreground")

def notification_icon():
    # 24dp, white silhouette, small-size drawing, 1.5dp padding
    x0, y0, x1, y1 = 21.5, 92.0, 234.5, 184.5
    s = 21 / (x1 - x0); cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    return svg("0 0 24 24", f'<g transform="translate(12,12) scale({s:.4f}) translate({-cx},{-cy})">{mark(19.0, "#FFFFFF")}</g>', "Saff notification icon")

if __name__ == "__main__":
    out = {
        "saff-wordmark.svg": svg("14 46 258 134", wordmark(INDIGO), "Saff wordmark"),
        "saff-horizontal.svg": horizontal(INDIGO),
        "saff-horizontal-black.svg": horizontal("#000"),
        "saff-horizontal-reversed.svg": horizontal(MIST, DAWN, w=15.5),
        "saff-horizontal-rtl.svg": horizontal(INDIGO, rtl=True),
        "saff-stacked.svg": stacked(INDIGO),
        "saff-stacked-reversed.svg": stacked(MIST, DAWN, w=15.5),
        "saff-symbol-indigo.svg": svg("0 0 256 256", f'<g transform="translate(128,124) scale(1.04) translate(-128,-138)">{colored_mark(INDIGO)}</g>', "Saff logo"),
        "saff-symbol-on-night.svg": svg("0 0 256 256", f'<rect width="256" height="256" fill="{NIGHT}"/><g transform="translate(128,124) scale(1.04) translate(-128,-138)">{colored_mark(MIST, DAWN, 15.5)}</g>', "Saff logo on Night"),
        "saff-app-icon.svg": app_icon(),
        "saff-app-icon-round.svg": app_icon(round_=True),
        "saff-adaptive-foreground.svg": adaptive_foreground(),
        "saff-adaptive-monochrome.svg": adaptive_foreground("#000", None),
        "saff-notification-24.svg": notification_icon(),
    }
    for k, v in out.items():
        open(k, "w", encoding="utf-8").write(v)
    print("\n".join(out))
