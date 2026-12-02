"""
Ritaglia l'auto G.S.O. dall'immagine fornita (sfondo bianco).

Uso:  python3 tools/extract_gso_car.py <auto.png> <file_uscita.png>
"""
import sys
import numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage

sys.path.insert(0, __file__.rsplit("/", 1)[0])
from extract_gso_sprites import background  # noqa: E402

im = np.asarray(Image.open(sys.argv[1]).convert("RGB"))
fg = ~background(im)
lab, _ = ndimage.label(fg, structure=np.ones((3, 3)))
ids, cnt = np.unique(lab[lab > 0], return_counts=True)
mask = lab == ids[np.argmax(cnt)]
mask = ndimage.binary_fill_holes(mask)
ys, xs = np.where(mask)
x0, y0, x1, y1 = xs.min(), ys.min(), xs.max() + 1, ys.max() + 1
alpha = Image.fromarray((mask[y0:y1, x0:x1] * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(0.7))
img = Image.fromarray(im[y0:y1, x0:x1]).convert("RGBA")
img.putalpha(alpha)
k = 900 / img.width
img = img.resize((900, int(img.height * k)), Image.LANCZOS)
img.save(sys.argv[2], optimize=True)
print(img.size, "bbox", (x0, y0, x1, y1), "src", im.shape)
