# Third-party software bundled in SB-Rat

SB-Rat's jar contains these other mods, unmodified, as nested ("jar-in-jar") mods. Each keeps its own
license, and each nested jar carries its own license file. If you already have a newer version of one of
them installed, Fabric uses yours instead. SB-Rat's library updater may add a newer copy from Modrinth to your mods folder
(Settings › Misc › Updates).

| Component | Version | License | Source |
|---|---|---|---|
| Catharsis (Meowdding) | 1.0.0-beta.23 for 26.2, 1.0.0-beta.22 for 26.3 | MIT | https://github.com/meowdding/catharsis |
| Fabric Language Kotlin (FabricMC) | 1.14.2+kotlin.2.4.21 | Apache-2.0 | https://github.com/FabricMC/fabric-language-kotlin |

The bundled Catharsis and Fabric Language Kotlin jars are the exact files published on Modrinth; the
build checks each against Modrinth's published SHA-512 and fails if they differ.

## Catharsis — MIT License

Copyright (c) 2025 Meowdding

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and
associated documentation files (the "Software"), to deal in the Software without restriction, including
without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the
following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial
portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT
LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO
EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER
IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE
USE OR OTHER DEALINGS IN THE SOFTWARE.

## Fabric Language Kotlin — Apache License 2.0

Licensed under the Apache License, Version 2.0: https://www.apache.org/licenses/LICENSE-2.0
Distributed unmodified, as published by FabricMC.

# Fonts bundled in SB-Rat

| Font | License | Source | In the jar |
|---|---|---|---|
| Inter Medium (by Rasmus Andersson / The Inter Project Authors) | SIL Open Font License 1.1 | https://github.com/rsms/inter (file from https://github.com/google/fonts/tree/main/ofl/inter) | `assets/sbrat/font/inter.ttf`, license in `licenses/Inter-OFL.txt` |
| Nunito SemiBold (The Nunito Project Authors) | SIL Open Font License 1.1 | https://github.com/googlefonts/nunito (file from https://github.com/google/fonts/tree/main/ofl/nunito) | `assets/sbrat/font/nunito.ttf`, license in `licenses/Nunito-OFL.txt` |
| Rubik Medium (The Rubik Project Authors) | SIL Open Font License 1.1 | https://github.com/googlefonts/rubik (file from https://github.com/google/fonts/tree/main/ofl/rubik) | `assets/sbrat/font/rubik.ttf`, license in `licenses/Rubik-OFL.txt` |
| Rubik, variable, Latin (The Rubik Project Authors) | SIL Open Font License 1.1 | https://github.com/googlefonts/rubik (file from the npm package `@fontsource-variable/rubik`) | Website only: `docs/fonts/rubik.woff2`, license in `docs/fonts/Rubik-OFL.txt` |
| Open Sans Regular (The Open Sans Project Authors) | SIL Open Font License 1.1 | https://github.com/googlefonts/opensans | `assets/sbrat/font/open_sans.ttf`, license in `licenses/OpenSans-OFL.txt` |

Open Sans is included unmodified. Inter, Nunito and Rubik are the variable fonts from Google Fonts pinned to one
weight with fontTools' instancer (Inter at weight 500, Nunito 600, Rubik 500) so they read better at Minecraft's
small text size; Nunito and Rubik are also trimmed to Latin letters and punctuation. None of them use a Reserved
Font Name. Every font keeps its own license (the full text ships in the jar). The font picker only points Minecraft's default font at them.

# Third-party data

