#!/usr/bin/env python3
"""Turns collected food data into the food packs the app downloads.

    python3 tools/packs/build_pack.py <folder with haryana_foods.csv and haryana_names.csv>
    python3 tools/packs/build_pack.py IN <folder with in_foods.csv and in_names.csv>
    python3 tools/packs/build_pack.py marks

The second takes the Notion tables' own columns (plate-data-format.md) and leaves out rows on HOLD,
ingredients, and foods that break a rule, naming each one. The third only puts tools/packs/has.csv
into the packs as they are.

Writes packs/india/.../{foods,names}.csv and packs/manifest.json. Stops, writing nothing, when
the data breaks a rule. The version goes up by itself when the files changed.
Phones read packs/ from the branch they get updates from, so a push is all it takes to send new data.
"""
import csv, hashlib, io, json, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
PACKS = {
    "IN-HR": dict(id="IN-HR", name="Haryana", country="IN", minApp=86, dir="india/haryana", src="haryana"),
    # 90 is the first build that shows the credit line; older ones keep the foods they have.
    "IN": dict(id="IN", name="India", country="IN", minApp=90, dir="india/all", src="in"),
}
# The same milk as bhains_ka_doodh, with older numbers.
LEFT_OUT = {"bhains_doodh"}
# The same dish twice (nutrition, Dec 25): the second one is kept and gets the first one's names.
SAME = {"phulka": "gehu_roti", "chawal_ki_kheer": "kheer"}
# Names that belong to another dish once the whole country's foods are there.
NOT_ITS_NAME = {"dalia_meetha": {"lapsi"}, "alsi_pinni": {"pinni"}, "mix_dal": {"panchmeldal", "pancharatnadal"}, "bajra_roti": {"bajrarotla"}}
POURED = {"glass", "glasses", "cup", "cups", "bottle"}
# Notion's nutrient columns and the app's names for them.
MICROS = {"fibre_g": "fibre", "sugars_g": "sugars", "satfat_g": "satfat", "sodium_mg": "sodium", "potassium_mg": "potassium",
          "calcium_mg": "calcium", "iron_mg": "iron", "magnesium_mg": "magnesium", "zinc_mg": "zinc", "vitA_ug": "vitA",
          "vitC_mg": "vitC", "vitD_ug": "vitD", "vitE_mg": "vitE", "vitK_ug": "vitK", "vitB6_mg": "vitB6",
          "vitB12_ug": "vitB12", "folate_ug": "folate"}
OUT = ["id", "category", "kind", "add_to", "name", "hindi", "english", "serving", "serving_g",
       "kcal_100g", "protein_100g", "carbs_100g", "fat_100g", "micros_100g", "status", "from", "has", "credit"]
# What each food contains, for "Foods I don't eat" (nutrition's diet.py, from the recipes): tags joined by |,
# "none", or blank when it can't be told, and then the app hides it from anyone with a filter on.
HAS = pathlib.Path(__file__).with_name("has.csv")
# Often made with fish or pork, though Plate's recipe isn't (nutrition, Dec 28). These win over has.csv,
# so making that file again doesn't lose them.
MAY_HAVE = {
    "eromba": "allergy_fish|no_seafood|vegetarian", "chamthong": "allergy_fish|no_seafood|vegetarian",
    "singju": "allergy_fish|allergy_peanut|no_seafood|vegetarian", "bai_mizo": "no_pork|vegetarian",
    "jadoh": "allergy_mustard|no_pork|vegetarian", "galho": "allergy_mustard|no_pork|vegetarian",
}
# Cooking destroys part of these, and the recipes add up raw ingredients. Unknown is better than too
# high, so cooked foods say "No info" until the cooking losses are worked out.
COOKING_LOSS = {"vitC", "folate"}
# Where a food's numbers come from, for the line under its amount (nutrition's wording, Dec 25). The rest are recipes.
PRODUCT_LABEL = {"doodh_toned", "doodh_full_cream", "gai_ka_doodh", "bhains_ka_doodh", "doodh_standardised", "doodh_double_toned", "doodh_skimmed", "paneer_plain", "maggi", "gur"}
HEALTH_CANADA = {"ubla_chawal", "anda_plain", "anda_ubla", "bread_slice", "brown_bread", "cheese_slice", "cheeni", "shahad", "pyaaz", "ghee", "peanut_butter",
                 "chicken_plain", "mutton_plain", "machhli_plain", "jhinga_plain", "ubli_shakarkandi"}

