# SB-Rat feature roadmap

Sources: the published feature lists of **SkyHanni** (~900 features), **Skyblocker** (~300),
**SkyOcean** (~100), **SkyCofl / Coflnet** (an in-game front-end for sky.coflnet.com) and **Autotip**.
Features are written from scratch; no code is copied from those mods.

Scope: **Hypixel SkyBlock only.** Hypixel minigames (Bed Wars, SkyWars, Duels, ...) are out of scope.

Status: ✅ done · 🔜 planned (needs more work or testing on Hypixel) · ⛔ won't do (see the bottom)

## Core

| Feature | From | Status |
|---|---|---|
| Hypixel / SkyBlock / area detection (scoreboard + tab list) | all | ✅ |
| Compact custom settings screen (categories, search, toggle pills, sliders, list editors, reset), Mod Menu button; classic YACL screen kept | Skyblocker, SkyOcean | ✅ |
| Custom scoreboard (movable, K/M/B/T money, hides vanilla) | SkyHanni, Skyblocker | ✅ |
| Chat channel buttons (All/Party/Guild/Co-op/Officer) + colored channel tags | SkyHanni | ✅ |
| Ability cooldown HUD (items + pickaxe) with ready alert | SkyHanni, Skyblocker | ✅ |
| Auction details (median, volume, 2nd-lowest BIN, resale after tax) and bazaar details (spread, flip, volume) | Coflnet, SkyHanni | ✅ |
| HUD editor: drag every overlay, scroll to resize each one (`/sbrat hud`) | SkyHanni, Skyblocker | ✅ |
| Item data from Hypixel's public items API (names, NPC prices, rarity) | all | ✅ |
| Prices: bazaar (Hypixel API) + lowest BIN (Coflnet public API) | Coflnet, Skyblocker | ✅ |
| Waypoints (per island, drawn through walls) | Skyblocker, SkyHanni | ✅ |
| Hypixel Mod API location packets | Skyblocker | 🔜 |

## Profile viewer (`/pv [player]`)

Needs your own Hypixel API key (see the README). A public release would need a backend server instead.

| Feature | From | Status |
|---|---|---|
| Overview: SkyBlock level, skill average, catacombs, purse, bank, magical power, fairy souls, join date, armor + equipment | Skyblocker, NEU | ✅ |
| Estimated net worth (items, sacks, pets at base prices) | Skyblocker | ✅ |
| Skills with progress bars (incl. runecrafting, social) | Skyblocker | ✅ |
| Dungeons: catacombs, class levels, selected class, secrets, floor/master completions | Skyblocker | ✅ |
| Slayers: levels, XP, kills per tier | Skyblocker | ✅ |
| Inventory, ender chest, backpacks, wardrobe, accessory bag, personal vault: real items with hover tooltips | Skyblocker | ✅ |
| Pets with levels (incl. Golden Dragon past 100), rarity colours, active pet | Skyblocker | ✅ |
| Profile switcher, SkyCrypt link | Skyblocker | ✅ |
| Collections, museum, minions, HOTM / HOTF trees, Rift, Crimson Isle reputation | Skyblocker | 🔜 |
| 3D player model, pet icons | NEU, Skyblocker | 🔜 |
| Accurate net worth (stars, recombs, enchants, gemstones) | Skyblocker | 🔜 |
| Backend server so the viewer works in a public release | Skyblocker, NEU | ✅ (Cloudflare Worker in `backend/`) |

## Safety

| Feature | From | Status |
|---|---|---|
| Scam warnings: flag chat links + "free coins / claim reward" bait | new | ✅ |
| Backend keeps the one Hypixel key server-side; mod ships no key | — | ✅ |
| Networking limited to public endpoints + your backend (`data/Http.java`) | — | ✅ |
| Update checker: chat notice + link when a newer release is on GitHub (never auto-downloads) | new | ✅ |
| Item protection: confirm before dropping/selling valuable items | Skyblocker | 🔜 |
| Low-ball auction warning when listing below lowest BIN | SkyHanni | 🔜 |

## Chat

| Feature | From | Status |
|---|---|---|
| Chat filter with toggleable categories (lobby joins, Watchdog, warping, welcome, ability cooldown, blocks in the way, ability damage, kill combo, teleport pads, Sky Mall, sacks, empty lines, friend/guild join, autopet) | SkyHanni, Skyblocker | ✅ |
| Your own filter regexes | SkyHanni | ✅ |
| Custom chat rules: regex → hide / title / sound / replace | Skyblocker | ✅ |
| Hide SkyBlock level brackets in player chat | SkyHanni | ✅ |
| Rare drop title + sound | Skyblocker | ✅ |
| Server restart warning title | SkyHanni | ✅ |
| Marked players: star in chat + box in the world | SkyHanni | ✅ |
| Coordinates in chat → temporary waypoint | Skyblocker, SkyHanni | ✅ |
| `/rboop` boops the last person who messaged you | SkyOcean | ✅ |
| Command shortcuts / aliases (`/f7`, `/m7`, `/pt`, ...) | Skyblocker, SkyHanni | ✅ |
| Ctrl+click a chat message to copy it (+ `/sbrat copy`) | SkyHanni | ✅ |
| Profile icons (Ironman/Bingo/Stranded) in chat | SkyHanni, SkyOcean | 🔜 |
| Chat peek, copy chat line, clean player chat format | SkyHanni | 🔜 |
| Sack change value, compact potion messages | SkyHanni, Skyblocker | 🔜 |
| Translator | SkyHanni | ⛔ sends chat to a third party |

## Items, tooltips and inventories

