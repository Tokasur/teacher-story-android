#!/usr/bin/env python3
"""Compare deux dossiers d'images : compare.py <windows> <java> [planche.png motif]

Pour chaque image : part des pixels identiques, presque identiques (écart de 1 à 3) et différents.
"""
import glob
import os
import sys

import numpy as np
from PIL import Image


def load(p):
    a = np.asarray(Image.open(p).convert('RGBA')).astype(np.int32)  # 255 x 255 dépasse 16 bits
    # Couleur prémultipliée : celle d'un pixel transparent ne compte pas.
    k = a.copy()
    k[..., :3] = a[..., :3] * a[..., 3:] // 255
    return k


def main():
    ref, new = sys.argv[1], sys.argv[2]
    for p in sorted(glob.glob(os.path.join(ref, '*.png'))):
        n = os.path.basename(p)
        q = os.path.join(new, n)
        if not os.path.exists(q):
            continue
        a, b = load(p), load(q)
        if a.shape != b.shape:
            print('%-22s tailles %s / %s' % (n, a.shape, b.shape))
            continue
        d = np.abs(a - b).max(axis=2)
        t = d.size
        print('%-22s identiques %6.2f %%  proches %6.2f %%  différents %6.2f %% (%d px)  écart max %d' % (
            n, 100 * (d == 0).sum() / t, 100 * ((d > 0) & (d <= 3)).sum() / t, 100 * (d > 3).sum() / t, (d > 3).sum(), d.max()))
    if len(sys.argv) > 4:
        rows = []
        for m in sys.argv[4:]:
            a, b = (Image.open(os.path.join(x, m + '.png')).convert('RGBA') for x in (ref, new))
            bg = [Image.new('RGBA', a.size, (255, 255, 255, 255)) for _ in range(2)]
            bg[0].alpha_composite(a)
            bg[1].alpha_composite(b)
            x, y = (np.asarray(i.convert('RGB')).astype(np.int16) for i in bg)
            d = np.clip(255 - np.abs(x - y) * 4, 0, 255).astype(np.uint8)
            rows += [np.vstack([x.astype(np.uint8), y.astype(np.uint8), d])]
        w = max(r.shape[1] for r in rows)
        rows = [np.pad(r, ((0, 6), (0, w - r.shape[1]), (0, 0)), constant_values=128) for r in rows]
        im = Image.fromarray(np.vstack(rows))
        k = 2 if im.width < 700 else 1
        im.resize((im.width * k, im.height * k), 0).save(sys.argv[3])


if __name__ == '__main__':
    main()
