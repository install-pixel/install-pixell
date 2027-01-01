"""Що змінилось у вигляді від випущеної версії (RULES.md, П6).

  python tools/compare_screens.py          порівняти app/build/screens з останньою випущеною (.released/<версія>)
  python tools/compare_screens.py --keep   після випуску: запам'ятати нинішні знімки як випущені

Перед цим: ./gradlew testDebugUnitTest -Pscreens. Змінилось лише те, що міняли навмисно, — добре; решта — новий баг.
Аркуш «було | стало | де саме» — app/build/compare/. Потрібен Pillow.
"""
import re, shutil, sys, time
from pathlib import Path
from PIL import Image, ImageChops

sys.stdout.reconfigure(encoding="utf-8")
root = Path(__file__).resolve().parent.parent
now, kept, out = root / "app/build/screens", root / ".released", root / "app/build/compare"
version = re.search(r'versionName = "(.*?)"', (root / "app/build.gradle.kts").read_text(encoding="utf-8")).group(1)
# Тут щоразу новий випадковий QR-ключ: різниця нічого не каже, дивитись очима.
RANDOM = re.compile(r"^w147.*_wait\.png$")
SMALL = 0.15  # % — зазвичай це годинник у підписі коду («01.01.27, 12:34»); показуємо одним рядком, але не ховаємо
fresh = time.time() - 3600  # знімки зі старих прогонів лежать у тій самій теці — їх не рахуємо


def shots(base, only_fresh=False):
    return {p.relative_to(base).as_posix(): p for p in base.rglob("*.png") if not only_fresh or p.stat().st_mtime > fresh}


new = shots(now, True)
if not new:
    sys.exit("Свіжих знімків немає: спершу ./gradlew testDebugUnitTest -Pscreens")

if "--keep" in sys.argv:
    shutil.rmtree(kept, ignore_errors=True)
    for name, p in new.items():
        (kept / version / name).parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(p, kept / version / name)
    sys.exit(f"Запам'ятала {len(new)} знімків версії {version}")

last = next((d for d in sorted(kept.glob("*")) if d.is_dir()), None)
if last is None:
    sys.exit("Немає з чим порівняти: після випуску запусти з --keep")
old = shots(last)
shutil.rmtree(out, ignore_errors=True)
out.mkdir(parents=True)
changed = []
for name in sorted(new.keys() & old.keys()):
    if RANDOM.match(name):
        continue
    a, b = Image.open(old[name]).convert("RGB"), Image.open(new[name]).convert("RGB")
    if a.size != b.size:
        changed.append((100.0, name, f"розмір {a.size} → {b.size}"))
        box = None
    else:
        # Дрібне тремтіння відтінку не рахуємо.
        diff = ImageChops.difference(a, b).convert("L").point(lambda v: 255 if v > 24 else 0)
        box = diff.getbbox()
        if box is None:
            continue
        changed.append((100 * diff.histogram()[255] / (a.width * a.height), name, f"місце {box}"))
    sheet = Image.new("RGB", (a.width + b.width + (a.width if box else 0) + 40, max(a.height, b.height)), "red")
    sheet.paste(a, (0, 0))
    sheet.paste(b, (a.width + 20, 0))
    if box:
        sheet.paste(diff.convert("RGB"), (a.width + b.width + 40, 0))
    sheet.thumbnail((1800, 1400))
    sheet.save(out / name.replace("/", "_"))

print(f"{last.name} → {version}: порівняно {len(new.keys() & old.keys())}, змінилось {sum(c[0] >= SMALL for c in changed)}")
for part, name, where in sorted(changed, reverse=True):
    if part >= SMALL:
        print(f"  {part:6.2f} %  {name}  {where}")
small = [name for part, name, _ in changed if part < SMALL]
if small:
    print(f"Дрібне, схоже на годинник ({len(small)}): {', '.join(small)}")
for title, names in (("Нові", new.keys() - old.keys()), ("Зникли", old.keys() - new.keys())):
    if names:
        print(f"{title}: {', '.join(sorted(names))}")