# Paneer's iron, zinc, vitamins and fibre are from the UK's CoFID 2021 (row 12-495), whose licence asks
# for a credit line. Every dish with paneer in its recipe carries it; the app shows it behind the @ mark.
COFID = set("""aloo_paneer cham_cham chhanar_dalna chhena_jhili chhena_poda chilli_paneer chilli_paneer_rice dahi_kebab dal_paneer
    frankie_paneer handi_paneer kadhai_paneer malai_kofta matar_paneer moong_cheela_paneer navratan_korma palak_paneer paneer_aloo_sabji
    paneer_bhurji paneer_biryani paneer_burger paneer_butter_masala paneer_chaat paneer_chawal paneer_cheela paneer_cutlet
    paneer_do_pyaza paneer_dosa paneer_fried_rice paneer_gobhi_sabji paneer_jalfrezi paneer_kebab paneer_khichdi_plate paneer_korma
    paneer_matar_sabji paneer_momos paneer_mushroom_sabji paneer_noodles paneer_pakoda paneer_palak_sabji paneer_paratha
    paneer_paratha_dahi paneer_pasta paneer_pizza paneer_plain paneer_poha paneer_roti_plate paneer_salad paneer_sandwich
    paneer_thali paneer_tikka paneer_upma_plate paneer_wrap punjabi_thali rasgulla sandesh shahi_paneer""".split())


def credit(food):
    return "cofid" if food["id"] in COFID else ""


def comes_from(food):
    """"lab" only while the calories are still the ones that were compared with the lab's."""
    checked = {r["id"]: float(r["kcal_100g_checked"]) for r in rows(pathlib.Path(__file__).with_name("lab_checked.csv"))}
    if food["id"] in checked and abs(checked[food["id"]] - float(food["kcal_100g"])) <= 1:
        return "lab"
    if food["id"] in PRODUCT_LABEL:
        return "label"
    return "health_canada" if food["category"] == "fruit" or food["id"] in HEALTH_CANADA else "recipe"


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
        # Fibre gives about half of what other carbs do, so a high-fibre food may honestly be lower.
        fibre = float(dict(m.split("=") for m in f["micros_100g"].split(";") if m).get("fibre") or 0)
        full, slack = 4 * p + 4 * c + 9 * fat, max(15, 0.15 * k)
        if not full - 2 * fibre - slack <= k <= full + slack:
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
    # "Bhel plate" beside "Bhel" is the same food twice in search.
    foods = [f for f in foods if not (f["id"].endswith("_plate") and f["id"].removesuffix("_plate") in seen_ids)]
    by = {}
    for n in names:
        by.setdefault((n["pack"], n["id"]), []).append(n)
    out, out_names = [], []
    for f in foods:
        # Raw onion is an ingredient in "common" and a food in "IN": it keeps the names from both.
        mine = by.get((f["pack"], f["id"]), []) + (by.get(("common", f["id"]), []) if f["pack"] != "common" else [])
        main = next((n["name"] for n in mine if n["main"].lower() == "yes"), "")
        if not main:
            print(f"left out {f['id']}: no main name")
            continue
        main = main[0].upper() + main[1:]
        # The number of ml it's eaten in; aamras and soup are in a bowl, by weight.
        drink = f["basis"] == "100ml" or (f["category"] == "drink" and f["serving_label"].split(" ")[-1] in POURED)
        mine = [n for n in mine if not (re.search("[A-Za-z]", n["name"]) and re.search("[\u0900-\u097f]", n["name"]))]
        out.append({
            "id": f["id"], "category": "Drinks" if drink else f["category"], "kind": f["kind"], "add_to": f["add_to"],
            "name": main, "hindi": next((n["name"] for n in mine if n["lang"] == "hi" and n["script"] == "Deva"), ""),
            "english": next((n["name"][0].upper() + n["name"][1:] for n in mine if n["lang"] == "en" and plain(n["name"]) != plain(main)), ""),
            "serving": f["serving_label"], "serving_g": number(f["serving_ml"] or f["serving_g"]),
            "kcal_100g": number(f["kcal"]), "protein_100g": number(f["protein_g"]), "carbs_100g": number(f["carbs_g"]), "fat_100g": number(f["fat_g"]),
            "micros_100g": ";".join(f"{app}={number(f[c])}" for c, app in sorted(MICROS.items(), key=lambda m: m[1]) if f.get(c) not in ("", None)),
            "status": f["status"],
        })
        seen = {plain(main)}
        for n in mine:
            if plain(n["name"]) and plain(n["name"]) not in seen:
                seen.add(plain(n["name"]))
                out_names.append({"food_id": f["id"], "search_name": n["name"]})
    return out, out_names


