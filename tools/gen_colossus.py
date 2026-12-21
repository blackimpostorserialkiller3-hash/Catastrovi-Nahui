import math
import os
import random
import sys

from PIL import Image

OUT = sys.argv[1]
ENT = os.path.join(OUT, "entity")
os.makedirs(ENT, exist_ok=True)
W, H = 128, 64
rng = random.Random(77)

base = Image.new("RGBA", (W, H), (0, 0, 0, 0))
glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
bp = base.load()
gp = glow.load()


def faces(u, v, w, h, d):
    return {
        "top": (u + d, v, u + d + w, v + d),
        "bottom": (u + d + w, v, u + d + 2 * w, v + d),
        "right": (u, v + d, u + d, v + d + h),
        "front": (u + d, v + d, u + d + w, v + d + h),
        "left": (u + d + w, v + d, u + 2 * d + w, v + d + h),
        "back": (u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h),
    }


def fill(px, rect, fn):
    x0, y0, x1, y1 = rect
    for y in range(int(math.ceil(y0)), int(math.ceil(y1))):
        for x in range(int(math.ceil(x0)), int(math.ceil(x1))):
            c = fn(x - int(math.ceil(x0)), y - int(math.ceil(y0)), int(math.ceil(x1)) - int(math.ceil(x0)), int(math.ceil(y1)) - int(math.ceil(y0)))
            if c is not None:
                px[x, y] = c


def noise(c, amt=8):
    g = rng.randint(-amt, amt)
    return (max(0, min(255, c[0] + g)), max(0, min(255, c[1] + g)), max(0, min(255, c[2] + g)), 255)


DARK = (16, 12, 38, 255)
PLATE = (34, 30, 70, 255)
PINK = (255, 110, 225, 255)
HOT = (255, 214, 255, 255)
WHITE = (246, 242, 255, 255)
RED = (255, 32, 56, 255)
MAROON = (110, 10, 70, 255)
PURPLE = (92, 40, 210, 255)
LILAC = (190, 140, 255, 255)

VEIN = (140, 80, 255, 255)
VEIN_DIM = (70, 36, 150, 255)


def body_tex(off, size, vein_every=4, front_core=False):
    """Black humanoid body part: dark plates with purple energy veins (glow layer)."""
    w, h, d = size
    for name, rect in faces(off[0], off[1], w, h, d).items():
        def bf(x, y, fw, fh, name=name):
            c = noise(DARK if (x + y) % 5 else PLATE)
            if name in ("front", "back", "left", "right") and x == fw // 2 and y % vein_every != 3:
                return VEIN_DIM
            if front_core and name == "front":
                cx = fw // 2 - 1 + int(1.5 * math.sin(y * 0.9))
                if x == cx or (y in (3, 9) and cx - 2 <= x <= cx + 2 and x % 2 == 0):
                    return VEIN
                if (x - (fw - 1) / 2.0) ** 2 + (y - 6.0) ** 2 < 4.5:
                    return HOT
            return c
        fill(bp, rect, bf)
        def bg(x, y, fw, fh, name=name):
            if name in ("front", "back", "left", "right") and x == fw // 2 and y % vein_every != 3:
                return VEIN
            if front_core and name == "front":
                cx = fw // 2 - 1 + int(1.5 * math.sin(y * 0.9))
                if x == cx or (y in (3, 9) and cx - 2 <= x <= cx + 2 and x % 2 == 0):
                    return PINK
                if (x - (fw - 1) / 2.0) ** 2 + (y - 6.0) ** 2 < 4.5:
                    return HOT
            return None
        fill(gp, rect, bg)


body_tex((0, 0), (12, 14, 6), front_core=True)   # torso
body_tex((64, 0), (5, 14, 5))                      # leg
body_tex((88, 0), (4, 8, 4), vein_every=3)         # upper arm / forearm

plate = faces(40, 0, 5, 3, 6)
for name, rect in plate.items():
    fill(bp, rect, lambda x, y, fw, fh: noise(PLATE if (x + y) % 3 else DARK))
    fill(gp, rect, lambda x, y, fw, fh: VEIN if (x == 0 or y == 0) and (x + y) % 2 == 0 else None)

hand = faces(106, 0, 5, 4, 5)
for name, rect in hand.items():
    fill(bp, rect, lambda x, y, fw, fh: noise(PLATE if (x + y) % 3 else DARK))
    fill(gp, rect, lambda x, y, fw, fh: VEIN_DIM if y == 0 else None)
for name, rect in faces(106, 10, 1, 5, 1).items():
    fill(bp, rect, lambda x, y, fw, fh: (240, 226, 255, 255))
    fill(gp, rect, lambda x, y, fw, fh: (150, 100, 220, 255))

