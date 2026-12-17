import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

OUT = sys.argv[1]
ENT = os.path.join(OUT, "entity")
ITEM = os.path.join(OUT, "item")
EFFECT = os.path.join(OUT, "mob_effect")
for d in (ENT, ITEM, EFFECT):
    os.makedirs(d, exist_ok=True)

rng = random.Random(1337)
PH = [rng.uniform(0, 6.283) for _ in range(6)]
SPIKES = [(rng.uniform(0, 6.283), rng.uniform(0.10, 0.26), rng.uniform(0.025, 0.06)) for _ in range(14)]
AX, AY, C = 38.0, 86.0, 128.0


def edge(theta):
    f = 1.0 + 0.10 * np.sin(5 * theta + PH[0]) + 0.07 * np.sin(11 * theta + PH[1]) + 0.05 * np.sin(23 * theta + PH[2])
    for ang, amp, wid in SPIKES:
        d = np.arctan2(np.sin(theta - ang), np.cos(theta - ang))
        f = f + amp * np.exp(-(d / wid) ** 2)
    return f


def rift_textures():
    ys, xs = np.mgrid[0:256, 0:256].astype(np.float64)
    nx = (xs - C) / AX
    ny = (ys - C) / AY
    theta = np.arctan2(ny, nx)
    d = np.sqrt(nx * nx + ny * ny)
    f = edge(theta)
    e = d - f

    alpha = np.clip((f - d) / 0.03, 0.0, 1.0)
    core = np.zeros((256, 256, 4), dtype=np.uint8)
    core[..., 0] = 6
    core[..., 1] = 0
    core[..., 2] = 14
    core[..., 3] = (alpha * 255).astype(np.uint8)
    srng = np.random.default_rng(5)
    stars = (srng.random((256, 256)) < 0.0025) & (d < f * 0.8)
    core[stars, 0] = 200
    core[stars, 1] = 160
    core[stars, 2] = 255
    Image.fromarray(core, "RGBA").save(os.path.join(ENT, "rift_core.png"))

    inten = np.exp(-(e / 0.05) ** 2)
    inten = inten + np.where(e > 0, 0.28 * np.exp(-np.maximum(e, 0) / 0.35), 0.0)
    inten = inten + np.where(e < 0, 0.35 * np.exp(e / 0.12), 0.0)

    cracks = Image.new("L", (256, 256), 0)
    draw = ImageDraw.Draw(cracks)
    crng = random.Random(99)
    for _ in range(12):
        a = crng.uniform(0, 6.283)
        fa = float(edge(np.array(a)))
        x = C + math.cos(a) * AX * fa
        y = C + math.sin(a) * AY * fa
        ang = a
        for _ in range(crng.randint(4, 9)):
            ang += crng.uniform(-0.55, 0.55)
            step = crng.uniform(5, 10)
            nx2 = x + math.cos(ang) * step
            ny2 = y + math.sin(ang) * step
            draw.line([(x, y), (nx2, ny2)], fill=255, width=2)
            x, y = nx2, ny2
    cracks = cracks.filter(ImageFilter.GaussianBlur(1.0))
    inten = np.maximum(inten, np.asarray(cracks, dtype=np.float64) / 255.0 * 0.95)

    fade = np.clip(np.minimum(np.minimum(xs, 255 - xs), np.minimum(ys, 255 - ys)) / 14.0, 0.0, 1.0)
    inten = np.clip(inten * fade, 0.0, 1.0)

    mix = 0.5 + 0.5 * np.sin(theta * 2 + 1.0)
    purple = np.array([160, 70, 255], dtype=np.float64)
    cyan = np.array([70, 210, 255], dtype=np.float64)
    col = purple[None, None, :] * (1 - mix[..., None]) + cyan[None, None, :] * mix[..., None]
    white = 255.0
    w = (inten ** 2 * 0.6)[..., None]
    col = col * (1 - w) + white * w
    glow = np.zeros((256, 256, 4), dtype=np.uint8)
    glow[..., :3] = np.clip(col, 0, 255).astype(np.uint8)
    glow[..., 3] = (inten * 255).astype(np.uint8)
    Image.fromarray(glow, "RGBA").save(os.path.join(ENT, "rift_glow.png"))


def black_hole_textures():
    Image.new("RGBA", (16, 16), (0, 0, 0, 255)).save(os.path.join(ENT, "black_hole_core.png"))
    w, h = 128, 64
    r = np.linspace(0, 1, w)[None, :]
    t = (np.arange(h) / h)[:, None]
    n = 0.5 + 0.5 * (0.5 * np.sin(2 * np.pi * 3 * t + 8 * r) + 0.3 * np.sin(2 * np.pi * 7 * t + 17 * r + 1.3)
                     + 0.2 * np.sin(2 * np.pi * 13 * t - 30 * r + 2.1))
    alpha = np.clip(1 - r, 0, 1) ** 1.4 * (0.45 + 0.55 * n) * np.clip(r / 0.04, 0, 1)
    stops = [0.0, 0.12, 0.35, 0.65, 1.0]
    cols = [(255, 252, 235), (255, 214, 130), (255, 140, 40), (200, 50, 15), (70, 8, 8)]
    img = np.zeros((h, w, 4), dtype=np.uint8)
    for ch in range(3):
        line = np.interp(r[0], stops, [c[ch] for c in cols])
        img[..., ch] = np.broadcast_to(line, (h, w)).astype(np.uint8)
    img[..., 3] = (np.clip(alpha, 0, 1) * 255).astype(np.uint8)
    Image.fromarray(img, "RGBA").save(os.path.join(ENT, "accretion_disk.png"))


