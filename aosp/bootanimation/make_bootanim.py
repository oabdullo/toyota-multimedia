#!/usr/bin/env python3
"""Build a Toyota bootanimation.zip for AAOS.

Inputs: Wikimedia Commons renders of Toyota_EU.svg (emblem) and
Toyota_carlogo.svg (emblem + wordmark). Output: an Android bootanimation.zip
(STORED, desc.txt + part folders of PNG frames).

  part0  emblem fades + scales in            (play once, 1.5 s)
  part1  TOYOTA wordmark fades in below it   (play once, 0.7 s)
  part2  emblem "breathes" until boot ends   (loop, 2 s)

usage: make_bootanim.py <emblem.png> <carlogo.png> <out.zip>
"""
import io
import math
import sys
import zipfile

from PIL import Image, ImageFilter

W, H, FPS = 832, 520, 30          # same canvas as the stock AAOS animation
EMBLEM_W = 300
WORDMARK_W = 250
GAP = 34


def white_mask(img: Image.Image, keep) -> Image.Image:
    """Return an 'L' mask of the logo shape (255 = logo)."""
    rgba = img.convert("RGBA")
    px = rgba.load()
    mask = Image.new("L", rgba.size, 0)
    m = mask.load()
    for y in range(rgba.size[1]):
        for x in range(rgba.size[0]):
            r, g, b, a = px[x, y]
            if a and keep(r, g, b):
                m[x, y] = a
    return mask


def bbox_crop(mask: Image.Image) -> Image.Image:
    return mask.crop(mask.getbbox())


def scaled(mask: Image.Image, width: int) -> Image.Image:
    h = round(mask.size[1] * width / mask.size[0])
    return mask.resize((width, h), Image.LANCZOS)


def ease_out(t: float) -> float:
    return 1 - (1 - t) ** 3


def frame(emblem_alpha, emblem_scale, word_alpha, glow, emblem, wordmark):
    canvas = Image.new("RGB", (W, H), (0, 0, 0))
    total_h = emblem.size[1] + GAP + wordmark.size[1]
    top = (H - total_h) // 2

    # Emblem (optionally scaled about its centre), with a soft white glow.
    ew = max(1, round(emblem.size[0] * emblem_scale))
    e = emblem.resize((ew, max(1, round(emblem.size[1] * emblem_scale))), Image.LANCZOS)
    ex = (W - e.size[0]) // 2
    ey = top + (emblem.size[1] - e.size[1]) // 2
    if glow > 0:
        # Pad before blurring so the halo fades out instead of being clipped
        # into a visible rectangle at the mask's edges.
        pad = 48
        padded = Image.new("L", (e.size[0] + 2 * pad, e.size[1] + 2 * pad), 0)
        padded.paste(e, (pad, pad))
        halo = padded.filter(ImageFilter.GaussianBlur(14)).point(lambda v: int(v * glow))
        canvas.paste((255, 255, 255), (ex - pad, ey - pad), halo)
    canvas.paste((255, 255, 255), (ex, ey), e.point(lambda v: int(v * emblem_alpha)))

    # Wordmark.
    if word_alpha > 0:
        wx = (W - wordmark.size[0]) // 2
        wy = top + emblem.size[1] + GAP
        canvas.paste((255, 255, 255), (wx, wy), wordmark.point(lambda v: int(v * word_alpha)))
    return canvas


def png_bytes(img: Image.Image) -> bytes:
    buf = io.BytesIO()
    img.save(buf, "PNG", optimize=True)
    return buf.getvalue()


def main(emblem_png, carlogo_png, out_zip):
    # Emblem: dark grey shape on transparent background.
    emblem = scaled(bbox_crop(white_mask(Image.open(emblem_png), lambda r, g, b: r < 128)), EMBLEM_W)
    # Wordmark: the red letters right of the emblem in the horizontal logo.
    car = Image.open(carlogo_png).convert("RGBA")
    letters = car.crop((int(car.size[0] * 0.28), 0, car.size[0], car.size[1]))
    wordmark = scaled(bbox_crop(white_mask(letters, lambda r, g, b: r > 150 and g < 120)), WORDMARK_W)

    parts = {"part0": [], "part1": [], "part2": []}
    n0 = int(1.5 * FPS)
    for i in range(n0):
        t = ease_out((i + 1) / n0)
        parts["part0"].append(frame(t, 0.90 + 0.10 * t, 0, 0.35 * t, emblem, wordmark))
    n1 = int(0.7 * FPS)
    for i in range(n1):
        t = ease_out((i + 1) / n1)
        parts["part1"].append(frame(1, 1, t, 0.35, emblem, wordmark))
    n2 = int(2.0 * FPS)
    for i in range(n2):
        glow = 0.35 + 0.30 * (0.5 - 0.5 * math.cos(2 * math.pi * i / n2))
        parts["part2"].append(frame(1, 1, 1, glow, emblem, wordmark))

    desc = f"{W} {H} {FPS}\nc 1 0 part0\nc 1 0 part1\np 0 0 part2\n"
    with zipfile.ZipFile(out_zip, "w", zipfile.ZIP_STORED) as z:
        z.writestr("desc.txt", desc)
        for name, frames in parts.items():
            for i, img in enumerate(frames):
                z.writestr(f"{name}/{i:03d}.png", png_bytes(img))
    # Preview sheet for a quick visual check.
    sheet = Image.new("RGB", (W * 3, H))
    for k, img in enumerate([parts["part0"][n0 // 3], parts["part1"][-1], parts["part2"][n2 // 2]]):
        sheet.paste(img, (k * W, 0))
    sheet.save(out_zip.replace(".zip", "-preview.png"))
    print(desc, {k: len(v) for k, v in parts.items()})


if __name__ == "__main__":
    main(*sys.argv[1:4])
