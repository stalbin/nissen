"""Funktionsgrafik 1024 × 500 för Google Play: samma nisse som appikonen (rita.py) på en snöig kulle i natten,
med spår i snön och appens namn. Kör: python3 ikon/funktionsbild.py → ikon/funktionsbild-sv.png och -en.png"""
import pathlib
from PIL import Image, ImageDraw, ImageFont

ROT = pathlib.Path(__file__).resolve().parent
FONT = "/usr/share/fonts/truetype/noto/NotoSans-{}.ttf"
W, H, S = 1024, 500, 2  # ritas dubbelt så stort och skalas ner för mjuka kanter
TEXT = {"sv": "Gårdens nisse på din tomt", "en": "The farm's nisse in your yard"}


def quad(p0, c, p1, n=40):
    return [((1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * c[0] + t * t * p1[0],
             (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * c[1] + t * t * p1[1]) for t in (i / n for i in range(n + 1))]


def nisse(d, ox, oy, k):
    """Nissen från appikonen, i ikonens rutnät på 108 enheter, med origo (ox, oy) och skalan k."""
    P = lambda pts: [(ox + x * k, oy + y * k) for x, y in pts]
    R = lambda x0, y0, x1, y1, f: d.rectangle([ox + x0 * k, oy + y0 * k, ox + x1 * k, oy + y1 * k], fill=f)
    E = lambda x0, y0, x1, y1, f: d.ellipse([ox + x0 * k, oy + y0 * k, ox + x1 * k, oy + y1 * k], fill=f)
    C = lambda x, y, r, f: E(x - r, y - r, x + r, y + r, f)
    E(36, 79, 72, 85, (0, 0, 0, 40))
    R(45.9, 72, 50.9, 79.3, "#46464E"); R(57.1, 72, 62.1, 79.3, "#46464E")
    E(41.5, 77.2, 51.5, 82, "#4E3428"); E(56.5, 77.2, 66.5, 82, "#4E3428")
    d.polygon(P([(54, 50), (69.4, 75), (38.6, 75)]), fill="#6E6E76")
    C(54, 53, 8, "#F2C8AA")
    d.polygon(P(quad((44, 54), (54, 80), (64, 54))), fill="#FFFFFF")
    C(54, 56, 2.3, "#DE9682")
    d.polygon(P(quad((42, 51), (47, 26), (69, 30)) + quad((69, 30), (59, 35), (66, 51))), fill="#C81E28")
    C(70, 30, 3.5, "#FFFFFF")


def bild(lang):
    w, h = W * S, H * S
    im = Image.new("RGB", (w, h), "#1F3A5F")
    d = ImageDraw.Draw(im, "RGBA")
    for x, y, r in [(90, 70, 3), (230, 150, 2), (400, 60, 2.5), (520, 190, 2), (700, 50, 3), (860, 120, 2),
                    (960, 60, 2.5), (620, 110, 1.8), (330, 230, 1.8), (980, 220, 2)]:
        d.ellipse([(x - r) * S, (y - r) * S, (x + r) * S, (y + r) * S], fill="#FFF6D5")
    # Snökullen
    d.polygon([(x * S, y * S) for x, y in quad((0, 400), (512, 330), (1024, 400))] + [(w, h), (0, h)], fill="#E8EEF4")
    # Nissens spår i snön, fram till honom
    for i in range(7):
        x, y = 30 + i * 27, 482 - i * 12 + (7 if i % 2 else 0)
        d.ellipse([(x - 6) * S, (y - 3) * S, (x + 6) * S, (y + 3) * S], fill=(140, 150, 165, 150))
    nisse(d, 50 * S, 64 * S, 4 * S)
    titel = ImageFont.truetype(FONT.format("Bold"), 104 * S)
    size = 40
    while True:  # underrubriken krymps tills den ryms
        under = ImageFont.truetype(FONT.format("Regular"), size * S)
        if d.textlength(TEXT[lang], font=under) <= 520 * S: break
        size -= 1
    d.text((470 * S, 100 * S), "Nissen", font=titel, fill="#FFFFFF")
    d.text((476 * S, 240 * S), TEXT[lang], font=under, fill="#F4C56A")
    im.resize((W, H), Image.LANCZOS).save(ROT / f"funktionsbild-{lang}.png")


for lang in TEXT:
    bild(lang)
print("funktionsbilder ritade")
