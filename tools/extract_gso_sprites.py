"""
Ritaglia gli sprite di G.S.O. dai due fogli dei personaggi (sfondo bianco).

Uso:  python3 tools/extract_gso_sprites.py <foglio_poliziotta_ladro.png> <foglio_simon.png> <cartella_uscita>

Per ogni figura: sfondo bianco e ombre grigie rimossi (riempimento dai bordi),
si tiene solo la figura principale del riquadro (niente limoni in volo o "!!"),
bordo ammorbidito. Nelle pose di lancio la mano riceve una pistola (al posto del limone).
"""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage

# nome: (foglio 0 = poliziotta/ladro, 1 = Simon, riquadro x0, y0, x1, y1)
SPRITES = {
    # Simon
    "s_portrait": (1, 34, 3, 372, 671),
    "s_head": (1, 10, 669, 305, 1024),
    **{f"s_walk{i + 1}": (1, x0, 2, x1, 256) for i, (x0, x1) in enumerate(
        [(423, 583), (602, 764), (780, 956), (974, 1143), (1162, 1332), (1352, 1502)])},
    **{f"s_run{i + 1}": (1, x0, y0, x1, y1) for i, (x0, y0, x1, y1) in enumerate(
        [(415, 272, 592, 492), (611, 272, 782, 492), (799, 272, 976, 491), (986, 272, 1168, 492),
         (1178, 272, 1356, 490), (1354, 272, 1519, 490), (391, 506, 588, 722), (604, 507, 788, 722),
         (796, 507, 975, 722)])},
    "s_victory": (1, 996, 499, 1198, 708),
    "s_pickup": (1, 1210, 511, 1458, 720),
    "s_shoot": (1, 604, 766, 903, 1013),
    "s_dizzy": (1, 1046, 763, 1325, 1017),
    # poliziotta
    "w_portrait": (0, 16, 3, 308, 635),
    **{f"w_stand{i + 1}": (0, x0, 2, x1, 241) for i, (x0, x1) in enumerate([(349, 487), (528, 647), (692, 816)])},
    **{f"w_walk{i + 1}": (0, x0, 6, x1, 240) for i, (x0, x1) in enumerate([(863, 989), (1034, 1169), (1201, 1342), (1379, 1515)])},
    **{f"w_run{i + 1}": (0, x0, 252, x1, 475) for i, (x0, x1) in enumerate(
        [(343, 503), (540, 676), (712, 842), (882, 1014), (1047, 1183), (1216, 1356)])},
    "w_shoot": (0, 594, 475, 820, 655),
    "w_victory": (0, 934, 475, 1146, 661),
    "w_pickup": (0, 381, 472, 572, 653),
    # ladro
    "t_portrait": (0, 13, 649, 322, 1024),
    **{f"t_sneak{i + 1}": (0, x0, y0, x1, 856) for i, (x0, y0, x1) in enumerate(
        [(371, 671, 548), (553, 680, 723), (750, 679, 919), (946, 684, 1107), (1145, 692, 1304)])},
    "t_run1": (0, 361, 865, 526, 1021),
    "t_run2": (0, 556, 866, 712, 1021),
    "t_surprised": (0, 1161, 885, 1341, 1022),
}

# pistola nella mano tesa delle pose di sparo: (x, y relativi alla figura, dimensione relativa all'altezza)
GUNS = {"s_shoot": (0.955, 0.205, 0.13), "w_shoot": (0.955, 0.27, 0.13)}

# poliziotta: centro degli occhi (sinistro, destro) in pixel della figura ritagliata
EYES = {
    "w_portrait": ((159, 128), (204, 127)), "w_stand1": ((92, 58), (112, 58)),
    "w_stand2": ((71, 57), (89, 56)), "w_stand3": ((73, 54), (91, 53)),
    "w_walk1": ((82, 52), (99, 52)), "w_walk2": ((85, 51), (101, 49)),
    "w_walk3": ((85, 51), (100, 50)), "w_walk4": ((86, 51), (101, 51)),
    "w_run1": ((107, 60), (126, 59)), "w_run2": ((90, 55), (106, 53)),
    "w_run3": ((84, 54), (100, 51)), "w_run4": ((84, 54), (98, 50)),
    "w_run5": ((93, 54), (109, 53)), "w_run6": ((92, 53), (108, 50)),
    "w_shoot": ((127, 53), (143, 51)), "w_victory": ((112, 54), (131, 54)),
    "w_pickup": ((144, 52), (164, 53)),
}