def add_starters(foods, names):
    """The Haryana foods made before the Notion tables (bajre ki roti, saag): everyone in India gets them."""
    folder = ROOT / "packs" / PACKS["IN-HR"]["dir"]
    ids, shown = {f["id"] for f in foods}, {plain(f["name"]) for f in foods}
    more = [f for f in rows(folder / "foods.csv") if f["id"] not in ids | LEFT_OUT and plain(f["name"]) not in shown]
    new = {f["id"] for f in more}
    # Ghee goes on the starters' rotis too.
    on = {f["id"]: f["add_to"] for f in rows(folder / "foods.csv")}
    for f in foods:
        f["add_to"] = "|".join(dict.fromkeys(filter(None, f["add_to"].split("|") + on.get(f["id"], "").split("|"))))
    return foods + more, names + [n for n in rows(folder / "names.csv") if n["food_id"] in new]


def main(src, PACK, notion):
    foods, names = rows(src / f"{PACK['src']}_foods.csv"), rows(src / f"{PACK['src']}_names.csv")
    if notion:
        source_names = names
        foods, names = add_starters(*from_notion(foods, names))
        for old, new in SAME.items():
            foods = [f for f in foods if f["id"] != old]
            # Its names from the source, since the row itself may be on HOLD by now.
            names += [{"food_id": new, "search_name": n["name"]} for n in source_names if n["id"] == old and n["name"]]
            names = [n | {"food_id": SAME.get(n["food_id"], n["food_id"])} for n in names]
        names = [n for n in names if plain(n["search_name"]) not in NOT_ITS_NAME.get(n["food_id"], ())]
        names = list({(n["food_id"], plain(n["search_name"])): n for n in reversed(names)}.values())[::-1]
        ids = {f["id"] for f in foods}
        for f in foods:
            f["add_to"] = "|".join(a for a in f["add_to"].split("|") if a in ids)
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
    for f in foods:
        f["from"] = comes_from(f)
        f["credit"] = credit(f)
    write(PACK, foods, names)


def marks(PACK):
    out = ROOT / "packs" / PACK["dir"]
    write(PACK, rows(out / "foods.csv"), rows(out / "names.csv"))


def write(PACK, foods, names):
    has = {r["id"]: r["has"] for r in rows(HAS)} | MAY_HAVE
    foods = [f | {"has": has.get(f["id"], ""), "credit": f.get("credit", "")} for f in foods]
    if unmarked := [f["id"] for f in foods if not f["has"]]:
        print("hidden from anyone with a filter on, not marked: " + ", ".join(unmarked))
    out = ROOT / "packs" / PACK["dir"]
    out.mkdir(parents=True, exist_ok=True)
    files = {"foods": text(OUT if any(f["credit"] for f in foods) else OUT[:-1], foods), "names": text(["food_id", "search_name"], names)}
    manifest = ROOT / "packs" / "manifest.json"
    old = json.loads(manifest.read_text(encoding="utf-8")) if manifest.exists() else {"format": 1, "packs": []}
    was = next((p for p in old["packs"] if p["id"] == PACK["id"]), None)
    entry = {k: PACK[k] for k in ("id", "name", "country")} | {"version": was["version"] if was else 1, "minApp": PACK["minApp"], "foodCount": len(foods)}
    for kind, data in files.items():
        (out / f"{kind}.csv").write_bytes(data)
        entry[kind] = {"path": f"{PACK['dir']}/{kind}.csv", "sha256": hashlib.sha256(data).hexdigest()}
    if was and any(was[k] != entry[k] for k in files):
        entry["version"] += 1
    old["packs"] = [entry if p["id"] == PACK["id"] else p for p in old["packs"]] + ([] if was else [entry])
    manifest.write_text(json.dumps(old, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"{PACK['id']} version {entry['version']}: {len(foods)} foods, {len(names)} names")


if __name__ == "__main__":
    if sys.argv[1] == "marks":
        for pack in PACKS.values():
            marks(pack)
        sys.exit()
    which = sys.argv[1] if sys.argv[1] in PACKS else "IN-HR"
    main(pathlib.Path(sys.argv[-1]), PACKS[which], which == "IN")
