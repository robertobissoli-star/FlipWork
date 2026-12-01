"""
Crea gli sprite del poliziotto partendo dagli sprite di Simon (marinaio).

Uso:  python3 tools/make_cop_sprites.py <cartella_sprite_simon> <cartella_uscita>

Per ogni posa:
- maglia a righe -> camicia azzurra della divisa (ombre conservate);
- cappello da marinaio -> berretto blu con visiera nera e stemma dorato;
- scarpe bianche -> scarpe nere;
- posa di lancio -> posa di sparo con la pistola in mano.
Le zone sono poligoni in coordinate relative (0..1) della singola immagine.
Viso, pelle, occhiali e contorni non vengono modificati.
"""
import sys
from PIL import Image, ImageDraw

# posa: (file sorgente, poligono maglia, poligono cappello, soglia y scarpe, verso: 1 destra / 0 fronte)
POSES = {
    "cop_front":   ("simon_front", [(0.06, 0.28), (0.94, 0.28), (0.94, 0.535), (0.06, 0.535)],
                    [(0.15, 0.0), (0.85, 0.0), (0.85, 0.112), (0.15, 0.112)], 0.86, 0),
    "cop_side":    ("simon_side", [(0.05, 0.28), (0.95, 0.28), (0.95, 0.56), (0.05, 0.56)],
                    [(0.1, 0.0), (0.95, 0.0), (0.95, 0.103), (0.5, 0.103), (0.45, 0.14), (0.1, 0.14)], 0.86, 1),
    "cop_run":     ("simon_run", [(0.40, 0.17), (0.80, 0.15), (0.88, 0.38), (0.74, 0.52), (0.44, 0.53), (0.34, 0.30)],
                    [(0.6, 0.0), (0.95, 0.0), (0.95, 0.125), (0.6, 0.125)], 0.78, 1),
    "cop_jump":    ("simon_jump", [(0.28, 0.23), (0.76, 0.20), (0.76, 0.36), (0.62, 0.47), (0.40, 0.52), (0.29, 0.40)],
                    [(0.4, 0.0), (0.85, 0.0), (0.85, 0.12), (0.4, 0.12)], 0.80, 1),
    "cop_shoot":   ("simon_throw", [(0.24, 0.21), (0.63, 0.19), (0.68, 0.33), (0.60, 0.50), (0.31, 0.52), (0.22, 0.35)],
                    [(0.40, 0.0), (0.72, 0.0), (0.72, 0.12), (0.40, 0.12)], 0.80, 1),
    "cop_pickup":  ("simon_pickup", [(0.05, 0.40), (0.20, 0.21), (0.40, 0.11), (0.64, 0.19), (0.75, 0.33), (0.75, 0.47), (0.56, 0.52),
                                     (0.29, 0.55), (0.14, 0.58)],
                    [(0.55, 0.0), (0.95, 0.0), (0.95, 0.16), (0.55, 0.16)], 0.80, 1),
    "cop_victory": ("simon_victory", [(0.24, 0.29), (0.86, 0.27), (0.84, 0.45), (0.77, 0.58), (0.38, 0.59), (0.28, 0.45)],
                    [(0.16, 0.0), (0.75, 0.0), (0.75, 0.125), (0.45, 0.125), (0.38, 0.17), (0.16, 0.17)], 0.85, 0),
}

SHIRT = (120, 172, 228)      # azzurro camicia
CAP = (28, 40, 92)           # blu berretto
GOLD = (255, 202, 40)
INK = (25, 20, 30, 255)


def lum(p):
    return 0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]


def poly_mask(size, poly):
    w, h = size
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).polygon([(x * w, y * h) for x, y in poly], fill=255)
    return m


def recolor(im, mask, fn):
    px = im.load()
    mk = mask.load()
    w, h = im.size
    for y in range(h):
        for x in range(w):
            if mk[x, y] and px[x, y][3] > 0:
                r = fn(px[x, y])
                if r is not None:
                    px[x, y] = r + (px[x, y][3],)