def background(im):
    a = im.astype(int)
    mx, mn = a.max(2), a.min(2)
    cand = (mn > 165) & ((mx - mn) < 38)                 # bianco e ombre grigie chiare
    lab, _ = ndimage.label(cand)
    border = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
    return np.isin(lab, list(border))


def white_holes(rgb, mask, strict):
    """Buchi di sfondo chiusi dentro la figura (tra le gambe, tra braccio e corpo)."""
    a = rgb.astype(int)
    mn, mx = a.min(2), a.max(2)
    cand = mask & (mn > 205) & ((mx - mn) < 30)
    lab, k = ndimage.label(cand)
    out = np.zeros_like(mask)
    for i in range(1, k + 1):
        m = lab == i
        n = m.sum()
        mean = mn[m].mean()
        pure = (mn[m] >= 250).mean()
        if strict:
            ok = n >= 150 and mean >= 248 and pure >= 0.35
        else:
            ok = (n >= 120 and mean >= 246.5) or (n >= 40 and mean >= 248 and pure >= 0.3)
        if ok:
            out |= ndimage.binary_dilation(m, iterations=1) & (mn > 185)
    return out


def remove_ponytail(rgb, mask, eyes, deep=False):
    """Toglie la coda di cavallo: capelli castani dietro il berretto."""
    a = rgb.astype(int)
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    h, w = mask.shape
    (lx, ly), (rx, ry) = eyes
    d = max(8.0, float(np.hypot(rx - lx, ry - ly)))
    top = int(min(ly, ry) - 2.2 * d)
    cap = mask & (b > r + 25) & (b > 60)
    cap[max(0, int(min(ly, ry) - 0.6 * d)):] = False
    cap[:max(0, top)] = False
    ys, xs = np.where(cap)
    xcut = int(max(xs.min() + 0.15 * d if len(xs) else 0, lx - 1.75 * d))
    ytop = max(0, int(min(ly, ry) - 1.6 * d))
    ybot = int(min(h, max(ly, ry) + (3.2 if deep else 4.0) * d))
    hair = mask & (r > g) & (g > b) & (r - b > 40) & (r < 175) & (g < 115)
    dark = mask & (a.max(2) < 80)
    skin = (r > 170) & (r > b + 40) & (g > 100)
    navy = (b > r + 12) & (b > 45)
    hl, hk = ndimage.label(hair & (np.arange(w)[None, :] < xcut) & (np.arange(h)[:, None] < ybot))
    if hk:
        hs = ndimage.sum(np.ones_like(hl), hl, range(1, hk + 1))
        hair = np.isin(hl, [i + 1 for i, v in enumerate(hs) if v >= 0.2 * d * d])   # niente ombre della pelle
    near = ndimage.binary_dilation(hair, iterations=3)
    zone = np.zeros_like(mask)
    zone[ytop:ybot, :xcut] = True
    hz = np.zeros_like(mask)
    hz[:ybot, :xcut] = True
    near_skin = ndimage.binary_dilation(skin, iterations=2)
    cut = ((hz & hair) | (zone & dark & near)) & ~navy
    if deep:   # ritratto: la coda scende dietro la testa, via tutto cio' che non e' pelle o divisa
        cut |= zone & mask & ~skin & ~navy & ~(dark & near_skin)
    m2 = mask & ~cut
    # via le ciocche sottili rimaste
    opened = ndimage.binary_opening(m2, iterations=2)
    m2 = np.where(hz, opened, m2)
    lab, _ = ndimage.label(m2, structure=np.ones((3, 3)))
    ids, cnt = np.unique(lab[lab > 0], return_counts=True)
    big = ids[np.argmax(cnt)]
    hd = hair | dark
    keep = [i for i, c in zip(ids, cnt) if i == big or
            (c >= 0.03 * cnt.max() and hd[lab == i].mean() < 0.5)]   # parti staccate grandi (es. braccio alzato)
    m2 = np.isin(lab, keep)
    # contorno scuro sul nuovo bordo
    edge = m2 & ~ndimage.binary_erosion(m2, iterations=2) & ndimage.binary_dilation(cut, iterations=2)
    rgb = rgb.copy()
    rgb[edge] = (40, 25, 20)
    return rgb, m2


