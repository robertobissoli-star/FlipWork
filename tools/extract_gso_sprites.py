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


def background(im):
    a = im.astype(int)
    mx, mn = a.max(2), a.min(2)
    cand = (mn > 165) & ((mx - mn) < 38)                 # bianco e ombre grigie chiare
    lab, _ = ndimage.label(cand)
    border = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
    return np.isin(lab, list(border))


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
        m = mask[by0:by1, bx0:bx1].astype(np.uint8) * 255
        alpha = Image.fromarray(m).filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(0.7))
        img = Image.fromarray(rgb).convert("RGBA")
        img.putalpha(alpha)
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
