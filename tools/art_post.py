"""Обробка згенерованих ілюстрацій: прибрати фон, обрізати, зібрати сітки для відбору.

Запуск (venv з rembg на D:):  D:\\Tools\\rembg-venv\\Scripts\\python tools/art_post.py [cut|sheets|all]
  cut    — art_gen/<key>_<n>.png → art_cut/<key>_<n>.png (прозорий фон, квадрат 512, обрізано по предмету)
  sheets — art_sheets/<категорія>.png: по рядку на продукт, 3 варіанти з номерами 0/1/2
Готові файли пропускає.
"""
import os, sys
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GEN, CUT, SHEETS = (os.path.join(ROOT, d) for d in ("art_gen", "art_cut", "art_sheets"))
os.environ.setdefault("U2NET_HOME", r"D:\Tools\u2net")
SIZE = 512


def cut():
    from rembg import new_session, remove
    sess = new_session("isnet-general-use")
    os.makedirs(CUT, exist_ok=True)
    files = sorted(f for f in os.listdir(GEN) if f.endswith(".png"))
    for i, f in enumerate(files):
        out = os.path.join(CUT, f)
        if os.path.exists(out):
            continue
        im = remove(Image.open(os.path.join(GEN, f)).convert("RGB"), session=sess)
        a = im.getchannel("A").point(lambda v: 255 if v > 24 else 0)
        box = a.getbbox() or (0, 0, im.width, im.height)
        im = im.crop(box)
        side = int(max(im.size) * 1.08)
        sq = Image.new("RGBA", (side, side), (0, 0, 0, 0))
        sq.paste(im, ((side - im.width) // 2, (side - im.height) // 2))
        sq.resize((SIZE, SIZE), Image.LANCZOS).save(out)
        if i % 20 == 0:
            print("cut", i, "/", len(files), flush=True)


def categories():
    cats = {}
    for line in open(os.path.join(ROOT, "tools", "builtin.txt"), encoding="utf-8"):
        if line.strip() and not line.startswith("#"):
            f = line.split("|")
            cats.setdefault(f[1], []).append((f[0], f[5]))
    return cats


def sheets():
    os.makedirs(SHEETS, exist_ok=True)
    try:
        font = ImageFont.truetype("C:/Windows/Fonts/segoeui.ttf", 26)
        big = ImageFont.truetype("C:/Windows/Fonts/segoeuib.ttf", 40)
    except OSError:
        font = big = ImageFont.load_default()
    cell, label_w = 300, 260
    for cat, items in categories().items():
        rows = [(k, uk) for k, uk in items if os.path.exists(os.path.join(CUT, f"{k}_0.png"))]
        if not rows:
            continue
        W = label_w + cell * 3
        sheet = Image.new("RGB", (W, cell * len(rows)), (253, 248, 238))
        d = ImageDraw.Draw(sheet)
        for r, (k, uk) in enumerate(rows):
            y = r * cell
            if r % 2:
                d.rectangle([0, y, W, y + cell], fill=(246, 239, 226))
            d.text((16, y + cell // 2 - 30), uk, font=font, fill=(60, 50, 40))
            d.text((16, y + cell // 2 + 4), k, font=font, fill=(150, 140, 120))
            for n in range(3):
                p = os.path.join(CUT, f"{k}_{n}.png")
                if not os.path.exists(p):
                    continue
                im = Image.open(p).resize((cell - 20, cell - 20), Image.LANCZOS)
                x = label_w + n * cell + 10
                sheet.paste(im, (x, y + 10), im)
                d.text((x + 4, y + 6), str(n), font=big, fill=(30, 140, 110))
        sheet.save(os.path.join(SHEETS, f"{cat}.png"))
        print("sheet", cat, len(rows), flush=True)


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "all"
    if mode in ("cut", "all"):
        cut()
    if mode in ("sheets", "all"):
        sheets()
