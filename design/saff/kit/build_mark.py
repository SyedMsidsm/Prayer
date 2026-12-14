"""Builds the Saff (صف) symbol as filled outlines. w = stroke weight (17 normal, thinner for reversed)."""
import sys

def mark(w=17.0, color="#000"):
    h = w / 2
    parts = []
    # tail: quarter annulus around (56,150), r=26, from left (30,150) to bottom (56,176), with round cap at the tip
    ro, ri = 26 + h, 26 - h
    parts.append(f'<path d="M{56-ro} 150 A{ro} {ro} 0 0 0 56 {176+h} L56 {176-h} A{ri} {ri} 0 0 1 {56-ri} 150 Z"/>')
    parts.append(f'<circle cx="30" cy="150" r="{h}"/>')
    # baseline from the tail into the ص loop
    parts.append(f'<rect x="55.5" y="{176-h}" width="{190-55.5}" height="{w}"/>')
    # ص loop: stadium ring (centre-line rect 154,138,72x38 rx19)
    parts.append(f'<path fill-rule="evenodd" d="{rrect(154-h,138-h,72+w,38+w,19+h)} {rrect(154+h,138+h,72-w,38-w,19-h)}"/>')
    # tooth (sinn)
    parts.append(f'<rect x="{131-h}" y="{156-h}" width="{w}" height="{176-156+w}" rx="{h}"/>')
    # ف loop ring
    parts.append(f'<path fill-rule="evenodd" d="{circ(86,156,20+h)} {circ(86,156,20-h)}"/>')
    # ف dot
    parts.append('<circle cx="86" cy="104" r="12"/>')
    return f'<g fill="{color}">' + "".join(parts) + "</g>"

def rrect(x, y, W, H, r):
    return (f"M{x+r} {y} H{x+W-r} A{r} {r} 0 0 1 {x+W} {y+r} V{y+H-r} A{r} {r} 0 0 1 {x+W-r} {y+H} "
            f"H{x+r} A{r} {r} 0 0 1 {x} {y+H-r} V{y+r} A{r} {r} 0 0 1 {x+r} {y} Z")

def circ(cx, cy, r):
    return f"M{cx-r} {cy} A{r} {r} 0 1 0 {cx+r} {cy} A{r} {r} 0 1 0 {cx-r} {cy} Z"

# Mark spans x 21.5..234.5, y 92..184.5 in its own coordinates.
BBOX = (21.5, 92.0, 234.5, 184.5)
SQUARE = 'transform="translate(128,124) scale(1.04) translate(-128,-138)"'

def svg_square(w=17.0, color="#000", title="Saff logo"):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256"><title>{title}</title>'
            f'<g {SQUARE}>{mark(w, color)}</g></svg>\n')

def svg_tight(w=17.0, color="#000", pad=4, title="Saff logo"):
    x0, y0, x1, y1 = BBOX
    W, H = x1 - x0 + 2*pad, y1 - y0 + 2*pad
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x0-pad} {y0-pad} {W} {H}"><title>{title}</title>'
            f'{mark(w, color)}</svg>\n')

if __name__ == "__main__":
    open("saff-symbol.svg", "w", encoding="utf-8").write(svg_square())
    open("saff-symbol-reversed.svg", "w", encoding="utf-8").write(svg_square(15.5, "#fff", "Saff logo (reversed, thinned)"))
    open("saff-symbol-tight.svg", "w", encoding="utf-8").write(svg_tight())
    # small-size cut: slightly heavier strokes so the ف counter and ص loop stay open at 16-24 px
    open("saff-symbol-small.svg", "w", encoding="utf-8").write(svg_tight(19.0, title="Saff logo (small sizes)"))
    print("ok")
