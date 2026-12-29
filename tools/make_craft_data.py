#!/usr/bin/env python3
"""Writes two data files from the NotEnoughUpdates item repo (MIT, see THIRD_PARTY_NOTICES.md):

craft_recipes.json  every crafting table and Forge recipe, so craft flips can look at all of them at once
                    (the crafting menu downloads one item at a time, which is far too slow for that)
accessories.json    every accessory: its rarity, Accessory Power, family and where it is in that family

Run it with the path of a clone of the repo:
  git clone --depth 1 https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO neu && tools/make_craft_data.py neu
"""
import collections
import json
import pathlib
import re
import sys

REPO = pathlib.Path(sys.argv[1])
OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/sbrat/data"
SLOTS = [a + b for a in "ABC" for b in "123"]


def hypixel_id(neu):
    """The repo writes damage values with a dash where Hypixel uses a colon (Recipes.hypixelId)."""
    return re.sub(r"(?<=[A-Z0-9_])-(\d+)$", r":\1", neu)


def plain(text):
    return re.sub("§.", "", text).strip()


def stack(text):
    """("ID", count) of "ID:count"; the count may be missing or a decimal."""
    name, colon, count = text.strip().rpartition(":")
    if not colon:
        return hypixel_id(text.strip()), 1
    try:
        return hypixel_id(name), max(1, int(float(count)))
    except ValueError:
        return hypixel_id(name), 1


def recipe(kind, inputs, entry, seconds=0):
    """[kind, makes, seconds, "ID*count ID*count"], or None without ingredients."""
    totals = collections.OrderedDict()
    for text in inputs:
        if isinstance(text, str) and text.strip():
            name, count = stack(text)
            totals[name] = totals.get(name, 0) + count
    if not totals:
        return None
    return [kind, max(1, int(float(entry.get("count") or 1))), int(seconds), " ".join(f"{i}*{n}" for i, n in totals.items())]


def recipes(item):
    own = hypixel_id(item["internalname"])
    kind = "V" if item.get("vanilla") else "C"  # vanilla recipes give no Carpentry XP
    found = []
    for r in [item.get("recipe") or {}] + (item.get("recipes") or []):
        if r.get("type", "crafting") == "crafting":
            if hypixel_id(r.get("overrideOutputId") or own) == own:
                found.append(recipe(kind, [r.get(s, "") for s in SLOTS], r))
        elif r["type"] == "forge" and hypixel_id(r.get("overrideOutputId") or own) == own:
            found.append(recipe("F", r.get("inputs", []), r, r.get("duration", 0)))
    out = []
    for r in found:
        if r and r not in out:
            out.append(r)
    return out


def requirement(item):
    need = plain(item.get("crafttext") or "")
    return re.sub(r"^Requires:?\s*", "", need) or item.get("slayer_req", "").replace("_", " ").title()


items = {}
for path in sorted((REPO / "items").glob("*.json")):
    item = json.loads(path.read_text(encoding="utf-8"))
    items[item["internalname"]] = item

crafts = {}
for item in items.values():
    ways = recipes(item)
    if ways:
        crafts[hypixel_id(item["internalname"])] = {"need": requirement(item), "ways": ways} if requirement(item) else {"ways": ways}

misc = json.loads((REPO / "constants/misc.json").read_text(encoding="utf-8"))
upgrades, ignored = misc["talisman_upgrades"], set(misc["ignored_talisman"])

accessories = {}
for name, item in items.items():
    lore = [plain(line) for line in item.get("lore", [])]
    last = lore[-1] if lore else ""
    if not re.search(r"\bACCESSORY$", last) or name in ignored:
        continue
    text = " ".join(lore)
    if "Rift-Transferable" not in text and re.search(r"\bRIFT\b", last):
        continue
    power = re.search(r"Accessory Power: \+(\d+)", text)
    a = {"rarity": "VERY SPECIAL" if last.startswith("VERY") else last.split()[0]}
    if power:
        a["power"] = int(power[1])
    if "Soulbound" in text:
        a["bound"] = True
    accessories[name] = a

# A family is everything linked by upgrades. An accessory's place in it is how many of the others upgrade into it
# (two that "upgrade" into each other, like the colors of one item, are level).
parent = {}


def root(i):
    while parent.setdefault(i, i) != i:
        i = parent[i]
    return i


for low, highs in upgrades.items():
    for high in highs:
        parent[root(high)] = root(low)
# only one Abicase counts at a time
cases = [i for i in accessories if i.startswith("ABICASE_")]
for i in cases:
    parent[root(i)] = root(cases[0])
families = collections.defaultdict(list)
for i in accessories:
    families[root(i)].append(i)
for members in families.values():
    if len(members) < 2:
        continue
    first = min(members, key=lambda i: (sum(i in upgrades.get(o, []) for o in members), i))
    for i in members:
        accessories[i]["family"] = first
        accessories[i]["tier"] = 0 if i in cases else sum(i in upgrades.get(o, []) and o not in upgrades.get(i, []) for o in members)


def write(name, data):
    lines = ",\n".join(f"{json.dumps(k)}: {json.dumps(v, separators=(',', ':'))}" for k, v in sorted(data.items()))
    (OUT / name).write_text("{\n" + lines + "\n}\n", encoding="utf-8")
    print(name, len(data))


write("craft_recipes.json", crafts)
write("accessories.json", {hypixel_id(i): a for i, a in accessories.items()})