| Data | From | License | Source |
|---|---|---|---|
| Water Board lever timings (`assets/sbrat/data/watertimes.json`) | Skyblocker (SkyblockerMod) | LGPL-3.0 | https://github.com/SkyblockerMod/Skyblocker/blob/2d63e6088aa5/src/main/resources/assets/skyblocker/dungeons/watertimes.json |
| Enigma Soul positions (`assets/sbrat/data/enigma_souls.json`) | Skyblocker (SkyblockerMod) | LGPL-3.0 | https://github.com/SkyblockerMod/Skyblocker/blob/b24fce21c328/src/main/resources/assets/skyblocker/rift/enigma_soul_waypoints.json |
| Kuudra safe spots and pearl spots (`assets/sbrat/data/kuudra_*.json`) | Skyblocker (SkyblockerMod) | LGPL-3.0 | https://github.com/SkyblockerMod/Skyblocker/tree/2ba8ff9/src/main/resources/assets/skyblocker/crimson/kuudra |
| NPC positions (`assets/sbrat/data/npc_locations.json`: the name, island and x/y/z of each `*_NPC.json` entry) | NotEnoughUpdates repo (Copyright (c) 2020 Moulberry) | MIT | https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/tree/5752763bbc6b/items |
| All crafting and Forge recipes, and accessory families, rarities and power (`assets/sbrat/data/craft_recipes.json`, `accessories.json`, written by `tools/make_craft_data.py`) | NotEnoughUpdates repo (Copyright (c) 2020 Moulberry) | MIT | https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/tree/ac01500ee3e5 |
| Mirrorverse safe blocks (`assets/sbrat/data/mirrorverse_safe_blocks.json`) | Skyblocker (SkyblockerMod) | LGPL-3.0 | https://github.com/SkyblockerMod/Skyblocker/blob/e37d416/src/main/resources/assets/skyblocker/rift/mirrorverse_waypoints.json |
| Sharpshooter target positions (in `Devices.java`) | Skyblocker (SkyblockerMod) | LGPL-3.0 | https://github.com/SkyblockerMod/Skyblocker/blob/e37d416/src/main/java/de/hysky/skyblocker/skyblock/dungeon/device/TargetPractice.java |
| Forest and Desert Temple block positions and wall-to-floor directions (in `TemplePuzzles.java`), Tune Frequency slots, color order, pitches and speed timings (in `BeaconTuner.java`) | Skyblocker (SkyblockerMod) | LGPL-3.0 | https://github.com/SkyblockerMod/Skyblocker/tree/a82a6ab/src/main/java/de/hysky/skyblocker/skyblock/foraging |
| Dance Room move list (in `Mirrorverse.java`) | SkyHanni repo (hannibal002) | MIT | https://github.com/hannibal002/SkyHanni-REPO/blob/main/constants/DanceRoomInstructions.json |
| Drops per activity and Magma Fish per trophy fish (`assets/sbrat/data/profit_drops.json`, written by `tools/make_profit_drops.py`) | SkyHanni repo (hannibal002) | MIT | https://github.com/hannibal002/SkyHanni-REPO/tree/main/constants |
| Sea creature places, rarities and XP (in `CatchTooltips.java`, `Fishing.java`), and how each trophy fish is caught (in `TrophyFish.java`, reworded) | SkyHanni repo (hannibal002) | MIT | https://github.com/hannibal002/SkyHanni-REPO/tree/main/constants |
| What George pays per pet and rarity (`assets/sbrat/data/george_prices.json`) | Hypixel SkyBlock Wiki, George page (read Dec 29, 2026) | Only the numbers are used, no text | https://hypixelskyblock.minecraft.wiki/w/George |

## Skyblocker data (Water Board timings, Enigma Soul and Kuudra positions) — GNU LGPL 3.0

The Water Board lever timings, the Enigma Soul positions and the Kuudra safe / pearl spots were collected
in-game by the Skyblocker team. These files are included unmodified (only renamed into SB-Rat's folder) and stay under the GNU Lesser
General Public License v3.0: https://www.gnu.org/licenses/lgpl-3.0.html. You can replace them with your own
copies in the jar. SB-Rat's code that reads them is SB-Rat's own (MIT).

# Data downloaded at runtime (not bundled)

SB-Rat downloads these public files while you play; none of them are in the jar.

| Data | From | License | Source |
|---|---|---|---|
| Dungeon room files (each room's notable blocks and secret positions), used for secret waypoints | Skyblocker (SkyblockerMod), many derived from DungeonRoomsMod by Quantizr | Skyblocker: LGPL-3.0; DungeonRoomsMod: GPL-3.0 | https://github.com/SkyblockerMod/Skyblocker/tree/2ba8ff93cfdda05e9f0a33ac53edb36b0a874fbf/src/main/resources/assets/skyblocker/dungeons/catacombs |
| Recipes, museum sets, attribute shards, level tables, enchants, fairy souls, pets, RNG meter requirements | NotEnoughUpdates repo | MIT | https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO |
| Known scammer / ratter list (player UUIDs and reasons), used for scam warnings | SkyblockZ (pricecheckbot) | No license stated; read only, never redistributed | https://github.com/skyblockz/pricecheckbot/blob/master/scammer.json |

The jar only carries `assets/sbrat/data/dungeon_rooms.txt`: the names, sizes and SHA-256 hashes of the room
files at that one Skyblocker commit, so SB-Rat can check every download. The room files themselves are saved
in `config/sbrat/cache/dungeon-rooms/` and keep their own licenses.

The Carnival Fruit Digging helper recognises fruit heads by their Hypixel skin texture ids, listed in SkyHanni's
public repo data (https://github.com/hannibal002/SkyHanni-REPO, MIT).

The particle trail guesser (`ParticlePath.java`, used by the Egglocator, pest and burrow locators) is SB-Rat's own code, but
the method it uses to find where the trail ends — fit a cubic to the particles, then follow it out by a distance
worked out from the trail's starting pitch — was worked out by the SkyHanni team (LGPL-2.1,
https://github.com/hannibal002/SkyHanni).