def is_skin(p):
    r, g, b = p[0], p[1], p[2]
    return r > 150 and r > g + 25 and g > b + 10


def is_ink(p):
    """Contorno: scuro e senza colore (le righe blu scure non sono contorni)."""
    return lum(p) < 45 and p[2] - p[0] < 35


def shirt_fn(p):
    L = lum(p)
    if is_ink(p) or is_skin(p):         # contorni e pelle restano
        return None
    r, g, b = p[0], p[1], p[2]
    blueish = b > r + 20
    neutral = max(r, g, b) - min(r, g, b) < 45 and L > 150
    if not (blueish or neutral):
        return None
    k = 0.9 + 0.08 * min(1.0, L / 235.0) if blueish else min(1.03, 0.55 + L / 500.0)
    return tuple(int(min(255, c * k)) for c in SHIRT)


def cap_fn(p):
    L = lum(p)
    if is_ink(p) or is_skin(p):
        return None
    r, g, b = p[0], p[1], p[2]
    if max(r, g, b) - min(r, g, b) < 50 and L > 150:          # bianco del cappello
        k = 0.75 + 0.35 * min(1.0, L / 240.0)
        return tuple(int(min(255, c * k)) for c in CAP)
    if b > r + 25:                                            # ancora blu -> stemma dorato
        return GOLD
    return None


def shoe_fn(p):
    L = lum(p)
    if L < 45 or is_skin(p):
        return None
    r, g, b = p[0], p[1], p[2]
    if max(r, g, b) - min(r, g, b) < 55 and L > 140:
        g2 = int(35 + 40 * (L - 140) / 115)
        return (g2, g2, g2 + 4)
    return None


def cap_box(im, poly):
    """Riquadro del berretto (pixel ricolorati) per posizionare visiera e stemma."""
    w, h = im.size
    m = poly_mask(im.size, poly)
    px = im.load()
    xs, ys = [], []
    for y in range(h):
        for x in range(w):
            if m.getpixel((x, y)) and px[x, y][3] > 0 and px[x, y][:3] == tuple(px[x, y][:3]) and abs(px[x, y][0] - CAP[0]) < 30 and abs(px[x, y][2] - CAP[2]) < 50 and px[x, y][2] > px[x, y][0]:
                xs.append(x); ys.append(y)
    if not xs:
        return None
    x0, x1 = min(xs), max(xs)
    mid = x0 + (x1 - x0) * 0.5
    front = [y for x, y in zip(xs, ys) if x >= mid]
    return x0, min(ys), x1, max(front) if front else max(ys)


