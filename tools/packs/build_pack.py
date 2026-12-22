#!/usr/bin/env python3
"""Turns the nutrition thread's checked CSVs into a food pack the app can download.

    python3 tools/packs/build_pack.py <folder with haryana_foods.csv and haryana_names.csv>

Writes packs/india/haryana/{foods,names}.csv and packs/manifest.json. Stops, writing nothing, when
the data breaks a rule. The version goes up by itself when the files changed.
Phones read packs/ from the branch they get updates from, so a push is all it takes to send new data.
"""
import csv, hashlib, io, json, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
PACK = dict(id="IN-HR", name="Haryana", country="IN", minApp=86, dir="india/haryana", src="haryana")
OUT = ["id", "category", "kind", "add_to", "name", "hindi", "english", "serving", "serving_g",
       "kcal_100g", "protein_100g", "carbs_100g", "fat_100g", "micros_100g", "status"]
# Cooking destroys part of these, and the recipes add up raw ingredients. Unknown is better than too
# high, so cooked foods say "No info" until the cooking losses are worked out.
COOKING_LOSS = {"vitC", "folate"}


def rows(path):
    with open(path, encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f))


def text(columns, data):
    out = io.StringIO()
    w = csv.DictWriter(out, columns, extrasaction="ignore", lineterminator="\n")
    w.writeheader()
    w.writerows(data)
    return out.getvalue().encode("utf-8")


def problems(foods, names):
    ids = [f["id"] for f in foods]
    for i in sorted({i for i in ids if ids.count(i) > 1}):
        yield f"{i}: id used twice"
    shown = [f["name"].strip().lower() for f in foods]
    for n in sorted({n for n in shown if shown.count(n) > 1}):
        yield f"{n}: name used twice"
    for f in foods:
        i = f["id"]
        if not re.fullmatch(r"[a-z0-9_]+", i):
            yield f"{i}: ids are a-z, 0-9 and _"
        if f["kind"] not in ("food", "addon"):
            yield f"{i}: kind {f['kind']!r}"
        if not re.match(r"\d", f["serving"]):
            yield f"{i}: serving must start with a number"
        for a in filter(None, f["add_to"].split("|")):
            if a not in ids:
                yield f"{i}: goes on {a}, which isn't in the pack"
        try:
            g, k, p, c, fat = (float(f[x]) for x in ("serving_g", "kcal_100g", "protein_100g", "carbs_100g", "fat_100g"))
        except ValueError:
            yield f"{i}: a number is missing"
            continue
        if not 0 < g <= 1000 or not 0 <= k <= 902 or p + c + fat > 101:
            yield f"{i}: impossible numbers"
        if abs(4 * p + 4 * c + 9 * fat - k) > max(15, 0.15 * k):
            yield f"{i}: {k} kcal doesn't fit its protein, carbs and fat"
    for n in names:
        if n["food_id"] not in ids:
            yield f"name {n['search_name']!r}: no food {n['food_id']}"


def main(src):
    foods, names = rows(src / f"{PACK['src']}_foods.csv"), rows(src / f"{PACK['src']}_names.csv")
    for f in foods:
        if f["category"] not in ("Drinks", "Add-ons"):
            f["micros_100g"] = ";".join(m for m in f["micros_100g"].split(";") if m.split("=")[0] not in COOKING_LOSS)
    bad = list(problems(foods, names))
    if bad:
        sys.exit("Not written:\n  " + "\n  ".join(bad))
    out = ROOT / "packs" / PACK["dir"]
    out.mkdir(parents=True, exist_ok=True)
    files = {"foods": text(OUT, foods), "names": text(["food_id", "search_name"], names)}
    manifest = ROOT / "packs" / "manifest.json"
    old = json.loads(manifest.read_text(encoding="utf-8")) if manifest.exists() else {"format": 1, "packs": []}
    was = next((p for p in old["packs"] if p["id"] == PACK["id"]), None)
    entry = {k: PACK[k] for k in ("id", "name", "country")} | {"version": was["version"] if was else 1, "minApp": PACK["minApp"], "foodCount": len(foods)}
    for kind, data in files.items():
        (out / f"{kind}.csv").write_bytes(data)
        entry[kind] = {"path": f"{PACK['dir']}/{kind}.csv", "sha256": hashlib.sha256(data).hexdigest()}
    if was and any(was[k] != entry[k] for k in files):
        entry["version"] += 1
    old["packs"] = [p for p in old["packs"] if p["id"] != PACK["id"]] + [entry]
    manifest.write_text(json.dumps(old, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"{PACK['id']} version {entry['version']}: {len(foods)} foods, {len(names)} names")


if __name__ == "__main__":
    main(pathlib.Path(sys.argv[1]))