def paint_box(px, u, v, w, h, d, fn):
    faces = {
        "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
        "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
    }
    for name, (x0, y0, fw, fh) in faces.items():
        for ly in range(fh):
            for lx in range(fw):
                px[x0 + lx, y0 + ly] = fn(name, lx, ly, fw, fh)


BOXES = {
    "head": (0, 0, 8, 8, 8), "body": (16, 16, 8, 12, 4),
    "rarm": (40, 16, 4, 12, 4), "larm": (32, 48, 4, 12, 4),
    "rleg": (0, 16, 4, 12, 4), "lleg": (16, 48, 4, 12, 4),
}


def skin(name, painter):
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()
    for part, (u, v, w, h, d) in BOXES.items():
        paint_box(px, u, v, w, h, d, lambda f, lx, ly, fw, fh, p=part: painter(p, f, lx, ly, fw, fh))
    img.save(os.path.join(ENT, name))


def is_edge(lx, ly, fw, fh):
    return lx == 0 or ly == 0 or lx == fw - 1 or ly == fh - 1


def patch(part, f, lx, ly, fw, fh):
    pal = [(255, 170, 190, 255), (255, 226, 150, 255), (170, 220, 200, 255), (190, 170, 235, 255)]
    k = (hash((part, f, lx // 4, ly // 4)) & 0xFFFF) % 4
    c = pal[k]
    if lx % 4 == 3 or ly % 4 == 3:
        c = (int(c[0] * 0.6), int(c[1] * 0.6), int(c[2] * 0.6), 255) if (lx + ly) % 2 == 0 else c
    if part == "head" and f == "front":
        c = (255, 236, 210, 255)
        if (lx, ly) in ((1, 3), (2, 3), (1, 4), (2, 4), (5, 3), (6, 3), (5, 4), (6, 4)):
            c = (25, 20, 30, 255)
        if (lx, ly) in ((1, 3), (5, 3)):
            c = (255, 255, 255, 255)
        if ly == 6 and 2 <= lx <= 5:
            c = (120, 60, 70, 255) if lx % 2 == 0 else (255, 236, 210, 255)
    return c


def static(part, f, lx, ly, fw, fh):
    g = random.Random(hash((part, f, lx, ly)) & 0xFFFFF).randint(60, 220)
    if part == "head":
        c = (g, g, g, 255)
        if ly % 2 == 1:
            c = (g // 2, g // 2, g // 2, 255)
        if f == "front":
            if ly == 3 and (1 <= lx <= 2 or 5 <= lx <= 6):
                c = (0, 255, 255, 255)
            if ly == 3 and (lx == 3 or lx == 7):
                c = (255, 0, 200, 255)
            if ly == 6 and 2 <= lx <= 5:
                c = (255, 0, 200, 255)
        return c
    base = (40, 50, 70, 255)
    if ly % 5 == 0:
        base = (0, 200, 220, 255) if (lx + ly) % 2 == 0 else (220, 0, 180, 255)
    if g > 200:
        base = (g, g, g, 255)
    return base


def echo(part, f, lx, ly, fw, fh):
    c = (90, 230, 255, 255)
    if is_edge(lx, ly, fw, fh):
        c = (50, 160, 215, 255)
    if lx % 4 == 0:
        c = (int(c[0] * 0.5 + 255 * 0.5), int(c[1] * 0.5 + 90 * 0.5), int(c[2] * 0.5 + 170 * 0.5), 255)
    if part == "head" and f == "front":
        if (1 <= lx <= 2 or 5 <= lx <= 6) and 3 <= ly <= 4:
            c = (255, 255, 255, 255)
        if (lx in (2, 5)) and ly == 4:
            c = (20, 60, 120, 255)
        if ly == 6 and lx in (3, 4):
            c = (30, 100, 160, 255)
    return c


def sketch(part, f, lx, ly, fw, fh):
    c = (245, 245, 240, 255)
    if is_edge(lx, ly, fw, fh):
        c = (20, 20, 20, 255)
    elif (lx + ly) % 3 == 0 and (hash((part, f, lx // 2, ly // 2)) & 3) == 0:
        c = (90, 90, 90, 255)
    if part == "head":
        if f == "top":
            c = (20, 20, 20, 255) if (lx * 7 + ly * 3) % 4 else (80, 80, 80, 255)
        if f == "front":
            if (lx in (2, 5)) and 3 <= ly <= 4:
                c = (10, 10, 10, 255)
            if ly == 6 and 2 <= lx <= 5:
                c = (10, 10, 10, 255)
    return c


def colossus(part, f, lx, ly, fw, fh):
    g = random.Random(hash((part, f, lx, ly)) & 0xFFFFF).randint(-8, 8)
    c = (18 + g, 10 + g // 2, 28 + g, 255)
    if part in ("body", "rarm") and ly < 4:
        c = (52 + g, 56 + g, 78 + g, 255)
        if lx % 4 == 1 and ly == 2:
            c = (150, 150, 170, 255)
    cr = random.Random(hash((part, f, lx // 2)) & 0xFFFF)
    cx = cr.randint(0, max(fw - 1, 1))
    if cr.random() < 0.6:
        drift = (ly // 3) % 2
        if lx == min(cx + drift, fw - 1):
            c = (190, 90, 255, 255)
        elif lx == min(cx + drift, fw - 1) + 1:
            c = (80, 30, 140, 255)
    if part == "head" and f == "front":
        if ly == 3 and (1 <= lx <= 2 or 5 <= lx <= 6):
            c = (140, 255, 255, 255)
        if ly == 4 and (lx in (1, 2, 5, 6)):
            c = (50, 150, 190, 255)
        if ly == 6 and 2 <= lx <= 5:
            c = (255, 90, 220, 255) if lx % 2 == 0 else (120, 30, 110, 255)
    return c


def hat_overlay():
    img = Image.open(os.path.join(ENT, "rift_colossus.png"))
    px = img.load()

    def fn(face, lx, ly, fw, fh):
        if face in ("front", "back", "left", "right") and ly == 0 and lx % 2 == 0:
            return (140, 60, 220, 255)
        if face == "top" and (lx + ly) % 3 == 0:
            return (140, 60, 220, 255)
        return (0, 0, 0, 0)

    paint_box(px, 32, 0, 8, 8, 8, fn)
    img.save(os.path.join(ENT, "rift_colossus.png"))


def draw_item(name, painter, size=16):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    painter(ImageDraw.Draw(img))
    folder = EFFECT if name == "rift_sickness.png" else ITEM
    img.save(os.path.join(folder, name))


def shard(d):
    d.polygon([(8, 1), (12, 6), (10, 14), (6, 14), (4, 6)], fill=(140, 220, 255, 255), outline=(60, 120, 220, 255))
    d.polygon([(8, 1), (12, 6), (8, 7)], fill=(190, 150, 255, 255))
    d.line([(8, 3), (6, 9)], fill=(235, 250, 255, 255))


def charm(d):
    d.ellipse((2, 3, 13, 14), outline=(255, 200, 60, 255), width=2)
    d.ellipse((6, 7, 9, 10), fill=(170, 70, 255, 255))
    d.line([(7, 0), (7, 3)], fill=(255, 200, 60, 255))
    d.point((8, 8), fill=(255, 255, 255, 255))


def heart(d):
    d.ellipse((2, 3, 8, 9), fill=(35, 10, 60, 255))
    d.ellipse((7, 3, 13, 9), fill=(35, 10, 60, 255))
    d.polygon([(2, 7), (13, 7), (7, 14)], fill=(35, 10, 60, 255))
    d.line([(5, 5), (7, 9)], fill=(255, 90, 220, 255))
    d.line([(10, 5), (8, 10)], fill=(255, 90, 220, 255))
    d.point((6, 4), fill=(120, 240, 255, 255))


def core(d):
    d.ellipse((0, 0, 15, 15), fill=(0, 0, 0, 255), outline=(255, 150, 40, 255))
    d.ellipse((2, 2, 13, 13), outline=(200, 60, 20, 255))
    d.ellipse((4, 4, 11, 11), fill=(0, 0, 0, 255))


def crack(color):
    def paint(d):
        d.polygon([(8, 1), (10, 5), (9, 8), (11, 10), (8, 15), (7, 10), (6, 7), (8, 5)],
                  fill=(10, 0, 20, 255), outline=color)
    return paint


def giant(d):
    d.polygon([(8, 0), (11, 4), (9, 7), (12, 10), (8, 15), (6, 11), (4, 7), (7, 4)],
              fill=(10, 0, 20, 255), outline=(100, 230, 255, 255))
    for p in ((3, 3), (13, 5), (12, 13), (3, 12)):
        d.point(p, fill=(170, 90, 255, 255))


def sickness(d):
    d.ellipse((2, 2, 15, 15), outline=(170, 80, 255, 255))
    d.ellipse((5, 5, 12, 12), outline=(100, 230, 255, 255))
    for y in (5, 9, 13):
        d.line([(3, y), (14, y)], fill=(255, 90, 220, 160))
    d.point((8, 8), fill=(255, 255, 255, 255))


rift_textures()
black_hole_textures()
skin("visitor_0.png", patch)
skin("visitor_1.png", static)
skin("visitor_2.png", echo)
skin("visitor_3.png", sketch)
skin("rift_colossus.png", colossus)
hat_overlay()
draw_item("reality_shard.png", shard)
draw_item("stability_charm.png", charm)
draw_item("rift_heart.png", heart)
draw_item("black_hole_core.png", core)
draw_item("small_rift_seed.png", crack((180, 90, 255, 255)))
draw_item("giant_rift_seed.png", giant)
draw_item("rift_sickness.png", sickness, 18)
print("done")
