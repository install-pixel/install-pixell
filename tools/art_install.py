"""Вибрані ілюстрації → app/src/main/assets/food/<key>.webp (256 px).

tools/art_pick.txt: рядки «key=n» (n — номер варіанта 0/1/2) або «key=-» (без картинки, лишити емодзі).
Ключ, якого немає в списку, бере варіант 0. Запуск: python tools/art_install.py
"""
import os, sys
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CUT = os.path.join(ROOT, "art_cut")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "food")
SIZE = 256


def picks():
    p = os.path.join(ROOT, "tools", "art_pick.txt")
    res = {}
    if os.path.exists(p):
        for line in open(p, encoding="utf-8"):
            line = line.split("#")[0].strip()
            if "=" in line:
                k, v = (s.strip() for s in line.split("=", 1))
                res[k] = v
    return res


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    os.makedirs(OUT, exist_ok=True)
    pk = picks()
    keys = [l.split("|")[0] for l in open(os.path.join(ROOT, "tools", "builtin.txt"), encoding="utf-8")
            if l.strip() and not l.startswith("#")]
    done, skipped, missing, total = 0, 0, [], 0
    for k in keys:
        out = os.path.join(OUT, f"{k}.webp")
        v = pk.get(k, "0")
        if v == "-":
            if os.path.exists(out):
                os.remove(out)
            skipped += 1
            continue
        src = os.path.join(CUT, f"{k}_{v}.png")
        if not os.path.exists(src):
            missing.append(k)
            continue
        Image.open(src).resize((SIZE, SIZE), Image.LANCZOS).save(out, "WEBP", quality=85, method=6)
        total += os.path.getsize(out)
        done += 1
    print(f"вбудовано {done}, без картинки {skipped}, немає файлу {len(missing)} {missing[:10]}, {total // 1024} КБ")


if __name__ == "__main__":
    main()
