<div align="center">

<img src="docs/icon.png" width="96" alt="SB-Rat icon">

# SB-Rat

*Be a rat, NOT a ratter.*

**Hypixel SkyBlock quality-of-life for Fabric, Minecraft 26.2 and 26.3**

[![Latest release](https://img.shields.io/github/v/release/TheRatManPart2/sb-rat?label=download&color=8c6cff)](https://github.com/TheRatManPart2/sb-rat/releases/latest)
[![GitHub downloads](https://img.shields.io/github/downloads/TheRatManPart2/sb-rat/total?label=GitHub%20downloads&color=4fd1c5)](https://github.com/TheRatManPart2/sb-rat/releases)
![Active users: 15,000+](https://img.shields.io/badge/active%20users-15%2C000%2B-4fd1c5)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
![Minecraft 26.2 | 26.3](https://img.shields.io/badge/Minecraft-26.2%20%7C%2026.3-brightgreen)
![Fabric](https://img.shields.io/badge/loader-Fabric-c29d61)
[![Discord](https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fdiscord.com%2Fapi%2Fv10%2Finvites%2FPCD9daTxdC%3Fwith_counts%3Dtrue&query=%24.approximate_member_count&label=Discord&suffix=%20members&color=5865F2&logo=discord&logoColor=white)](https://discord.gg/PCD9daTxdC)

[**⬇ Download**](https://github.com/TheRatManPart2/sb-rat/releases/latest) · [**💬 Discord**](https://discord.gg/PCD9daTxdC) · [**🌐 Website**](https://theratmanpart2.github.io/sb-rat/) · [**📝 Changelog**](CHANGELOG.md) · [**🐞 Report a bug**](https://github.com/TheRatManPart2/sb-rat/issues)

Made by **TheRatManPart2** 🐀

</div>

One client-side mod for prices, a movable HUD, waypoints, maps, a party panel, solvers, slayer, mining, fishing,
farming and foraging helpers, a profile viewer and scam warnings. Inspired by SkyHanni, Skyblocker, SkyOcean,
Coflnet and Autotip, but every line of code is our own.

> **Not affiliated with Hypixel.** SB-Rat never touches your account, session token or anything private.
> It only downloads public data ([full list](#network-use)).

<table>
<tr>
<td><a href="docs/ui/hud.jpg"><img src="docs/ui/hud.jpg" alt="HUD boxes: a quest, commissions, powder, cooldowns, scoreboard and calendar"></a></td>
<td><a href="docs/ui/settings.jpg"><img src="docs/ui/settings.jpg" alt="Settings with a search box, pages on the left and the price options open"></a></td>
</tr>
<tr>
<td><a href="docs/ui/fishing.jpg"><img src="docs/ui/fishing.jpg" alt="Fishing with a red ! over the bobber, and boxes for profit, catches and the bobber timer"></a></td>
<td><a href="docs/ui/dungeon-timers.jpg"><img src="docs/ui/dungeon-timers.jpg" alt="Dungeon run timers against your best run, with score and a Fire Freeze countdown"></a></td>
</tr>
<tr>
<td><a href="docs/ui/chest-profit.jpg"><img src="docs/ui/chest-profit.jpg" alt="Croesus chests ranked by profit, the best one marked green"></a></td>
<td><a href="docs/ui/chat-tooltips.jpg"><img src="docs/ui/chat-tooltips.jpg" alt="Hovering a drop in chat shows the item and its prices"></a></td>
</tr>
<tr>
<td><a href="docs/ui/crafting.jpg"><img src="docs/ui/crafting.jpg" alt="Crafting menu showing a recipe, its cost and whether buying is cheaper"></a></td>
<td><a href="docs/ui/storage.jpg"><img src="docs/ui/storage.jpg" alt="Every ender chest page and backpack on one screen, with the total value and the most valuable items"></a></td>
</tr>
<tr>
<td><a href="docs/ui/party.jpg"><img src="docs/ui/party.jpg" alt="Party panel with members and warp, kick and invite buttons"></a></td>
<td><a href="docs/ui/profile.jpg"><img src="docs/ui/profile.jpg" alt="Profile viewer with skill levels"></a></td>
</tr>
</table>

*Real SB-Rat screens with sample data.*

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer for Minecraft **26.2** or **26.3**.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for that version in your `mods` folder.
3. [Download the latest SB-Rat jar](https://github.com/TheRatManPart2/sb-rat/releases/latest) and drop it in
   `mods` too. One jar works on both 26.2 and 26.3.
4. Join SkyBlock. Press **R** (or type `/sbr`) for settings, **P** for the party panel, and `/sbr hud` to move
   things around.

That's it. SB-Rat keeps itself and its libraries up to date from then on ([how that stays safe](#safety)).

Stuck, got an idea, or found a bug? Ask on [Discord](https://discord.gg/PCD9daTxdC) or
[open an issue](https://github.com/TheRatManPart2/sb-rat/issues). For a bug, press **Tools › Bug report** first and paste
what it copies.

## Features

Solvers and helpers only show you things. You still do all the clicking.

**Prices & items**
- Bazaar, lowest BIN and NPC prices in tooltips, what George pays for your pets, plus the total value of chests, backpacks, vaults and sacks.
- Estimated item value that counts enchants, recombs, books, gemstones, stars and scrolls. Hold **Shift** for what
  each one adds, missing enchants, craft cost, and auction or bazaar details (median, sales per day, flip profit).
- Search and calculator bar on every inventory (try `1.5m*64`).
- Cooldown timers, slot numbers (pet level, minion tier, stars), a clock and star on Elizabeth's upgrades, rarity borders, scrollable tooltips, and **F4** to
  look an item up on the wiki.
- Hover the item name in a RARE DROP! message to see the item.
- Etherwarp and teleport previews show where you'd land.

**Inventory & storage**
- Every backpack and ender chest page is remembered, even after a restart. Hover a page in /storage to peek, or
  search them all at once in Tools › Storage.
- **Crafting menu (O):** any recipe, how much to make, and the cheapest way to craft it from scratch.
- Craft flips, price alerts, and an upgrade advisor for the cheapest Accessory Power.
- Helpers for missing accessories, museum donations and anvil combos.
- **Item lock (L)** stops an item from being dropped, sold, salvaged or traded by accident.
- Number keys put on sets in the wardrobe and loadout menus and summon pets in the pets menu, one click per press.
- **Inventory buttons** around every inventory, one click for any command. Drag them where you want, and give each its
  own icon, color, width and text.
- Shift-drag to move lots of items at once, and Builder's Wand placement preview.
- **Item customisation (K):** rename an item, make it look like any other Minecraft or SkyBlock item (also when you wear
  it), dye it, trim it or change its glint. Only you can see it.

**HUD & look**
- A custom scoreboard, health and mana bars, skill tracker, pet, calendar, mayor, clock and more. Move, resize or
  hide anything with `/sbr hud`.
- **Smart presets:** the HUD switches by itself in dungeons, Kuudra, farming, fishing, slayer, mining and more.
- Share your layout and theme with a friend as a code (`/sbr setup copy`).
- 12 themes, your own highlight colors, a font picker and a compact tab list.

**Chat & party**
- Channel buttons, spam filters that really hide stuff, your own chat rules, and stacked repeats (x2, x3…).
- Ctrl+click copies a message, Alt+click parties the player in it.
- **Party panel (P)** with everyone's skin, online status and dungeon class, plus transfer, kick, warp and invite buttons.
- `!w` for party members, `!pt` for the players you pick, and shortcuts like `/f7`, `/m7`, `/t5` and `/pd`.
- Item autofill and short names for `/bz` and `/ahs` (`aotv`, `hpb`, `gs`…).

**Waypoints & maps**
- Coordinates from chat become waypoints, however people write them. Keep one with a click in chat.
- Your own waypoints: name, color, hide, share with your party, copy and paste whole lists, optional beacon beams.
- Fairy soul finder, quest guides (`/sbr quest`: the Dean, the Lapis Miner, the Lazy Miner and more) with a waypoint to each NPC you need, `/sbr npc <name>` for any NPC, and Ender Node ESP in The End.

**Dungeons**
- Secret waypoints for every room, the dungeon map on your HUD, starred mob outlines and door highlights.
- A solver for every puzzle and every F7 terminal.
- Live score estimate with S / S+ alerts, Livid finder, blood room alerts, and an F7 / M7 role helper.
- Run timers: every part of the run next to your best on that floor, plus a Fire Freeze countdown for F3 / M3.
- Run recap: time, score, secrets, deaths and chest profit in one box when the run is over.
- Chest profit in Croesus, dungeons and Kuudra: every chest ranked after tax and cost, the best one marked, with what's in it.
- **Salvage All** (off by default) fills the salvage menu with dungeon junk. It never presses salvage for you, but
  one press makes several clicks, so use it at your own risk.

**Mining**
- Powder tracker, commission tracker, Crystal Hollows mini-map and treasure chest timers.
- Goblin ESP, titanium glow, Pickobulus preview and a bedrock warning near the Crystal Hollows edge.
- Solvers for the metal detector, wishing compass and Fossil Excavator, plus Puzzler and Fetchur.

**Solvers**
- Experimentation table (Chronomatron, Ultrasequencer, Superpairs) and the 9f™ Network Relay fairy puzzle.

**Slayer, fishing, farming, foraging, hunting**
- **Slayer:** quest HUD, kill times, XP per hour, coins left to your next slayer level, boss and miniboss alerts, boss outline and mechanics.
- **RNG meter:** how many more slayer bosses or dungeon runs until the drop you picked is guaranteed.
- **Fishing:** a ? over your bobber when a fish is coming and a ! when to reel in (water and lava), rare sea creature alerts, double hook, catch messages, tooltips when you hover a catch in chat, a tracker, bait warnings, and alerts for a full inventory, a bad cast, no bite, or getting hit or moved.
- **Garden:** blocks per second, crops per minute, milestone ETA, pest alerts, a visitors HUD with each request's cost, copper and profit (rare rewards flagged), and Jacob's contest crop timers.
- **Profit tracker:** your drops and coins per hour from slayer, fishing, Diana and pests.
- **Trapper:** one key to accept the quest, a waypoint to the animal, and no blindness fog.
- **Foraging and hunting:** Moonglade Beacon, Forest and Desert Temple helpers, trees per hour, creature glow, shard prices and a lasso alert.

**Islands & events**
- **Crimson Isle & Kuudra:** supply, drop-off and build spots, a Kuudra phase HUD, miniboss timers, faction quests, a reputation tracker and every Dojo test.
- **Carnival:** Zombie Shootout, Catch a Fish, and a Fruit Digging solver.
- **Diana:** burrow waypoints, a next-burrow guess and an Inquisitor alert.
- **Jerry's Workshop:** sea creature popups, frozen treasure, and a finder for all 20 White Gifts.

**Everything else**
- Zoom (**V**), hidden Hyperion particles, auto tip, reminders (`/sbr remind 10m check minions`), Forge and composter alerts, a SkyBlock calendar with extra events right
  inside Hypixel's /calendar, a profile viewer (`/pv`), Century Cake timers, and Catharsis built in so SkyBlock
  texture packs just work.

The full checklist is in [ROADMAP.md](ROADMAP.md).

## Commands

Every `/sbr` command also works as `/sbrat`. Most screens are also on the Tools page at the top of `/sbr`.

| Command | What it does |
|---|---|
| `/sbr` | Tools and settings |
| `/sbr hud` | Move, resize or hide HUD boxes |
| `/sbr setup copy` · `paste` · `undo` | Share your HUD layout and theme as a code, use a friend's, or go back |
| `/sbr party` | Party panel (or press **P**) |
| `/sbr price <item>` | Bazaar, lowest BIN and NPC price |
| `/sbr crafting [item]` | Crafting menu (or press **O**) |
| `/sbr remind <time> <message>` | Reminder: `10m`, `1h30m`, `at 18:30`, `every 20m`. `/sbr remind list` to manage them |
| `/sbr ready` | What's in the Forge, and how long your composter lasts |
| `/sbr storage` · `/sbr waypoints` · `/sbr customise` | Storage · your waypoints · item customisation |
| `/sbr waypoints add [name]` | Save a waypoint where you're standing |
| `/sbr calendar` · `/sbr mayor` | Upcoming events · current mayor and minister |
| `/sbr museum` · `/sbr accessories` | Cheapest museum donations · cheapest missing accessories |
| `/sbr craftflips` · `/sbr upgrades` | Items that sell for more than their parts · cheapest Accessory Power and skill levels |
| `/sbr alert <item> below\|above <price>` | A ping when an item gets to a price (no item: the one you hold) |
| `/sbr hunting` · `/sbr flips [count]` | Hunting guide · best bazaar flips right now |
| `/sbr minions [tier]` · `/sbr minions mine` | Best minions by coins/hour · what your own minions make |
| `/sbr calc <sum>` | Quick math with k / m / b, like `1.5m*64 - 20k` |
| `/sbr sendcoords [party]` | Post your coordinates |
| `/sbr quest` · `/sbr npc <name>` | Step-by-step quest guides · a waypoint to any NPC |
| `/sbr souls` | Fairy souls found on this island |
| `/sbr scamcheck <player>` | Check a player before trading |
| `/sbr profit` | What slayer, fishing, Diana and pests made you, item by item |
| `/sbr rng` | Bosses and runs left until your RNG meter drops are guaranteed |
| `/sbr reset <tracker>` | Reset `slayer`, `fishing`, `trophy`, `diana`, `profit`, `powder`, `shards`, `foraging` or `all` |
| `/sbr update` · `/sbr refresh` | Check for an update · re-download prices and item data |
| `/sbr settings <words>` | Find a setting |
| `/sbr bugreport` | Copy a bug report to paste on Discord or GitHub (nothing private in it) |
| `/sbr reload` · `/sbr debug` | Reload settings · show what SB-Rat reads |
| `/pv [player]` | Profile viewer |
| `/bz <item>` · `/ahs <item>` | Bazaar or auction search, with Tab autofill |
| `/w <place>` | Short for `/warp` (`/w <player> <message>` still whispers) |
| `/wiki <term>` | Search the Hypixel SkyBlock Wiki |

**Keys** (change them in Options › Controls › SB-Rat): **R** settings, **P** party panel, **O** crafting menu, **K** customise the hovered or held item,
**V** zoom, **Z** peek at chat, **L** lock item, **Y** accept the trapper's quest, **F4** wiki lookup.

## Hypixel's rules

Hypixel doesn't approve any mod. [Its rules](https://support.hypixel.net/hc/en-us/articles/6472550754962/) say you use
mods at your own risk, and ban any that give a significant advantage. SB-Rat never plays for you, but some helpers
show things you couldn't normally see, like mobs outlined through walls, and several of those are on by default.
Nobody but Hypixel can say which ones are fine.

Want less risk? Turn on **Settings › Misc › Safety › Play it safe**. It switches off every mob, boss, pest and ore
outline that shows through walls, plus the no-blindness option, and puts them back if you turn it off again.
Waypoints, puzzle solvers and minigame helpers stay on, so turn those off yourself if you want to go further.

## Safety

- **Your account stays yours.** SB-Rat never reads or sends your Minecraft session, access token or Discord.
- **Auto-updates are checked hard.** A new version is only installed if it's at least 12 hours old, comes from
  this repo's GitHub releases, matches its SHA-256, and was provably built by this repo's release workflow. It
  swaps in after you close the game. If it fails to start three times, SB-Rat rolls back on its own, or you can
  use Tools › Undo last update. Fabric API and the bundled libraries update the same careful way from Modrinth.
  You can turn both off in Settings › Misc › Updates.
- **Scam warnings** for known scammers and ratters from the SkyblockZ list, when they chat, invite or trade with
  you. They only warn, nothing gets blocked.
- **Rat protection.** Each time the game starts, SB-Rat checks your other mods for what account-stealing mods do.
  If one matches, the game won't start and you're told which file to delete. It all happens on your PC. It
  catches the common rats, not every possible one, so only download mods from places you trust. The patterns are
  in [`data/rat-signatures.json`](data/rat-signatures.json).
- **Check a download yourself:** compare it with `SHA256SUMS.txt` on the release, or run
  `gh attestation verify <jar> --repo TheRatManPart2/sb-rat`.

Your virus or rat checker flagged SB-Rat? [SECURITY.md](SECURITY.md#security-scanners) explains why. Found a real
security problem? Please report it privately, as [SECURITY.md](SECURITY.md) explains.

## Network use

SB-Rat only downloads public data. Most of it waits until you're on SkyBlock. The rat-protection patterns are fetched
when you join any world, and the crafting menu loads its item list and recipes wherever you open it.

| Where | What | How often |
|---|---|---|
| `api.hypixel.net` | Bazaar prices, items, mayor, fire sales | every 5 min to daily |
| `sky.coflnet.com` | Lowest BIN prices, and auction details for an item you hover | every 5 min / on hover (cached) |
| `raw.githubusercontent.com/NotEnoughUpdates/...` | Recipes, level tables, fairy souls, museum, shard and RNG meter lists | daily or when needed |
| `raw.githubusercontent.com/SkyblockerMod/Skyblocker/...` | Dungeon room data for secret waypoints (each file SHA-256 checked) | once per room shape |
| `raw.githubusercontent.com/skyblockz/pricecheckbot/...` | Known scammer and ratter list for scam warnings | every 6 hours |
| `api.mojang.com` | Player name to UUID for `/pv` and scam warnings | when you use `/pv`, or when someone who isn't in your lobby chats, invites or trades with you |
| Mojang's player and skin servers | Skins of party members who aren't in your lobby, through the game's own skin loader | when you open the party panel |
| SB-Rat's profile backend (Cloudflare Worker) | SkyBlock profiles for `/pv` | when you use `/pv` (cached) |
| `api.github.com` / `github.com` (this repo) | Update check and update download | on join, then every 3 hours |
| `raw.githubusercontent.com/TheRatManPart2/sb-rat/...` | Rat-protection patterns | daily |
| `api.modrinth.com` / `cdn.modrinth.com` | Library update check and download | once per session |

SB-Rat also runs Hypixel's `/locraw` once per server (the reply is hidden) to know which island you're on.
Downloads are cached in `config/sbrat/cache/`, and every request except party skins lives in `data/Http.java`.

## Building

You need Java 25. Run `./gradlew build` and the jar lands in `build/libs/`. Everything else (setup, self-test,
releases, ground rules) is in [DEVELOPMENT.md](DEVELOPMENT.md).

## License

MIT © 2026 TheRatManPart2. Bundled mods keep their own licenses ([THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).
