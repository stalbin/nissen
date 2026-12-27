"""Ritar appikonen (samma motiv som Androids ic_bakgrund/ic_forgrund) som PNG för App Store och Play."""
import pathlib
from PIL import Image, ImageDraw

ROT = pathlib.Path(__file__).resolve().parent.parent


def quad(p0, c, p1, n=40):
    return [((1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * c[0] + t * t * p1[0],
             (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * c[1] + t * t * p1[1]) for t in (i / n for i in range(n + 1))]


def rita(px):
    big = px * 4
    k = big / 108
    im = Image.new("RGB", (big, big), "#1F3A5F")
    d = ImageDraw.Draw(im, "RGBA")
    P = lambda pts: [(x * k, y * k) for x, y in pts]
    C = lambda x, y, r, f: d.ellipse([(x - r) * k, (y - r) * k, (x + r) * k, (y + r) * k], fill=f)
    for x, y, r in [(30, 30, 1.2), (78, 24, 1.5), (86, 44, 1), (22, 50, 1), (46, 20, 0.9)]:
        C(x, y, r, "#FFF6D5")
    d.polygon(P(quad((0, 78), (54, 68), (108, 78)) + [(108, 108), (0, 108)]), fill="#E8EEF4")
    d.ellipse([36 * k, 79 * k, 72 * k, 85 * k], fill=(0, 0, 0, 51))
    # Korta ben och stövlar under rocken
    d.rectangle([45.9 * k, 72 * k, 50.9 * k, 79.3 * k], fill="#46464E")
    d.rectangle([57.1 * k, 72 * k, 62.1 * k, 79.3 * k], fill="#46464E")
    d.ellipse([41.5 * k, 77.2 * k, 51.5 * k, 82 * k], fill="#4E3428")
    d.ellipse([56.5 * k, 77.2 * k, 66.5 * k, 82 * k], fill="#4E3428")
    d.polygon(P([(54, 50), (69.4, 75), (38.6, 75)]), fill="#6E6E76")
    C(54, 53, 8, "#F2C8AA")
    d.polygon(P(quad((44, 54), (54, 80), (64, 54))), fill="#FFFFFF")
    C(54, 56, 2.3, "#DE9682")
    d.polygon(P(quad((42, 51), (47, 26), (69, 30)) + quad((69, 30), (59, 35), (66, 51))), fill="#C81E28")
    C(70, 30, 3.5, "#FFFFFF")
    return im.resize((px, px), Image.LANCZOS)


rita(1024).save(ROT / "ios/Nissen/Assets.xcassets/AppIcon.appiconset/AppIcon.png")
rita(512).save(ROT / "ikon/nissen-512.png")
print("ikoner ritade")