| Feature | From | Status |
|---|---|---|
| Bazaar buy/sell in tooltips (+ stack total) | Skyblocker, Coflnet | ✅ |
| Lowest BIN in tooltips | Coflnet, Skyblocker | ✅ |
| NPC sell price in tooltips | Skyblocker | ✅ |
| SkyBlock ID in tooltips (off by default) | Skyblocker | ✅ |
| Auction House: % above/below lowest BIN on each listing | SkyHanni, Coflnet | ✅ |
| Chest / backpack / sack value overlay | SkyHanni, Skyblocker, SkyOcean | ✅ |
| Slot text: pet level, minion tier, enchanted book level, dungeon stars, skill/collection level | Skyblocker, SkyHanni, SkyOcean | ✅ |
| Rarity border on items (off by default) | Skyblocker | ✅ |
| Item ability cooldowns on hotbar items | SkyHanni | ✅ |
| Ctrl+F inventory search (dims non-matching items) | Skyblocker, SkyOcean | ✅ |
| Wiki lookup hotkey on hovered item (F4) + `/wiki <term>` | Skyblocker, SkyHanni | ✅ |
| Backpack / ender chest preview, storage overlay | Skyblocker, SkyOcean | 🔜 |
| Item protection, hotbar slot lock | Skyblocker | 🔜 |
| Estimated item value (stars, recombs, enchants...) | SkyHanni, Skyblocker, SkyOcean | 🔜 |
| Item customisation (rename, dye, trims, skins) | Skyblocker, SkyOcean | 🔜 |
| Recipe viewer / craft helper | Skyblocker, SkyOcean | 🔜 |
| Experiment solvers (Chronomatron, Ultrasequencer, Superpairs) | Skyblocker, SkyHanni | 🔜 |
| Anvil / reforge / power stone helpers | SkyHanni, Skyblocker | 🔜 |

## HUD

| Feature | From | Status |
|---|---|---|
| Status box: area, purse, bits, server | SkyHanni | ✅ |
| Health / mana / defense bars from the action bar (option to hide them from it) | Skyblocker | ✅ |
| Skill XP tracker (last skill, progress, XP/hour) | SkyHanni | ✅ |
| Current pet display | SkyHanni | ✅ |
| Mayor & minister display | SkyHanni, SkyOcean | ✅ |
| Real-time clock | SkyHanni | ✅ |
| Yaw / pitch display | Skyblocker, SkyHanni | ✅ |
| Custom text box | SkyHanni | ✅ |
| Tab-list widgets on screen (Commissions, Powders, Pet, Garden, ...) | Skyblocker | ✅ |
| Fishing bobber timer + bite alert | Skyblocker, SkyOcean, SkyHanni | ✅ |
| Fire sale notifications | SkyHanni | ✅ |
| Fancy tab HUD (fully custom), TPS display | Skyblocker, SkyHanni | 🔜 |

## Commands

| Feature | From | Status |
|---|---|---|
| `/sbrat calc <expr>` (supports k/m/b) | SkyHanni, SkyOcean | ✅ |
| `/sbrat sendcoords [party]` | SkyHanni, SkyOcean | ✅ |
| `/sbrat price <item>`: bazaar, lowest BIN, NPC | Coflnet | ✅ |
| `/sbrat bzflips`: best bazaar order-flip margins right now | Coflnet | ✅ |
| `/sbrat mayor` | SkyHanni | ✅ |
| `/sbrat waypoint add/remove/clear/list` | Skyblocker | ✅ |
| `/sbrat mark <player>` | SkyHanni | ✅ |

## Autotip

| Feature | From | Status |
|---|---|---|
| `/tip all` every 15 minutes, hide replies | Autotip | ✅ |
| Tipping other Autotip users via autotip.pro | Autotip | ⛔ needs your Minecraft session to log in to their server |

## Area-specific (big; next waves)

| Area | Examples | Status |
|---|---|---|
| Dungeons | puzzle solvers, map, secret waypoints, score, Croesus profit, spirit leap overlay, terminal highlights, starred mob glow | 🔜 |
| Slayers | boss HUD, spawn alerts, kill timer, RNG meter, blaze attunement, Voidgloom beacons | 🔜 |
| Mining | ✅ commission tracker + done alert, commission-area / Emissary / Glacite gemstone waypoints, pickaxe ability cooldown · 🔜 HOTM helpers, fossil solver, metal detector, mineshaft corpses, powder tracker | ✅ / 🔜 |
| Garden / farming | visitor helper, pests, crop milestones, farming HUD (crops/min, coins/h), contests, composter | 🔜 |
| Fishing | trophy fish tracker, sea creature tracker/alerts, hotspots, lava replacement | 🔜 |
| Rift, Kuudra, Crimson Isle, Foraging/Galatea, Hunting | waypoints, highlighters, timers, trackers | 🔜 |
| Events | Diana burrow guesser, Hoppity/Chocolate Factory, Jerry, Carnival, Spooky | 🔜 |
| Trackers | slayer/Diana/pest/ghost/powder profit trackers | 🔜 |
| Fun & cosmetics | animal players, gambling animations, transparent armor, mob icons | 🔜 |

## ⛔ Won't do

- **Coflnet's flip feed and auto-buying.** The live flip feed runs on Coflnet's servers through an account link, and auto-buying or macro flipping breaks Hypixel's rules. SB-Rat uses only Coflnet's public price data.
- **Anything that plays the game for you**: auto-clicking, macros, solvers that click for you, auto-terminals. Solvers here only highlight the answer.
- **Anything that reads or sends your session/access token, Microsoft account, or Discord token**, including logging in to third-party servers with your Minecraft session.
- **Sending your chat or data to third parties** (translator, crystal waypoint sharing server).
