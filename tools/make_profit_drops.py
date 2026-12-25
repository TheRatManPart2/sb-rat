#!/usr/bin/env python3
"""Writes src/main/resources/assets/sbrat/data/profit_drops.json: which items the profit tracker counts for what.

The lists come from SkyHanni's public repo data (MIT, see THIRD_PARTY_NOTICES.md). They use NEU's item IDs; SB-Rat
looks items up by their price ID, so books, runes and damage values are rewritten here. Run it to refresh the lists.
"""
import json
import pathlib
import re
import urllib.request

SKYHANNI = "https://raw.githubusercontent.com/hannibal002/SkyHanni-REPO/main/constants/"
NEU = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/"
OUT = pathlib.Path(__file__).parent.parent / "src/main/resources/assets/sbrat/data/profit_drops.json"
SLAYERS = {"Revenant Horror": "zombie", "Tarantula Broodfather": "spider", "Sven Packmaster": "wolf",
           "Voidgloom Seraph": "enderman", "Inferno Demonlord": "blaze", "Riftstalker Bloodfiend": "vampire"}
# NEU's name for a book -> the bazaar's
RENAMED = {"LOOTING_NEW": "LOOTING"}


def get(url):
    with urllib.request.urlopen(url, timeout=30) as r:
        return json.load(r)


PETS = set(get(NEU + "petnums.json"))


def price_id(neu):
    """The ID SkyblockItems.priceId gives the item, or None for coins and shards (those are read from chat)."""
    if neu == "SKYBLOCK_COIN" or neu.startswith("ATTRIBUTE_SHARD"):
        return None
    if ";" in neu:
        name, level = neu.split(";")
        if name.endswith("_RUNE"):
            return f"RUNE_{name[:-5]}_{level}"
        if name in PETS:
            return neu
        return f"ENCHANTMENT_{RENAMED.get(name, name)}_{level}"
    return re.sub(r"-(\d+)$", r":\1", neu)


def ids(items):
    return sorted({i for i in map(price_id, items) if i})


slayers = get(SKYHANNI + "SlayerProfitTrackerItems.json")["slayers"]
fishing = get(SKYHANNI + "FishingProfitItems.json")["categories"]
trophies = get(SKYHANNI + "TrophyFish.json")["trophy_fish"]
data = {
    "slayer": {SLAYERS[boss]: ids(items) for boss, items in slayers.items()},
    "fishing": ids(i for items in fishing.values() for i in items),
    "diana": ids(get(SKYHANNI + "DianaDrops.json")["diana_drops"]),
    # Magma Fish you get for filleting each trophy fish: bronze, silver, gold, diamond
    "fillets": {name: [t["fillet"][tier] for tier in ("bronze", "silver", "gold", "diamond")] for name, t in sorted(trophies.items())},
}
OUT.write_text(json.dumps(data, indent=1) + "\n")
print({k: len(v) for k, v in data.items()})