def eyes_and_glasses(img, eyes, scale=1.0):
    """Occhi piccoli e neri e occhiali tondi."""
    (lx, ly), (rx, ry) = eyes
    d = float(np.hypot(rx - lx, ry - ly))
    px = img.load()
    a = np.asarray(img).astype(int)
    # colore della pelle: guancia sotto gli occhi
    samples = []
    for ex, ey in eyes:
        for dx in range(-2, 3):
            y = int(ey + 0.55 * d)
            x = int(ex + dx)
            if 0 <= y < img.height and 0 <= x < img.width:
                c = a[y, x]
                if c[3] > 200 and c[0] > 170 and c[0] > c[2] + 40:
                    samples.append(c[:3])
    skin = tuple(int(v) for v in np.median(samples, 0)) if samples else (236, 170, 130)
    d2 = ImageDraw.Draw(img)
    erx, ery = 0.24 * d, 0.36 * d
    for ex, ey in eyes:
        d2.ellipse([ex - erx, ey - ery, ex + erx, ey + ery], fill=skin + (255,))
    pr = max(1.3, 0.11 * d)
    for ex, ey in eyes:
        d2.ellipse([ex - pr, ey - pr, ex + pr, ey + pr], fill=(10, 10, 12, 255))
    # occhiali
    gr = 0.42 * d
    lw = max(2, int(round(0.11 * d)))
    frame = (20, 18, 24, 255)
    lens = Image.new("RGBA", img.size, (0, 0, 0, 0))
    dl = ImageDraw.Draw(lens)
    for ex, ey in eyes:
        dl.ellipse([ex - gr, ey - gr * 0.85, ex + gr, ey + gr * 0.85], fill=(200, 230, 255, 60))
    lens.putalpha(Image.fromarray(np.minimum(np.asarray(lens)[..., 3], np.asarray(img)[..., 3])))
    img.alpha_composite(lens)
    for ex, ey in eyes:
        d2.ellipse([ex - gr, ey - gr * 0.85, ex + gr, ey + gr * 0.85], outline=frame, width=lw)
    d2.line([lx + gr * 0.9, ly - gr * 0.1, rx - gr * 0.9, ry - gr * 0.1], fill=frame, width=lw)
    # stanghetta verso l'orecchio
    d2.line([lx - gr, ly - gr * 0.15, lx - gr - 0.55 * d, ly - gr * 0.05], fill=frame, width=lw)
    # riflesso
    for ex, ey in eyes:
        d2.arc([ex - gr * 0.65, ey - gr * 0.6, ex + gr * 0.2, ey + gr * 0.2], 190, 250, fill=(255, 255, 255, 230), width=max(1, lw - 1))


def lemon_to_money(img, cx, cy, r):
    """Toglie il limone dalla mano e disegna un sacco di banconote."""
    a = np.array(img)
    y0, y1, x0, x1 = int(cy - r * 1.4), int(cy + r * 1.4), int(cx - r * 1.4), int(cx + r * 1.4)
    sub = a[y0:y1, x0:x1].astype(int)
    yel = (sub[..., 0] > 170) & (sub[..., 1] > 150) & (sub[..., 2] < 120)
    yel = ndimage.binary_dilation(yel, iterations=2)
    sub[yel, 3] = 0
    a[y0:y1, x0:x1] = sub
    img.paste(Image.fromarray(a.astype(np.uint8)))
    d = ImageDraw.Draw(img)
    ink = (40, 25, 15, 255)
    lw = max(2, int(r * 0.12))
    d.ellipse([cx - r, cy - r * 0.75, cx + r, cy + r * 1.05], fill=(196, 150, 90, 255), outline=ink, width=lw)
    d.polygon([(cx - r * 0.35, cy - r * 0.7), (cx + r * 0.35, cy - r * 0.7), (cx + r * 0.55, cy - r * 1.25), (cx - r * 0.55, cy - r * 1.25)],
              fill=(196, 150, 90, 255), outline=ink)
    d.rectangle([cx - r * 0.75, cy - r * 1.45, cx - r * 0.05, cy - r * 1.05], fill=(110, 170, 90, 255), outline=ink, width=1)
    d.rectangle([cx - r * 0.1, cy - r * 1.5, cx + r * 0.65, cy - r * 1.1], fill=(120, 185, 100, 255), outline=ink, width=1)
    d.line([cx - r * 0.42, cy - r * 0.7, cx + r * 0.42, cy - r * 0.7], fill=ink, width=lw)
    try:
        from PIL import ImageFont
        font = ImageFont.truetype("DejaVuSans-Bold.ttf", int(r * 1.1))
    except OSError:
        font = None
    d.text((cx, cy + r * 0.15), "€", fill=ink, font=font, anchor="mm")