head = faces(0, 20, 8, 8, 4)
for name, rect in head.items():
    def hf(x, y, fw, fh, name=name):
        c = WHITE
        if x == 0 or y == 0 or x == fw - 1 or y == fh - 1:
            c = (255, 190, 245, 255)
        if name == "front":
            ex, ey = 3.5, 3.6
            if ((x - ex) / 1.0) ** 2 + ((y - ey) / 1.6) ** 2 <= 1.0:
                return (120, 10, 25, 255)
            if ((x - ex) / 1.9) ** 2 + ((y - ey) / 2.9) ** 2 <= 1.0:
                return (6, 0, 14, 255)
            if ((x - ex) / 2.7) ** 2 + ((y - ey) / 3.7) ** 2 <= 1.0:
                return (255, 150, 190, 255)
        return c
    fill(bp, rect, hf)
    def hg(x, y, fw, fh, name=name):
        if name == "front":
            ex, ey = 3.5, 3.6
            if ((x - ex) / 1.0) ** 2 + ((y - ey) / 1.6) ** 2 <= 1.0:
                return RED
            if ((x - ex) / 1.9) ** 2 + ((y - ey) / 2.9) ** 2 <= 1.0:
                return None
            if ((x - ex) / 2.7) ** 2 + ((y - ey) / 3.7) ** 2 <= 1.0:
                return (255, 80, 150, 255)
        if x == 0 or y == 0 or x == fw - 1 or y == fh - 1:
            return PINK
        return (140, 118, 150, 255)
    fill(gp, rect, hg)

spike = faces(26, 20, 5, 12, 3)
for name, rect in spike.items():
    def sf(x, y, fw, fh, name=name):
        if name in ("top", "bottom", "left", "right"):
            return PINK
        if x == 0 or x == fw - 1:
            return (255, 190, 245, 255)
        return WHITE
    fill(bp, rect, sf)
    def sg(x, y, fw, fh, name=name):
        if name in ("top", "bottom", "left", "right"):
            return PINK
        if x == 0 or x == fw - 1:
            return PINK
        return (150, 125, 160, 255) if y % 3 == 0 else (125, 100, 140, 255)
    fill(gp, rect, sg)

jaw = faces(44, 20, 7, 3, 5)
for name, rect in jaw.items():
    fill(bp, rect, lambda x, y, fw, fh, name=name: noise(MAROON if name == "top" else (60, 8, 48, 255)))
    fill(gp, rect, lambda x, y, fw, fh, name=name: (210, 30, 130, 255) if name == "top" else (120, 14, 80, 255))

for off in ((70, 20), (70, 24)):
    t = faces(off[0], off[1], 1, 2, 1)
    for name, rect in t.items():
        fill(bp, rect, lambda x, y, fw, fh: (240, 226, 255, 255))
        fill(gp, rect, lambda x, y, fw, fh: (150, 20, 100, 255))

shard = faces(76, 20, 2, 3, 2)
for name, rect in shard.items():
    fill(bp, rect, lambda x, y, fw, fh: (250, 200, 245, 255))
    fill(gp, rect, lambda x, y, fw, fh: PINK)

tent = faces(0, 40, 4.4, 4.5, 4.4)
for name, rect in tent.items():
    def pf(x, y, fw, fh):
        g = (y * 17 + x * 5) % 9
        if g == 0:
            return LILAC
        return noise(PURPLE, 10)
    fill(bp, rect, pf)
    def pg(x, y, fw, fh):
        g = (y * 17 + x * 5) % 9
        if g == 0:
            return (255, 255, 255, 255)
        return (150 + (x * 7) % 40, 90 + (y * 11) % 40, 255, 255)
    fill(gp, rect, pg)

# rift anchor crystal (64x32)
ab = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
ag = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
abp, agp = ab.load(), ag.load()
for name, rect in faces(0, 0, 6, 10, 6).items():
    fill(abp, rect, lambda x, y, fw, fh: noise((236, 150, 255, 255), 14))
    fill(agp, rect, lambda x, y, fw, fh: (255, 190, 255, 255) if (x + y) % 3 else (255, 255, 255, 255))
for name, rect in faces(0, 16, 10, 2, 10).items():
    fill(abp, rect, lambda x, y, fw, fh: noise((40, 20, 90, 255), 8))
    fill(agp, rect, lambda x, y, fw, fh: (150, 90, 255, 255) if (x + y) % 2 else None)
ab.save(os.path.join(ENT, "rift_anchor.png"))
ag.save(os.path.join(ENT, "rift_anchor_glow.png"))

base.save(os.path.join(ENT, "rift_colossus.png"))
glow.save(os.path.join(ENT, "rift_colossus_glow.png"))
print("ok", base.size)
