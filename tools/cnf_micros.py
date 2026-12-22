#!/usr/bin/env python3
"""
Adds vitamins and minerals to app/src/main/assets/cnf_foods.csv from Health Canada's
Canadian Nutrient File (CSV download), as the optional 9th column the app reads
("fibre=2.4;vitC=53.2", per 100 g, keys as in Micronutrients.kt).

    python tools/cnf_micros.py [CNF zip or folder] [--dry-run]
    python tools/cnf_micros.py --overrides-only     (no download: only the corrections below)

With no argument it downloads the CNF CSV zip from canada.ca. Foods are matched by their
exact English description. Values known to be wrong are then corrected from
tools/cnf_micro_overrides.csv (a blank value removes it, so the app says "No info"). Calories, macros and servings in the file are not changed.
Contains information licensed under the Open Government Licence - Canada.
"""
import csv, io, os, re, sys, urllib.request, zipfile

# Canadian Nutrient File 2026 (open.canada.ca), the release cnf_foods.csv was built from. The 2015
# layout (canada.ca cnf-fcen-csv.zip) is still read when passed as the argument.
CNF_ZIP = "https://open.canada.ca/data/dataset/1b6139bd-ed7e-4043-bc28-ff00e10f3109/resource/019f2a90-e3a9-489d-b6e1-f74f4ba1d006/download/cnf_fcen_all-files-data_2026.zip"
ASSET = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "cnf_foods.csv")

# key -> (unit the app uses, patterns tried in order against the CNF nutrient name).
WANTED = {
    "fibre":     ("g",  [r"^FIBRE, TOTAL DIETARY"]),
    "sugars":    ("g",  [r"^SUGARS, TOTAL"]),
    "satfat":    ("g",  [r"^FATTY ACIDS, SATURATED, TOTAL"]),
    "sodium":    ("mg", [r"^SODIUM"]),
    "potassium": ("mg", [r"^POTASSIUM"]),
    "calcium":   ("mg", [r"^CALCIUM"]),
    "iron":      ("mg", [r"^IRON"]),
    "magnesium": ("mg", [r"^MAGNESIUM"]),
    "zinc":      ("mg", [r"^ZINC"]),
    "vitA":      ("µg", [r"RETINOL ACTIVITY EQUIVALENTS", r"^VITAMIN A, RAE"]),
    "vitC":      ("mg", [r"^VITAMIN C"]),
    "vitD":      ("µg", [r"^VITAMIN D \(D2 ?\+ ?D3\)", r"^VITAMIN D \(INTERNATIONAL UNITS\)"]),
    "vitE":      ("mg", [r"ALPHA-TOCOPHEROL"]),
    "vitK":      ("µg", [r"^VITAMIN K \(PHYLLOQUINONE\)", r"^VITAMIN K"]),
    "vitB6":     ("mg", [r"^VITAMIN B-?6"]),
    "vitB12":    ("µg", [r"^VITAMIN B-?12$", r"^VITAMIN B-?12\b"]),
    "folate":    ("µg", [r"DIETARY FOLATE EQUIVALENTS", r"^FOLATE, TOTAL"]),
}
TO_GRAMS = {"g": 1.0, "mg": 1e-3, "µg": 1e-6, "ug": 1e-6, "mcg": 1e-6}
UNIT_WORDS = {"gram": "g", "milligram": "mg", "microgram": "µg"}


def col(row, *names):
    """The first of these columns the row has (2015 and 2026 CNF name them differently)."""
    for n in names:
        if n in row:
            return row[n]
    raise KeyError(names)


def file_key(name):
    return os.path.basename(name).upper().replace("_", " ")


def open_cnf(src):
    """Returns a function name -> csv rows (dicts) for the CNF files."""
    if src is None:
        print("Downloading", CNF_ZIP)
        data = urllib.request.urlopen(CNF_ZIP, timeout=120).read()
        src = io.BytesIO(data)
    if isinstance(src, str) and os.path.isdir(src):
        files = {file_key(f): os.path.join(src, f) for f in os.listdir(src)}
        read = lambda n: open(files[n], "rb").read()
    else:
        z = zipfile.ZipFile(src)
        files = {file_key(n): n for n in z.namelist()}
        read = lambda n: z.read(files[n])

    def rows(name):
        raw = read(file_key(name))
        for enc in ("utf-8-sig", "cp1252", "latin-1"):
            try:
                text = raw.decode(enc)
                break
            except UnicodeDecodeError:
                continue
        return list(csv.DictReader(io.StringIO(text)))
    return rows


