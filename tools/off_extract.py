"""Крок 1: з повного експорту Open Food Facts (CSV, ODbL) вибирає продукти Польщі (і України)
і зберігає лише потрібні колонки у проміжний TSV. Запуск:
    python -I tools/off_extract.py raw/off.csv.gz raw/off_pl.tsv
"""
import csv
import gzip
import sys

KEEP = [
    "code", "product_name", "product_name_pl", "product_name_en", "product_name_uk", "generic_name",
    "brands", "quantity", "product_quantity", "serving_size", "serving_quantity",
    "categories_tags", "main_category", "countries_tags", "labels_tags", "ingredients_analysis_tags",
    "nutriscore_grade", "nova_group",
    "energy-kcal_100g", "energy_100g", "proteins_100g", "fat_100g", "saturated-fat_100g",
    "carbohydrates_100g", "sugars_100g", "salt_100g",
]
COUNTRIES = ("en:poland", "en:ukraine")


def main(src, dst):
    csv.field_size_limit(1 << 30)
    total = kept = 0
    with gzip.open(src, "rt", encoding="utf-8", errors="replace", newline="") as f, \
            open(dst, "w", encoding="utf-8", newline="") as out:
        r = csv.reader(f, delimiter="\t", quoting=csv.QUOTE_NONE)
        head = next(r)
        idx = {name: i for i, name in enumerate(head)}
        cols = [c for c in KEEP if c in idx]
        ci = idx["countries_tags"]
        w = csv.writer(out, delimiter="\t", quoting=csv.QUOTE_NONE, escapechar="\\", lineterminator="\n")
        w.writerow(cols)
        for row in r:
            total += 1
            if len(row) <= ci:
                continue
            tags = row[ci]
            if not any(c in tags for c in COUNTRIES):
                continue
            kept += 1
            w.writerow([row[idx[c]].replace("\t", " ").replace("\\", "/") if idx[c] < len(row) else "" for c in cols])
    print(f"total={total} kept={kept} cols={cols}")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
