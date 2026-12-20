"""Крок 2: будує app/src/main/assets/catalog.db (готова база Room, лише для читання).
Джерела: tools/builtin.txt (вбудована база) + raw/off_pl.tsv (Open Food Facts, ODbL; див. off_extract.py).
Схема таблиці береться з експорту Room (app/schemas/...CatalogDb/<версія>.json), тож завжди збігається з кодом.
Запуск: python -I tools/build_catalog.py
"""
import csv
import json
import os
import re
import sqlite3
import sys
import unicodedata

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
VERSION = 5
SCHEMA = os.path.join(ROOT, "app", "schemas", "com.blacklaunch.calories.data.CatalogDb", f"{VERSION}.json")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "catalog.db")
BUILTIN = os.path.join(ROOT, "tools", "builtin.txt")
OFF = os.path.join(ROOT, "raw", "off_pl.tsv")

COLS = ["id", "source", "code", "key", "namePl", "nameEn", "nameUk", "brand", "category", "kcal", "protein", "fat",
        "satFat", "carbs", "sugar", "salt", "unit", "unitGrams", "packageGrams", "nutriscore", "nova", "tags",
        "health", "emoji", "search", "sort"]


def normalize(s):
    """Те саме, що Repo.normalize у Kotlin: нижній регістр, без діакритики, ł → l."""
    s = unicodedata.normalize("NFD", (s or "").lower().strip())
    s = "".join(ch for ch in s if unicodedata.category(ch) != "Mn")
    return s.replace("ł", "l").replace("ё", "е")


def num(v):
    try:
        x = float(str(v).replace(",", "."))
        return x if x == x and abs(x) < 1e7 else None
    except (TypeError, ValueError):
        return None