def add_visor(im, box, facing):
    d = ImageDraw.Draw(im)
    x0, y0, x1, y1 = box
    w = x1 - x0
    t = max(2, w // 18)
    if facing == 1:                     # di profilo verso destra: visiera sporgente a destra
        vx0, vx1 = x0 + w * 0.45, x1 + w * 0.28
        d.chord([vx0, y1 - w * 0.08, vx1, y1 + w * 0.1], 0, 180, fill=(20, 20, 26, 255), outline=INK, width=t)
        cx = x0 + w * 0.55
    else:                               # di fronte: visiera sotto il berretto
        d.chord([x0 - w * 0.02, y1 - w * 0.07, x1 + w * 0.02, y1 + w * 0.09], 0, 180, fill=(20, 20, 26, 255), outline=INK, width=t)
        cx = (x0 + x1) / 2
    # stemma
    r = max(3, w * 0.11)
    cy = y0 + (y1 - y0) * 0.55
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=GOLD + (255,), outline=INK, width=max(1, t // 2))



def add_badge(im, cx, cy, r):
    d = ImageDraw.Draw(im)
    import math
    pts = []
    for i in range(10):
        a = -math.pi / 2 + i * math.pi / 5
        rr = r if i % 2 == 0 else r * 0.45
        pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
    d.polygon(pts, fill=GOLD + (255,), outline=INK)


def add_money(im, box):
    """Mazzetta di banconote (al posto del limone nella posa di raccolta)."""
    w, h = im.size
    x0, y0, x1, y1 = box[0] * w, box[1] * h, box[2] * w, box[3] * h
    px = im.load()
    for y in range(int(y0), int(y1)):
        for x in range(int(x0), int(x1)):
            r, g, b, a = px[x, y]
            if a and r > 180 and g > 140 and b < 120:      # giallo del limone -> trasparente
                px[x, y] = (0, 0, 0, 0)
    d = ImageDraw.Draw(im)
    bw, bh = (x1 - x0) * 1.25, (y1 - y0) * 0.7
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2 + bh * 0.1
    for k in range(3):
        oy = -k * bh * 0.18
        d.rounded_rectangle([cx - bw / 2, cy - bh / 2 + oy, cx + bw / 2, cy + bh / 2 + oy], radius=bh * 0.15,
                            fill=(120, 190, 110, 255), outline=INK, width=2)
    d.ellipse([cx - bh * 0.28, cy - bh * 0.28 - bh * 0.36, cx + bh * 0.28, cy + bh * 0.28 - bh * 0.36], fill=(80, 150, 80, 255), outline=INK)
    d.rectangle([cx - bw * 0.08, cy - bh / 2 - bh * 0.36, cx + bw * 0.08, cy + bh / 2 - bh * 0.36], fill=(230, 220, 120, 255))


def add_gun(im, hx, hy, s):
    """Pistola nella mano tesa (canna verso destra)."""
    d = ImageDraw.Draw(im)
    w = max(2, int(s * 0.12))
    d.rectangle([hx - s * 0.1, hy - s * 0.32, hx + s * 0.95, hy - s * 0.05], fill=(45, 45, 52, 255), outline=INK, width=w)   # carrello
    d.rectangle([hx + s * 0.8, hy - s * 0.27, hx + s * 1.02, hy - s * 0.12], fill=(25, 25, 30, 255), outline=INK, width=w)  # canna
    d.polygon([(hx - s * 0.05, hy - s * 0.05), (hx + s * 0.3, hy - s * 0.05), (hx + s * 0.2, hy + s * 0.5), (hx - s * 0.18, hy + s * 0.45)],
              fill=(60, 45, 35, 255), outline=INK)                                                                          # impugnatura
    d.line([hx + s * 0.08, hy - s * 0.27, hx + s * 0.6, hy - s * 0.27], fill=(120, 120, 130, 255), width=max(1, w // 2))   # riflesso


def main():
    src, out = sys.argv[1], sys.argv[2]
    for name, (base, shirt, cap, shoe_y, facing) in POSES.items():
        im = Image.open(f"{src}/{base}.png").convert("RGBA")
        w, h = im.size
        recolor(im, poly_mask(im.size, shirt), shirt_fn)
        recolor(im, poly_mask(im.size, cap), cap_fn)
        if shoe_y < 1.5:
            recolor(im, poly_mask(im.size, [(0, shoe_y), (1, shoe_y), (1, 1), (0, 1)]), shoe_fn)
        box = cap_box(im, cap)
        if box:
            add_visor(im, box, facing)
        if name == "cop_front":
            recolor(im, poly_mask(im.size, [(0.06, 0.53), (0.94, 0.53), (0.94, 0.585), (0.06, 0.585)]),
                    lambda p: shirt_fn(p) if (max(p[:3]) - min(p[:3]) < 45 and lum(p) > 150) else None)
            add_badge(im, w * 0.36, h * 0.37, w * 0.07)
        if name == "cop_side":
            add_badge(im, w * 0.62, h * 0.37, w * 0.09)
        if name == "cop_pickup":
            add_money(im, (0.78, 0.80, 0.94, 0.98))
        if name == "cop_shoot":
            add_gun(im, w * 0.905, h * 0.205, w * 0.1)
        im.save(f"{out}/{name}.png", optimize=True)
        print(name, im.size)


if __name__ == "__main__":
    main()