OVERRIDES = os.path.join(os.path.dirname(__file__), "cnf_micro_overrides.csv")


def override(foods):
    """Applies the corrections to rows whose 9th column is "key=value;…"."""
    with open(OVERRIDES, encoding="utf-8", newline="") as f:
        fixes = [r for r in csv.DictReader(f) if r["food"]]
    by_name = {cols[0]: cols for cols in foods}
    for r in fixes:
        cols = by_name.get(r["food"])
        if cols is None or len(cols) < 9:
            sys.exit(f"Override for a food that isn't in the file: {r['food']}")
        m = dict(p.split("=") for p in cols[8].split(";") if p)
        m.pop(r["key"], None)
        if r["value"].strip():
            m[r["key"]] = f"{float(r['value']):g}"
        cols[8] = ";".join(f"{k}={v}" for k, v in sorted(m.items()))
    print(f"{len(fixes)} corrections applied")


def write(foods):
    with open(ASSET, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        for cols in foods:
            w.writerow(cols if len(cols) > 8 and cols[8] else cols[:8])
    print("Wrote", os.path.normpath(ASSET))


def main():
    if "--overrides-only" in sys.argv:
        with open(ASSET, encoding="utf-8", newline="") as f:
            foods = list(csv.reader(f))
        override(foods)
        return write(foods)
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    dry = "--dry-run" in sys.argv
    rows = open_cnf(args[0] if args else None)

    names = rows("NUTRIENT NAME.csv")
    nid_to_key = {}
    for key, (_, pats) in WANTED.items():
        for pat in pats:
            hit = next((n for n in names if re.search(pat, col(n, "NutrientName", "Nutrient_Name_EN").strip().upper())), None)
            if hit:
                hname = col(hit, "NutrientName", "Nutrient_Name_EN").strip()
                unit = col(hit, "NutrientUnit", "Nutrient_Unit").strip().replace("Âµ", "µ").lower().replace("μ", "µ")
                unit = UNIT_WORDS.get(unit, unit)
                if unit not in TO_GRAMS:
                    print(f"  {key}: skipped {hname} (unit {unit})")
                    continue
                nid_to_key[col(hit, "NutrientID", "Nutrient_Code").strip()] = (key, unit)
                print(f"  {key:10} <- {hname} [{unit}]")
                break
        else:
            print(f"  {key:10} <- NOT FOUND")

    food_by_name = {col(r, "FoodDescription", "Food_Description_EN").strip(): col(r, "FoodID", "Food_Code").strip()
                    for r in rows("FOOD NAME.csv")}
    micros = {}
    for r in rows("NUTRIENT AMOUNT.csv"):
        k = nid_to_key.get(col(r, "NutrientID", "Nutrient_Code").strip())
        if not k:
            continue
        try:
            v = float(col(r, "NutrientValue", "Nutrient_Amount"))
        except ValueError:
            continue
        key, unit = k
        app_unit = WANTED[key][0]
        micros.setdefault(col(r, "FoodID", "Food_Code").strip(), {})[key] = v * TO_GRAMS[unit] / TO_GRAMS[app_unit]

    out, matched = [], 0
    with open(ASSET, encoding="utf-8", newline="") as f:
        for cols in csv.reader(f):
            while len(cols) < 8:
                cols.append("")
            cols = cols[:8]
            m = micros.get(food_by_name.get(cols[0], ""), {})
            if m:
                matched += 1
            cols.append(";".join(f"{k}={float(f'{v:.4g}'):g}" for k, v in sorted(m.items()) if v >= 0))
            out.append(cols)
    print(f"{matched} of {len(out)} foods got vitamins and minerals")
    if matched < len(out) * 0.8:
        sys.exit("Fewer than 80% matched: names may have changed. Nothing written.")
    override(out)
    if not dry:
        write(out)


if __name__ == "__main__":
    main()
