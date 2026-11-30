"""
Estrae gli sprite di Simon Lemon dal foglio del mockup.

Uso:  python3 tools/extract_sprites.py <mockup.png> <cartella_uscita>

Per ogni figura: ritaglio, etichette coperte, sfondo azzurro/nuvole/ombre
rimossi con un riempimento dai bordi (si ferma ai contorni neri del disegno),
bordo ammorbidito, ritaglio stretto. Uscita: PNG con trasparenza.
"""
import sys
from collections import deque
from PIL import Image, ImageFilter

# nome: (riquadro, [etichette da coprire], lato massimo in px, sfondo bianco rimovibile)
SPRITES = {
    "simon_run":     ((4, 404, 306, 702),   [(46, 404, 140, 434)], 420, True),
    "simon_jump":    ((330, 404, 602, 702), [(336, 404, 434, 434)], 420, True),
    "simon_side":    ((958, 44, 1150, 382), [], 420, True),
    "simon_front":   ((712, 44, 902, 382),  [(758, 10, 860, 40)], 420, True),
    "simon_throw":   ((622, 404, 978, 702), [(695, 404, 852, 434)], 520, True),
    "simon_pickup":  ((1072, 404, 1312, 702), [(1058, 404, 1226, 434)], 420, True),
    "simon_victory": ((1412, 404, 1645, 702), [(1437, 404, 1590, 431), (1535, 404, 1592, 435)], 420, False),
    "simon_death":   ((8, 718, 352, 918),   [(176, 718, 262, 748)], 460, True),
    "lemon":         ((838, 758, 922, 848), [], 160, True),
    "lemon_half":    ((1032, 762, 1112, 842), [], 160, True),
    "fx_star":       ((1488, 742, 1602, 852), [], 220, True),
}
SPLASH = (0, 0, 690, 395)


def is_bg(p, allow_white):
    r, g, b = p[0], p[1], p[2]
    light_blue = b >= 175 and b - r >= 30 and g >= 130
    shadow = b >= 170 and b - r >= 70 and g >= 100        # ombra blu sotto i piedi
    whiteish = allow_white and r >= 215 and g >= 220 and b >= 225
    return light_blue or shadow or whiteish


def is_sky(p):
    """Azzurro pieno del cielo (per le zone racchiuse, es. tra le gambe)."""
    r, g, b = p[0], p[1], p[2]
    return b >= 220 and b - r >= 45 and g >= 180


def clear_enclosed_sky(im, min_size=80):
    px = im.load()
    w, h = im.size
    seen = bytearray(w * h)
    for sy in range(h):
        for sx in range(w):
            i = sy * w + sx
            if seen[i] or px[sx, sy][3] == 0 or not is_sky(px[sx, sy]):
                continue
            comp = []
            q = deque([(sx, sy)])
            seen[i] = 1
            while q:
                x, y = q.popleft()
                comp.append((x, y))
                for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                    if 0 <= nx < w and 0 <= ny < h:
                        j = ny * w + nx
                        if not seen[j] and px[nx, ny][3] != 0 and is_sky(px[nx, ny]):
                            seen[j] = 1
                            q.append((nx, ny))
            if len(comp) >= min_size:
                for x, y in comp:
                    px[x, y] = (0, 0, 0, 0)


def cut(sheet, box, labels, allow_white):
    im = sheet.crop(box).convert("RGBA")
    px = im.load()
    w, h = im.size
    # etichette: coperte con il colore del cielo vicino
    for (x0, y0, x1, y1) in labels:
        for y in range(max(0, y0 - box[1]), min(h, y1 - box[1])):
            for x in range(max(0, x0 - box[0]), min(w, x1 - box[0])):
                px[x, y] = (150, 210, 250, 255)
    seen = bytearray(w * h)
    q = deque()
    for x in range(w):
        q.append((x, 0)); q.append((x, h - 1))
    for y in range(h):
        q.append((0, y)); q.append((w - 1, y))
    while q:
        x, y = q.popleft()
        i = y * w + x
        if seen[i]:
            continue
        seen[i] = 1
        if not is_bg(px[x, y], allow_white):
            continue
        px[x, y] = (0, 0, 0, 0)
        if x > 0: q.append((x - 1, y))
        if x < w - 1: q.append((x + 1, y))
        if y > 0: q.append((x, y - 1))
        if y < h - 1: q.append((x, y + 1))
    clear_enclosed_sky(im)
    # bordo morbido
    alpha = im.split()[3].filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(0.8))
    im.putalpha(alpha)
    bbox = alpha.point(lambda a: 255 if a > 20 else 0).getbbox()
    return im.crop(bbox) if bbox else im


def main():
    src, out = sys.argv[1], sys.argv[2]
    sheet = Image.open(src).convert("RGBA")
    for name, (box, labels, max_side, allow_white) in SPRITES.items():
        im = cut(sheet, box, labels, allow_white)
        k = min(1.0, max_side / max(im.size))
        if k < 1.0:
            im = im.resize((int(im.width * k), int(im.height * k)), Image.LANCZOS)
        im.save(f"{out}/{name}.png", optimize=True)
        print(name, im.size)
    splash = sheet.crop(SPLASH).convert("RGB")
    splash.save(f"{out}/splash_art.jpg", quality=90)
    print("splash_art", splash.size)


if __name__ == "__main__":
    main()