def add_gun(img, gx, gy, s):
    d = ImageDraw.Draw(img)
    ink = (25, 20, 30, 255)
    w = max(2, int(s * 0.08))
    d.rectangle([gx - s * 0.1, gy - s * 0.34, gx + s * 0.95, gy - s * 0.06], fill=(45, 45, 52, 255), outline=ink, width=w)
    d.rectangle([gx + s * 0.85, gy - s * 0.28, gx + s * 1.05, gy - s * 0.12], fill=(25, 25, 30, 255), outline=ink, width=w)
    d.polygon([(gx - s * 0.05, gy - s * 0.06), (gx + s * 0.3, gy - s * 0.06), (gx + s * 0.18, gy + s * 0.48), (gx - s * 0.2, gy + s * 0.42)],
              fill=(40, 40, 46, 255), outline=ink)
    d.line([gx + s * 0.05, gy - s * 0.28, gx + s * 0.7, gy - s * 0.28], fill=(130, 130, 140, 255), width=max(1, w // 2))


def main():
    sheets = [np.asarray(Image.open(p).convert("RGB")) for p in sys.argv[1:3]]
    out = sys.argv[3]
    fgs = []
    for sh in sheets:
        fg = ~background(sh)
        lab, _ = ndimage.label(fg, structure=np.ones((3, 3)))
        fgs.append(lab)
    for name, (si, x0, y0, x1, y1) in SPRITES.items():
        sh, lab = sheets[si], fgs[si]
        sub = lab[y0:y1, x0:x1]
        ids, counts = np.unique(sub[sub > 0], return_counts=True)
        main_id = ids[np.argmax(counts)]
        mask = (lab == main_id)
        ys, xs = np.where(mask)
        bx0, by0, bx1, by1 = xs.min(), ys.min(), xs.max() + 1, ys.max() + 1
        rgb = sh[by0:by1, bx0:bx1]
        mk = mask[by0:by1, bx0:bx1]
        if not name.endswith(("portrait", "head")):
            mk = mk & ~white_holes(rgb, mk, strict=name.startswith("t_"))
        eyes = EYES.get(name)
        if eyes:
            rgb, mk = remove_ponytail(rgb, mk, eyes, deep=name == "w_portrait")
        m = mk.astype(np.uint8) * 255
        alpha = Image.fromarray(m).filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(0.7))
        img = Image.fromarray(rgb).convert("RGBA")
        img.putalpha(alpha)
        if eyes:
            eyes_and_glasses(img, eyes)
        if name == "w_pickup":
            lemon_to_money(img, 54, 55, 16)
        if name in GUNS:
            fx, fy, fs = GUNS[name]
            pad = int(img.height * fs * 1.2)                  # spazio a destra per la canna
            wide = Image.new("RGBA", (img.width + pad, img.height), (0, 0, 0, 0))
            wide.alpha_composite(img, (0, 0))
            add_gun(wide, img.width * fx, img.height * fy, img.height * fs)
            img = wide
        if max(img.size) > 520:
            k = 520 / max(img.size)
            img = img.resize((int(img.width * k), int(img.height * k)), Image.LANCZOS)
        img.save(f"{out}/{name}.png", optimize=True)
        print(name, img.size)


if __name__ == "__main__":
    main()
