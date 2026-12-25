#!/usr/bin/env python3
"""Turns collected food data into the food packs the app downloads.

    python3 tools/packs/build_pack.py <folder with haryana_foods.csv and haryana_names.csv>
    python3 tools/packs/build_pack.py IN <folder with in_foods.csv and in_names.csv>

The second takes the Notion tables' own columns (plate-data-format.md) and leaves out rows on HOLD,
ingredients, and foods that break a rule, naming each one.

Writes packs/india/.../{foods,names}.csv and packs/manifest.json. Stops, writing nothing, when
the data breaks a rule. The version goes up by itself when the files changed.
Phones read packs/ from the branch they get updates from, so a push is all it takes to send new data.
"""
import csv, hashlib, io, json, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
PACKS = {
    "IN-HR": dict(id="IN-HR", name="Haryana", country="IN", minApp=86, dir="india/haryana", src="haryana"),
    "IN": dict(id="IN", name="India", country="IN", minApp=88, dir="india/all", src="in"),
}
# The same milk as bhains_ka_doodh, with older numbers.
LEFT_OUT = {"bhains_doodh"}
# Notion's nutrient columns and the app's names for them.
MICROS = {"fibre_g": "fibre", "sugars_g": "sugars", "satfat_g": "satfat", "sodium_mg": "sodium", "potassium_mg": "potassium",
          "calcium_mg": "calcium", "iron_mg": "iron", "magnesium_mg": "magnesium", "zinc_mg": "zinc", "vitA_ug": "vitA",
          "vitC_mg": "vitC", "vitD_ug": "vitD", "vitE_mg": "vitE", "vitK_ug": "vitK", "vitB6_mg": "vitB6",
          "vitB12_ug": "vitB12", "folate_ug": "folate"}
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


def number(text):
    """Notion's 21.1677 as the app needs it: four figures are plenty."""
    return "" if text in ("", None) else f"{float(text):.4g}" if abs(float(text)) < 1000 else f"{float(text):.0f}"


def plain(name):
    return re.sub(r"[^a-z0-9\u0900-\u097f]", "", name.lower())


def from_notion(foods, names):
    """The app's columns from Notion's. Left out: HOLD, ingredients, and any food without a main name."""
    # Everyone in India gets the state foods too (jeera chawal is only there); the country's own row wins.
    order = ["IN", "common", "IN-HR"]
    foods = sorted((f for f in foods if f["pack"] in order and f["kind"] in ("food", "addon")), key=lambda f: order.index(f["pack"]))
    seen_ids = set()
    foods = [f for f in foods if f["id"] not in LEFT_OUT and not (f["id"] in seen_ids or seen_ids.add(f["id"]))]
    by = {}
    for n in names:
        by.setdefault((n["pack"], n["id"]), []).append(n)
    out, out_names = [], []
    for f in foods:
        mine = by.get((f["pack"], f["id"]), [])
        main = next((n["name"] for n in mine if n["main"].lower() == "yes"), "")
        if not main:
            print(f"left out {f['id']}: no main name")
            continue
        drink = f["basis"] == "100ml"
        out.append({
            "id": f["id"], "category": "Drinks" if drink else f["category"], "kind": f["kind"], "add_to": f["add_to"],
            "name": main, "hindi": next((n["name"] for n in mine if n["lang"] == "hi" and n["script"] == "Deva"), ""),
            "english": next((n["name"] for n in mine if n["lang"] == "en" and n["name"] != main), ""),
            "serving": f["serving_label"], "serving_g": number(f["serving_ml"] if drink else f["serving_g"]),
            "kcal_100g": number(f["kcal"]), "protein_100g": number(f["protein_g"]), "carbs_100g": number(f["carbs_g"]), "fat_100g": number(f["fat_g"]),
            "micros_100g": ";".join(f"{app}={number(f[c])}" for c, app in sorted(MICROS.items(), key=lambda m: m[1]) if f.get(c) not in ("", None)),
            "status": f["status"],
        })
        seen = {plain(main)}
        for n in mine:
            if n["name"] and plain(n["name"]) not in seen:
                seen.add(plain(n["name"]))
                out_names.append({"food_id": f["id"], "search_name": n["name"]})
    return out, out_names


def main(src, PACK, notion):
    foods, names = rows(src / f"{PACK['src']}_foods.csv"), rows(src / f"{PACK['src']}_names.csv")
    if notion:
        foods, names = from_notion(foods, names)
        # One bad row in a thousand doesn't stop the rest; it's named so it can be fixed in Notion.
        while bad := {b.split(":")[0]: b for b in problems(foods, names)}:
            print("\n".join(f"left out {b}" for b in bad.values()))
            before = len(foods)
            foods = [f for f in foods if f["id"] not in bad and f["name"].strip().lower() not in bad]
            names = [n for n in names if n["food_id"] in {f["id"] for f in foods}]
            if len(foods) == before:
                sys.exit("Not written: can't leave the above out")
    for f in foods:
        if not notion and f["category"] not in ("Drinks", "Add-ons"):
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
    which = sys.argv[1] if sys.argv[1] in PACKS else "IN-HR"
    main(pathlib.Path(sys.argv[-1]), PACKS[which], which == "IN")