def create(db):
    schema = json.load(open(SCHEMA, encoding="utf-8"))["database"]
    for ent in schema["entities"]:
        t = ent["tableName"]
        db.execute(ent["createSql"].replace("${TABLE_NAME}", t))
        for idx in ent.get("indices", []):
            db.execute(idx["createSql"].replace("${TABLE_NAME}", t))
    db.execute("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
    db.execute("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, ?)", (schema["identityHash"],))
    db.execute(f"PRAGMA user_version = {VERSION}")


ALIASES = os.path.join(ROOT, "tools", "aliases.txt")


def load_aliases():
    out = {}
    for line in open(ALIASES, encoding="utf-8"):
        line = line.strip()
        if line and not line.startswith("#"):
            key, words = line.split("|", 1)
            out[key] = words.replace(",", " ")
    return out


def builtin_rows():
    rows = []
    aliases = load_aliases()
    for n, line in enumerate(open(BUILTIN, encoding="utf-8")):
        line = line.rstrip("\n")
        if not line or line.startswith("#"):
            continue
        f = line.split("|")
        if len(f) != 17:
            sys.exit(f"builtin.txt рядок {n + 1}: {len(f)} полів замість 17: {line}")
        key, cat, emoji, pl, en, uk = f[:6]
        kcal, p, fat, sf, c, sug, salt = (float(x) for x in f[6:13])
        unit, grams, tags, health = f[13], float(f[14]), f[15], f[16]
        est = 4 * p + 4 * c + 9 * fat
        if max(kcal, est) > 60 and "alcohol" not in tags and abs(kcal - est) / max(kcal, est) > 0.2:
            print(f"  ! перевір {key}: {kcal} ккал, а 4Б+4В+9Ж = {est:.0f}")
        rows.append(dict(
            source=0, code=None, key=key, namePl=pl, nameEn=en, nameUk=uk, brand=None, category=cat,
            kcal=kcal, protein=p, fat=fat, satFat=sf, carbs=c, sugar=sug, salt=salt, unit=unit, unitGrams=grams,
            packageGrams=None, nutriscore=None, nova=None, tags=tags, health=int(health) if health else None,
            emoji=emoji, search=normalize(" ".join([pl, en, uk, aliases.pop(key, "")])), sort=len(rows),
        ))
    if aliases:
        sys.exit(f"aliases.txt: немає таких ключів у builtin.txt: {', '.join(aliases)}")
    return rows


# Категорії OFF → наші; порядок важливий (сік — напій, а не фрукт; морозиво — солодке, а не молочне).
CAT_RULES = [
    ("drinks", ["en:beverages", "en:waters", "en:sodas", "en:juices", "en:alcoholic-beverages", "en:coffees", "en:teas", "en:plant-based-milks"]),
    ("sweets", ["en:sweet-snacks", "en:chocolates", "en:confectioneries", "en:biscuits-and-cakes", "en:candies",
                "en:desserts", "en:ice-creams", "en:sweet-spreads", "en:jams", "en:honeys", "en:biscuits", "en:cakes"]),
    ("snacks", ["en:salty-snacks", "en:chips", "en:crisps", "en:nuts", "en:appetizers", "en:crackers", "en:seeds"]),
    ("soup", ["en:soups"]),
    ("dish", ["en:meals", "en:prepared-meals", "en:pizzas", "en:dumplings", "en:pierogi", "en:sandwiches"]),
    ("salad", ["en:salads"]),
    ("extras", ["en:sauces", "en:condiments", "en:fats", "en:vegetable-oils", "en:butters", "en:mayonnaises", "en:ketchup"]),
    ("meat", ["en:meats", "en:fishes", "en:seafood", "en:sausages", "en:hams", "en:poultries", "en:meat-based-products"]),
    ("dairy", ["en:dairies", "en:cheeses", "en:yogurts", "en:milks", "en:eggs", "en:fermented-milk-products"]),
    ("bread", ["en:breads", "en:viennoiseries", "en:bakery-products"]),
    ("sides", ["en:pastas", "en:rices", "en:breakfast-cereals", "en:cereal-grains", "en:groats", "en:potatoes", "en:flours"]),
    ("fruit", ["en:fruits", "en:dried-fruits", "en:fruits-based-foods"]),
    ("veg", ["en:vegetables", "en:vegetables-based-foods", "en:legumes", "en:canned-vegetables", "en:pickles"]),
]


DAIRY_TAGS = ["en:yogurts", "en:milks", "en:cheeses", "en:fermented-milk-products", "en:cottage-cheeses", "en:kefirs"]

# Без категорії в OFF — за назвою (польською/українською, без діакритики). Порядок важливий.
NAME_RULES = [
    ("drinks", r"\b(sok|nektar|napoj|woda|cola|lemoniada|herbata|kawa|piwo|сік|вода|напій|чай|кава)\b"),
    ("sweets", r"(czekolad|ciastk|herbatnik|baton|wafel|wafl|cukierk|zelk|lody|praliny|шоколад|печиво|цукерк|вафл|морозиво)"),
    ("snacks", r"(chips|paluszk|krakers|orzesz|orzech|popcorn|чіпс|горіх|сухарик)"),
    ("soup", r"\b(zupa|rosol|barszcz|zurek|суп|борщ)\b"),
    ("meat", r"(kielbas|szynk|salami|parowk|kabanos|boczek|pasztet|poledwic|kurczak|indyk|wieprz|wolow|tunczyk|losos|sledz|makrel|ковбас|шинк|сосиск|курк|свинин|яловичин|риб)"),
    ("dairy", r"(jogurt|mleko|\bser\b|serek|twarog|kefir|maslank|smietan|skyr|mozzarell|йогурт|молоко|кефір|сир|сметан|творог)"),
    ("bread", r"(chleb|bulk|bagiet|tortill|хліб|булк|батон)"),
    ("sides", r"(makaron|\bryz\b|kasza|platki|musli|granola|maka\b|макарон|\bрис\b|крупа|гречк|вівсян)"),
    ("extras", r"(ketchup|majonez|musztard|sos\b|olej|oliwa|maslo\b|кетчуп|майонез|гірчиц|соус|олія)"),
    ("fruit", r"(jablk|banan|truskaw|malin|borowk|яблук|банан|полуниц)"),
    ("veg", r"(pomidor|ogor|marchew|kapust|fasol|groszek|kukurydz|помідор|огір|морква|капуст|квасол)"),
]
PL = str.maketrans("ąćęłńóśźż", "acelnoszz")


def off_category(tags, name="", sugar=None):
    # Натуральний йогурт / молоко OFF часто мітить ще й «десертом» — несолодке молочне лишаємо молочним.
    if any(k in tags for k in DAIRY_TAGS) and "en:ice-creams" not in tags and (sugar is None or sugar < 8):
        return "dairy"
    for cat, keys in CAT_RULES:
        if any(k in tags for k in keys):
            return cat
    n = name.lower().translate(PL)
    for cat, rx in NAME_RULES:
        if re.search(rx, n):
            return cat
    return "other"


def off_tags(r, cat):
    t = set()
    an = r.get("ingredients_analysis_tags", "")
    lab = r.get("labels_tags", "")
    cats = r.get("categories_tags", "")
    if "en:non-vegan" in an:
        t.add("nonvegan")
    if "en:non-vegetarian" in an:
        t.add("nonveg")
    if "en:vegan" in an or "en:vegan" in lab:
        t.add("vegan")
    if "en:gluten-free" in lab or "en:no-gluten" in lab:
        t.add("gf")
    if "en:no-lactose" in lab or "en:lactose-free" in lab:
        t.add("lf")
    if cat == "dairy" or "en:dairies" in cats:
        t.update(["dairy", "lactose"])
    if cat in ("bread",) or "en:pastas" in cats or "en:biscuits" in cats:
        t.add("gluten")
    if "en:chocolates" in cats or "chocolate" in cats:
        t.add("chocolate")
    if "en:alcoholic-beverages" in cats:
        t.add("alcohol")
    if "en:meats" in cats or "en:sausages" in cats:
        t.add("meat")
    if "en:fishes" in cats or "en:seafood" in cats:
        t.add("fish")
    if "en:tomatoes" in cats or "en:ketchup" in cats:
        t.add("tomato")
    if "en:citrus" in cats or "en:oranges" in cats or "en:lemons" in cats:
        t.add("citrus")
    return ",".join(sorted(t))


QTY = re.compile(r"([\d.,]+)\s*(kg|g|ml|cl|l)\b", re.I)


def grams_of(text):
    m = QTY.search(text or "")
    if not m:
        return None
    v = num(m.group(1))
    if v is None:
        return None
    u = m.group(2).lower()
    return v * {"kg": 1000, "g": 1, "ml": 1, "cl": 10, "l": 1000}[u]


def off_rows():
    stats = dict(total=0, no_name=0, no_kcal=0, bad=0, dup=0, ok=0)
    seen = set()
    rows = []
    csv.field_size_limit(1 << 30)
    with open(OFF, encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE, escapechar="\\"):
            stats["total"] += 1
            code = (r.get("code") or "").strip()
            name = (r.get("product_name") or r.get("generic_name") or "").strip()
            if not code or not code.isdigit() or len(code) < 8:
                stats["bad"] += 1
                continue
            if not name or len(name) < 2:
                stats["no_name"] += 1
                continue
            kcal = num(r.get("energy-kcal_100g"))
            if kcal is None and num(r.get("energy_100g")) is not None:
                kcal = num(r.get("energy_100g")) / 4.184
            if kcal is None:
                stats["no_kcal"] += 1
                continue
            p, fat, sf, c, sug, salt = (num(r.get(k)) for k in (
                "proteins_100g", "fat_100g", "saturated-fat_100g", "carbohydrates_100g", "sugars_100g", "salt_100g"))
            vals = [x for x in (p, fat, c, salt) if x is not None]
            # Биті дані: калорійність поза межами, від'ємні значення, сума > 100 г, цукор > вуглеводів.
            if not (0 <= kcal <= 900) or any(x < 0 for x in vals) or sum(vals) > 105 \
                    or (sug is not None and c is not None and sug > c + 1) or (sf is not None and fat is not None and sf > fat + 1):
                stats["bad"] += 1
                continue
            cats = r.get("categories_tags", "")
            if p is not None and fat is not None and c is not None and "en:alcoholic-beverages" not in cats:
                est = 4 * p + 4 * c + 9 * fat
                top = max(kcal, est)
                if top > 40 and abs(kcal - est) / top > 0.3:
                    stats["bad"] += 1
                    continue
            elif kcal > 0 and p is None and fat is None and c is None:
                stats["bad"] += 1
                continue
            if code in seen:
                stats["dup"] += 1
                continue
            seen.add(code)
            cat = off_category(cats, name, sug)
            pkg = num(r.get("product_quantity")) or grams_of(r.get("quantity"))
            if pkg is not None and not (1 <= pkg <= 10000):
                pkg = None
            serving = num(r.get("serving_quantity"))
            if serving is not None and not (1 <= serving <= 2000):
                serving = None
            if serving:
                unit, ug = "portion", serving
            elif pkg and pkg <= 300:
                unit, ug = "package", pkg
            else:
                unit, ug = "grams", 100.0
            ns = (r.get("nutriscore_grade") or "").strip().lower()
            nova = num(r.get("nova_group"))
            brand = (r.get("brands") or "").split(",")[0].strip() or None
            rows.append(dict(
                source=1, code=code, key=None, namePl=name[:120], nameEn=None, nameUk=None, brand=brand, category=cat,
                kcal=round(kcal, 1), protein=p, fat=fat, satFat=sf, carbs=c, sugar=sug, salt=salt, unit=unit,
                unitGrams=ug, packageGrams=pkg, nutriscore=ns if ns in ("a", "b", "c", "d", "e") else None,
                nova=int(nova) if nova in (1, 2, 3, 4) else None, tags=off_tags(r, cat), health=None, emoji=None,
                search=normalize(name + " " + (brand or "")), sort=0,
            ))
            stats["ok"] += 1
    return rows, stats


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    if os.path.exists(OUT):
        os.remove(OUT)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    db = sqlite3.connect(OUT)
    create(db)
    b = builtin_rows()
    o, st = off_rows() if os.path.exists(OFF) else ([], {})
    # Стабільні id: записи щоденника посилаються на «c:<id>», тож id не мають зсуватися,
    # коли в builtin.txt додають рядки в середину. Реєстр builtin_ids.txt: рядок N = id N, нові ключі — в кінець.
    ids_path = os.path.join(ROOT, "tools", "builtin_ids.txt")
    reg = [k.strip() for k in open(ids_path, encoding="utf-8")] if os.path.exists(ids_path) else []
    reg = [k for k in reg if k]
    for r in b:
        if r["key"] not in reg:
            reg.append(r["key"])
    with open(ids_path, "w", encoding="utf-8") as f:
        f.write("\n".join(reg) + "\n")
    pos = {k: i + 1 for i, k in enumerate(reg)}
    for r in b:
        r["id"] = pos[r["key"]]
    for i, r in enumerate(o):
        r["id"] = 100000 + i
    q = f"INSERT INTO food ({','.join(COLS)}) VALUES ({','.join('?' * len(COLS))})"
    db.executemany(q, [[r[c] for c in COLS] for r in b + o])
    db.commit()
    db.execute("VACUUM")
    db.close()
    cats = {}
    for r in o:
        cats[r["category"]] = cats.get(r["category"], 0) + 1
    print(f"builtin={len(b)} off={len(o)} stats={st}")
    print("OFF за категоріями:", dict(sorted(cats.items(), key=lambda x: -x[1])))
    print(f"розмір: {os.path.getsize(OUT) / 1e6:.1f} МБ")


if __name__ == "__main__":
    main()
