# Genera tutte le icone di MugenX dal logo (branding/mugenx-logo.png, 500x500 con il riquadro
# arrotondato tra x 70..430): icona adattiva Android (simbolo + monocromatica), splash, banner TV,
# icone desktop (png, ico, icns) e icona della finestra. Richiede Pillow.
#   python3 branding/make_icons.py
# Le coordinate del ritaglio valgono per questo logo: con un logo diverso vanno riviste.
import os, sys
from PIL import Image, ImageDraw, ImageFilter
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC, OUT = os.path.join(ROOT, "branding/mugenx-logo.png"), os.path.join(ROOT, "build/branding")
os.makedirs(OUT, exist_ok=True)
BG = (23, 28, 33)  # sfondo scuro del logo (#171C21)
im = Image.open(SRC).convert("RGBA")
full = im.crop((66, 64, 434, 433))
full = full.resize((512, 512), Image.LANCZOS)
full.save(f"{OUT}/full512.png")
clip = Image.new("L", im.size, 0)
ImageDraw.Draw(clip).rounded_rectangle((70 + 13, 68 + 13, 430 - 13, 429 - 13), radius=48, fill=255)
masked = im.copy()
masked.putalpha(Image.composite(im.getchannel("A"), Image.new("L", im.size, 0), clip))
inner = masked.crop((82, 80, 418, 417))
mark = Image.new("RGBA", inner.size)
src, dst = inner.load(), mark.load()
for y in range(inner.height):
    for x in range(inner.width):
        r, g, b, a = src[x, y]
        t = (r - b - 25) / 85.0
        t = 0 if t < 0 else 1 if t > 1 else t
        dst[x, y] = (r, g, b, int(255 * t * a / 255))
mark = mark.crop(mark.getchannel("A").point(lambda v: 255 if v > 24 else 0).getbbox())
mark.save(f"{OUT}/mark.png")
print("mark", mark.size)

from PIL import ImageFont
P = ROOT
RES = f"{P}/androidApp/src/main/res"
DENS = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}

def place(canvas_px, box_px, img, bg=None):
    c = Image.new("RGBA", (canvas_px, canvas_px), bg or (0, 0, 0, 0))
    m = img.copy(); m.thumbnail((box_px, box_px), Image.LANCZOS)
    c.alpha_composite(m, ((canvas_px - m.width) // 2, (canvas_px - m.height) // 2))
    return c

white = Image.new("RGBA", mark.size, (255, 255, 255, 255)); white.putalpha(mark.getchannel("A"))
for d, k in DENS.items():
    os.makedirs(f"{RES}/drawable-{d}", exist_ok=True)
    side = round(108 * k)
    place(side, round(50 * k), mark).save(f"{RES}/drawable-{d}/ic_launcher_foreground.png")
    place(side, round(50 * k), white).save(f"{RES}/drawable-{d}/ic_launcher_monochrome.png")
    place(side, round(48 * k), mark).save(f"{RES}/drawable-{d}/ic_splash.png")

W, H = 640, 360
banner = Image.new("RGBA", (W, H), BG + (255,))
m = mark.copy(); m.thumbnail((210, 210), Image.LANCZOS)
font = ImageFont.truetype("/usr/share/fonts/TTF/Roboto-Bold.ttf", 92)
text = "MugenX"
tw = ImageDraw.Draw(banner).textbbox((0, 0), text, font=font)
tw_w, tw_h = tw[2] - tw[0], tw[3] - tw[1]
gap = 28
x0 = (W - (m.width + gap + tw_w)) // 2
banner.alpha_composite(m, (x0, (H - m.height) // 2))
ImageDraw.Draw(banner).text((x0 + m.width + gap, (H - tw_h) // 2 - tw[1]), text, font=font, fill=(185, 143, 28, 255))
banner.save(f"{RES}/drawable-xhdpi/tv_banner.png")

full.save(f"{P}/desktopApp/icons/icon.png")
full.resize((256, 256), Image.LANCZOS).save(f"{P}/desktopApp/src/main/resources/app_icon.png")
full.save(f"{P}/desktopApp/icons/icon.ico", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
mac = Image.new("RGBA", (1024, 1024)); mac.alpha_composite(full.resize((824, 824), Image.LANCZOS), (100, 100))
mac.save(f"{P}/desktopApp/icons/icon.icns")
print("fatto")
