<div align="center">

<img src="docs/icon.png" width="96" alt="SB-Rat icon">

# SB-Rat

*Be a rat, NOT a ratter.*

**Hypixel SkyBlock quality-of-life for Fabric, Minecraft 26.2 and 26.3**

[![Latest release](https://img.shields.io/github/v/release/TheRatManPart2/sb-rat?label=download&color=8c6cff)](https://github.com/TheRatManPart2/sb-rat/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/TheRatManPart2/sb-rat/total?color=4fd1c5)](https://github.com/TheRatManPart2/sb-rat/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
![Minecraft 26.2 | 26.3](https://img.shields.io/badge/Minecraft-26.2%20%7C%2026.3-brightgreen)
![Fabric](https://img.shields.io/badge/loader-Fabric-c29d61)
[![Discord](https://img.shields.io/badge/Discord-join%20us-5865F2?logo=discord&logoColor=white)](https://discord.gg/PCD9daTxdC)

[**⬇ Download**](https://github.com/TheRatManPart2/sb-rat/releases/latest) · [**💬 Discord**](https://discord.gg/PCD9daTxdC) · [**🌐 Website**](https://theratmanpart2.github.io/sb-rat/) · [**📝 Changelog**](CHANGELOG.md) · [**🐞 Report a bug**](https://github.com/TheRatManPart2/sb-rat/issues)

Made by **TheRatManPart2** 🐀

</div>

Prices, maps, waypoints, a movable HUD, a party panel, solvers for experiments, dungeon puzzles and terminals,
slayer, fishing, farming and foraging helpers, a profile viewer and scam warnings, all in one client-side mod.
It's inspired by SkyHanni, Skyblocker, SkyOcean, Coflnet and Autotip, but every line of code is our own.

> **Not affiliated with Hypixel.** SB-Rat never reads or sends your account, session token, or any private
> data. See [Network use](#network-use) for exactly what it downloads.

## Quick start

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1+ for Minecraft **26.2** or **26.3**.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for that version in your `mods` folder.
3. [**Download the latest SB-Rat jar**](https://github.com/TheRatManPart2/sb-rat/releases/latest) (`sbrat-x.y.z.jar`)
   and drop it in `mods`. The same jar works on 26.2 and 26.3, so you can switch Minecraft versions without changing it.
4. Join SkyBlock and press **R** (or type `/sbr`) for settings, `/sbr hud` to arrange the HUD, or press **P**
   for the party panel.

After that, SB-Rat keeps itself, Fabric API and its bundled libraries up to date (see [Safety](#safety)).

**Questions, ideas or bugs?** Come say hi on our Discord: **[discord.gg/PCD9daTxdC](https://discord.gg/PCD9daTxdC)**, or
[open an issue](https://github.com/TheRatManPart2/sb-rat/issues).

## What's in it

**Prices & items**
- Bazaar, lowest BIN and NPC prices in tooltips; value of open chests, backpacks, vaults and sacks
  (hover an item in the list to light up its slots). A
  "Press Shift for more info" line shows when Shift has more for that item.
- **Drop tooltips:** hover the item's name in a RARE DROP! chat line to see the item itself.
- **Estimated item value** that counts what's on the item (enchants, Recombobulator, potato books, gemstones,
  master stars, scrolls). Hold **Shift** for the breakdown.
- **Auction details** (median, sales per day, 2nd-lowest BIN, resale after tax) and **bazaar details** (spread,
  flip profit after tax, volume) in those menus, or anywhere with Shift.
- **Missing enchants:** hold Shift over a weapon, tool or armor piece.
- **Search & calculator bar** above every chest and inventory (type `1.5m*64` to calculate). Every SB-Rat search box has a ✕ to clear it.
- Ability **cooldown countdowns** on the item (red → orange → yellow → green R), slot numbers (pet level,
  minion tier, book level, stars), rarity borders, scrollable tooltips, F4 wiki lookup.
- **Etherwarp target:** sneak with an etherwarp item to see where you'd land (purple) or can't (red).
- **Teleport preview:** with the Aspect of the End or Void or a Wither Impact blade, a thin line to where you'd
  teleport and that block shown see-through (purple, your color, or the item's rarity color).

**HUD & look** (move, resize, or Delete+click to hide in `/sbr hud`)
- Custom scoreboard with K / M / B / T money that stays where you put it, cooldowns,
  commissions, skill tracker, health/mana bars, pet (plus pet growth and XP), calendar & events, mayor, clock, fishing timer and more.
- **Fonts:** switch the game's font to Inter, Nunito, Rubik, Open Sans or Unifont (or keep Minecraft's).
- **Compact tab list** on SkyBlock, and HUD boxes step aside while you hold Tab.
- **Themes** with soft gradients and two-tone accents (Original, Ocean, Forest, Ember, Rose, Mono, Midnight, Aurora,
  Sunset, Sakura, Frost, Royal) and your own colors for highlights: starred mobs,
  doors, etherwarp, fairy souls, pests, your slayer boss, the placement preview.

**Chat & party**
- Channel buttons (All / Party / Guild / Co-op / Officer) and colored channel tags.
- Spam filters that actually hide messages, your own filters and chat rules, Ctrl+click to copy a message, Alt+click a message to party the player in it.
- Hypixel's separator lines and centered messages are fitted to your chat width, so they don't break onto two lines.
- Repeated messages stack into one line with (x2), (x3)…, and chat keeps 1000 messages of history (up to 5000).
- **Party Panel (P):** members with online status and dungeon class (duplicate classes flagged); transfer, promote, kick, warp, invite, leave, disband.
- Party members can type `!pt` (transfer) or `!w` (warp). Shortcuts `/f1`–`/f7`, `/m1`–`/m7`, `/t1`–`/t5`, `/pd`.
- Item autofill for `/bz` (bazaar items) and `/ahs` (any item). It only suggests items, never player names.
- **Search short names** in the Auction House / Bazaar search sign, `/ahs` and `/bz`: `aotv` searches Aspect of
  the Void, `hpb` Hot Potato Book, `gs` Giant's Sword… Add your own in the settings.

**Items & storage**
- **Storage memory:** every backpack and ender chest page you open is remembered per profile, even after a restart.
  Hover a page in /storage to peek inside, or see them all on one screen with search (Tools › Storage).
- **Craft cost** on Shift: what the ingredients cost, and whether crafting beats buying.
- **Accessory helper:** the cheapest accessories you're still missing (Tools).
- **Crafting menu (O):** search any item and see its 3×3 recipe, plan how many to make, see the cheapest way to craft
  it from scratch, and click through ingredients. O over an item in an inventory opens its recipe.
- **Museum helper:** "Not in your museum yet" on items you haven't donated, and the cheapest ones in Tools. On your
  museum's pages, hover an item for its price, museum XP and coins per XP.
- **Item customisation** (Tools): give your items a name, another item's look, an armor dye, a trim or a glint.
  Only you see it.
- **Inventory tabs:** buttons around every inventory (below, above, left or right, in three sizes); right-click
  one to change, add or reorder them.
- **Placement preview** for the Builder's Wand, Builder's Ruler and Infinidirt Wand on your island and Garden.
- **Anvil helper:** items in your inventory that combine with the one in the anvil light up.
- **Item lock (L):** a locked item can't be dropped, sold, salvaged, auctioned, put on the bazaar or traded.
- **Shift-drag:** hold Shift and the left mouse button, then drag over items to move them all into (or out of) a
  chest, backpack or ender chest page in one sweep.

**Waypoints & maps**
- Chat coordinates become a list you manage (`/sbr waypoints`): pick which chats count, keywords, hide / keep /
  delete; plus your own saved waypoints. Labels stay readable at any distance, and an optional beacon beam
  (its own color for chat and for your waypoints) shows them from far away.
- **Fairy soul finder** for the island you're on (off by default; Settings › Islands).
- **Quest helper:** your current objective from the scoreboard in a HUD box, and the NPC it sends you to gets a
  waypoint once it's in range (Settings › Misc › Quest helper).
- **Ender node ESP** in The End: Ender Nodes are boxed through walls (Settings › Islands › The End).

**Mining**
- **Powder tracker:** Mithril, Gemstone and Glacite powder per hour.
- **Titanium glow** when you have a titanium commission for the area you're in.
- **Goblin ESP:** every goblin in the Dwarven Mines and Crystal Hollows is outlined through walls (Golden and Diamond Goblins in their own colors).
- **Metal detector** helper (Mines of Divan), **wishing compass** solver and **Fossil Excavator** solver.
- Commission tracker (counts completions, `45%` or `157/350`), every Dwarven Mines area in red, the
  ones you need in green and the current event in gold, the closest Emissary in a gold box once a commission is
  done, Glacite gemstone spots.
- **Crystal Hollows mini-map** with zones, you, and the places you've found in your lobby.
- **Treasure chests** you dig up glow green with a line to them and a 60-second countdown; **bedrock warning**
  when you get close to the Crystal Hollows border.
- **Pickobulus preview:** while it's ready, the blocks it would mine where you're looking are shown in orange.

**Solvers** (they highlight and show answers; you still click everything yourself)
- **Experimentation table:** Chronomatron, Ultrasequencer (hidden numbers shown again) and Superpairs (every
  flipped card remembered, pairs highlighted).
- **Dungeon puzzles:** Three Weirdos, Trivia, Blaze, Creeper Beams, Tic Tac Toe, Ice Fill, Ice Path (silverfish),
  Boulder, Teleport Maze and Water Board. That's every dungeon puzzle.
- **Floor 7:** every terminal (order, starts with, select color, correct panes, same color, melody), plus
  Simon Says, Lights On and Arrow Align.
- **Dungeon chest profit** in Croesus and the end-of-run chests.
- **Puzzler** and **Fetchur** in the Dwarven Mines.
- **Fairy puzzle (9f™ Network Relay):** right-click each tile to hear it and SB-Rat numbers them from lowest
  pitch to highest, with bombs boxed in red.

**Dungeons**
- **Secret waypoints:** SB-Rat recognises the room you're in from its blocks and boxes every secret in it
  (chests, items, bats, wither essence, redstone keys), plus the superboom / stonk / entrance spots that lead to
  them. Each one goes away once you've found it.
- Hypixel's **dungeon map** always on your HUD, **starred mob** outlines (through walls), and **door highlights** (wither = black,
  blood = red, green when you have the key, gone once opened).
- Blood room alerts, a **Livid finder** (F5/M5) and a live **score estimate** with S / S+ alerts (and, if you
  want, "270 score" / "Blood done" in party chat).
- A **dungeon spam** filter (rare mob drops, Mort, buff pickups, ability lines) and no rare drop titles mid-run.
- **F7 / M7 role helper:** what your class does now and next with the standard (ADG) roles, with a phase timer.
- **Salvage All** (off by default): a sign in the Blacksmith's salvage menu that adds every dungeon mob drop
  (enchanted and reforged ones too), never chest loot, non-dungeon gear, or starred, locked or bought items. It
  never presses salvage. One press makes several clicks, which Hypixel may count as a macro, so it's your call.

**Slayer, fishing, farming, foraging**
- **Slayer HUD:** quest, progress, kill times, bosses/XP per hour, XP to next level. Boss spawn alerts (yours, and
  optionally your party members', with whose boss it is), miniboss alerts, your boss outlined, and boss mechanics (Voidgloom beacons, Inferno attunement, Bloodfiend).
  Slayer menu tooltips show how many kills of each tier (T1, T2, T3…) you still need for your next slayer level.
- **Fishing:** rare sea creature alerts, double hook, **"You caught 2× Raw Salmon"** after each catch, and a
  tracker HUD (catches, rare-creature timers, trophy fish, your bait), and a warning when your bait changes or runs out.
- **Garden:** blocks per second, crops per minute, crop milestone ETA, pest outlines and alerts, and visitor cost per copper.
- **Trapper (Mushroom Desert):** press Y to accept Trevor's quest (or turn on auto-accept), a waypoint to your animal's area, the
  animal glows in its rarity's color, and the blindness fog is hidden.
- **Foraging HUD:** trees felled, trees per hour, last sweep.
- **Hunting:** huntable creatures glow in their own color, a HUD with distance and shard prices, a lasso reel
  alert, a shard tracker, and a guide in Tools. In the Hunting Box and Attribute Menu: what your
  shards are worth, how many shards the next and max level need (and what they cost), or that it's Maxed.

**Crimson Isle & Kuudra**
- Supply / fuel spots, ballista build spots, safe and pearl spots, and a danger warning.
- Miniboss timers (how long ago each went down) and your faction quests on the HUD.
- **Dojo:** a helper for every test (Force, Stamina, Mastery, Discipline, Swiftness, Control, Tenacity).
- Thunder sparks boxed so you don't lose them in the lava.

**Carnival**
- Zombie Shootout zombies glow by points with a timer over each, the lit lamp is boxed, and the yellow fish glow in Catch a Fish.
- **Fruit Digging solver:** works out the odds behind every clue and boxes the best square to dig, with the
  shovel mode to use and its bomb chance.

**Diana**
- Burrow waypoints, a **next-burrow guess** from your spade's echo and the dust trail, tracker and Inquisitor alert.

**Jerry's Workshop**
- Reindrake / Yeti / Nutcracker popup, frozen treasure helper for the Glacial Cave, and a finder for the 20
  hidden White Gifts (#/20). It skips gifts players place for each other, hides each gift once you open it, and
  remembers where you found them, so next SkyBlock year it shows those spots from anywhere on the island.

**Also**
- **Zoom** on V (scroll to adjust), auto tip (every 15 minutes, lined up with booster waves), fire sale and event reminders, your own reminders (`/sbr remind 10m Check the minions`, `at 18:30`, `every 20m`) with a countdown HUD, a SkyBlock calendar with each event's start – end time (Dark Auction, Jacob's and Star Cult are added right inside Hypixel's /calendar),
  a profile viewer (`/pv`), scam warnings, and **Catharsis built in** so SkyBlock texture packs just work.
- **Century Cakes** on your island: green when you can eat one for its buff, red with the time left while it's on.

## Commands

Everything on the **Tools** page at the top of `/sbr` (storage, crafting, waypoints, the museum and accessory
lists, the hunting guide, the calendar…) also has its own command below. Every `/sbr` command also works as `/sbrat`.

| Command | What it does |
|---|---|
| `/sbr` | **Tools** (storage, recipes, waypoints, inventory tabs, item customisation, lists) and settings |
| `/sbr hud` | Move, resize or hide HUD boxes |
| **P** or `/sbr party` | Party Panel (members, classes, duplicate class warning) |
| `/sbr price <item>` | Bazaar, lowest BIN and NPC price |
| `/sbr sendcoords [party]` | Post your coordinates |
| `/sbr remind <time> <message>` | Remind you later: `10m`, `1h30m`, `at 18:30`, `every 20m`. `/sbr remind list` to see or cancel them |
| `/sbr crafting [item]` | Crafting menu, open on that item's recipe (also `/sbr recipe`, or **O**) |
| `/sbr storage` · `/sbr waypoints` · `/sbr customise` | Storage overlay · your waypoints · item customisation |
| `/sbr calendar` · `/sbr mayor` | Upcoming events with start – end times · the mayor and minister |
| `/sbr museum` · `/sbr accessories` | Cheapest museum donations · cheapest accessories you're missing |
| `/sbr hunting` · `/sbr flips [count]` | Hunting guide · best bazaar flips right now |
| `/sbr calc <sum>` | Quick math with k / m / b (`/sbr calc 1.5m*64 - 20k`) |
| `/sbr souls` | Fairy souls found on this island |
| `/sbr reset <tracker>` | Start a tracker over: `slayer`, `fishing`, `diana`, `powder`, `shards`, `foraging` or `all` |
| `/sbr update` · `/sbr refresh` | Check for an update now · download prices and item data again |
| `/sbr reload` · `/sbr debug` | Reload settings · what SB-Rat reads |
| `/pv [player]` | Profile viewer |
| `/bz <item>` · `/ahs <item>` | Bazaar / auction search with Tab autofill |
| `/pd` | Party disband |
| `/w <place>` | Same as `/warp <place>` on SkyBlock (`/w <player> <message>` still whispers) |
| `/wiki <term>` | Search the Hypixel SkyBlock Wiki (hypixelskyblock.minecraft.wiki) |

Keys (Options → Controls → SB-Rat): **R** settings, **V** zoom (hold, scroll to adjust), **Z** peek at chat (hold), **J** accept the trapper's quest, **P** party panel (instead of Minecraft's Social
Interactions), **F4** wiki lookup on the hovered item, **O** crafting menu (over an item: its recipe; takes priority over Minecraft's Friends screen); the HUD editor and price lookup can be bound too.

## Safety

- SB-Rat never reads or sends your Microsoft/Minecraft session, access token, or Discord, and it never will.
- **Safe auto-updates:** a new version is only installed if it's 12+ hours old, comes from this repository's
  GitHub releases over HTTPS, matches its SHA-256 checksum, has GitHub's build-provenance record (built by this
  repo's release workflow, not uploaded by hand), really is SB-Rat, and everything it needs (Minecraft, Fabric
  Loader, Fabric API, Java) is already installed. It's swapped in after you close the game, and you get a short
  "What's new" in chat. The old version is kept: if the new one fails to start three times in a row SB-Rat goes back
  by itself, and Tools › Undo last update does it by hand. Turn it off in Settings › Misc › Commands & updates.
- **Library updates:** Fabric API and the bundled libraries (Fabric Language Kotlin, Catharsis) are kept up to date
  for the Minecraft version you're running. A library update is only installed if Modrinth lists it for your exact
  Minecraft version, it's 12+ hours old, it comes from `cdn.modrinth.com` over HTTPS, it matches Modrinth's SHA-512,
  it really is that mod, and everything it needs (Minecraft, Fabric Loader, other mods) is there. It takes effect the
  next time you start the game. Turn it off with "Update Fabric API and libraries" in the same place.
- **Verify a download yourself:** compare the jar's SHA-256 with `SHA256SUMS.txt` on the release, or run
  `gh attestation verify <jar> --repo TheRatManPart2/sb-rat`.
- **Locked-down networking:** every request is HTTPS only and size-limited, and anything carrying an API key never
  follows a redirect. Found a security problem? See [SECURITY.md](SECURITY.md) to report it privately.
- **Scam warnings** only go off for **known** scammers and ratters (players on the SkyblockZ scammer list): a
  title and chat warning when one chats, invites you, joins your party or sends a trade or friend request, and a
  red ⚠ in front of their chat. `/sbr scamcheck <player>` checks anyone before a trade. They only warn; nothing
  gets blocked.
- **Rat protection:** every time the game starts, before other mods' start-up code runs, SB-Rat looks inside each
  mod jar for what known rats (account-stealing mods) do: reading Discord's or a browser's private storage, reading
  saved browser passwords, or sending your Minecraft session token or other launchers' saved accounts to a Discord
  webhook or Telegram bot. If one matches, Minecraft doesn't start and you're told which file to delete (turn off
  "Block rat mods" in Settings › Misc › Safety to only be warned). Once you're in game it tells you how to secure
  your account, and keeps reminding you each start until you confirm, even after the file is gone, since a rat that
  ran once may already have your login. This happens entirely on your computer: nothing is uploaded, nothing is
  deleted. It catches the common kinds of rat, not every possible one, so still only download mods from places you trust.
  What it looks for is a plain list in this repo, [`data/rat-signatures.json`](data/rat-signatures.json), downloaded
  once a day (so SB-Rat's own jar doesn't contain any of it). On the very first start there's no list yet, so the
  scan runs in game as soon as it downloads and can only warn that time.
- The Water Board lever timings come from Skyblocker (LGPL-3.0). The dungeon room data is downloaded from
  Skyblocker at runtime, not bundled (see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).
- Bundled mods (Catharsis, Fabric Language Kotlin) are the exact published files, checked by hash at build
  time (see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).

## Network use

SB-Rat only downloads public data. Downloads start once you're on SkyBlock:

| URL | What | How often |
|---|---|---|
| `api.hypixel.net/v2/skyblock/bazaar` | Bazaar prices | every 5 min (configurable) |
| `sky.coflnet.com/api/prices/neu` | Lowest BIN prices | every 5 min |
| `sky.coflnet.com/api/item/price/<item>` (+ `/bin`, `/history/day`) | Median, volume, 2nd-lowest BIN and 24h trend for one item | when you hover it (cached, throttled) |
| `api.hypixel.net/v2/resources/skyblock/...` | Items, mayor, skill tables | hourly to daily |
| `api.hypixel.net/v2/skyblock/firesales` | Fire sales | every 10 min (if enabled) |
| `raw.githubusercontent.com/NotEnoughUpdates/...` | Level tables, enchants per item type, fairy soul positions, recipes, museum and shard lists | once a day / when needed |
| `raw.githubusercontent.com/SkyblockerMod/Skyblocker/<pinned commit>/...` | Dungeon room data for secret waypoints (about 16 MB, each file checked by SHA-256) | once, the first time you meet each room shape |
| `api.mojang.com/users/profiles/minecraft/<name>` | Player name → UUID for `/pv` | when you open `/pv` |
| SB-Rat's profile backend (Cloudflare Worker) | SkyBlock profiles for `/pv` | when you open `/pv` (cached) |
| `api.github.com` / `github.com` (this repo) | Update check, and the verified jar for auto-update | when you join SkyBlock, then every 3 hours / when updating |
| `raw.githubusercontent.com/TheRatManPart2/sb-rat/main/data/rat-signatures.json` | What the rat-mod blocker looks for | once a day |
| `api.modrinth.com` / `cdn.modrinth.com` | Library update check (Fabric API, Fabric Language Kotlin, Catharsis), and the verified jar | once per session / when updating |

Hypixel's `/locraw` is run once per server (reply hidden) so SB-Rat knows which island you're on.
Responses are cached in `config/sbrat/cache/`. All requests live in `data/Http.java`.

## Security scanners

SB-Rat is open source and every release is built by GitHub Actions from this repository. You can verify any jar
with `gh attestation verify <jar> --repo TheRatManPart2/sb-rat` or against `SHA256SUMS.txt` on the release.

**Hash-based checkers** (SkyCofl's Rat Checker, isthisarat.com) look up the jar's SHA-256 in a database of known
mods. A new release shows as "not known" until it has been added to that database; this is expected for any new
version of any mod and does not mean anything was found.

**Pattern-based checkers** search the jar for code that account-stealing mods commonly use. SB-Rat's jar contains
no webhook or bot addresses, no session-token access and no obfuscation. Some legitimate features use general
building blocks that these checkers may still report:

| What a checker may report | Where it comes from in SB-Rat |
|---|---|
| Starts a process | After you close the game, the auto-updater starts the Java runtime Minecraft is using, with SB-Rat's own `FinishUpdate` class, to replace the jar (Windows locks a jar while it is in use). It never runs downloaded code. Only happens when an update is installed. See `update/UpdateSwaps.java`. |
| Downloads binary data | The auto-updater downloads SB-Rat's release jar from this repository's GitHub releases, verified by SHA-256 and GitHub build provenance. The library updater downloads Fabric API, Fabric Language Kotlin and Catharsis from Modrinth, verified by SHA-512. |
| Base64 | Hypixel delivers item data Base64-encoded; the item and profile code decodes it. The rat-mod blocker also checks other jars for Base64-encoded addresses. |
| Obfuscated code / unusual strings | SB-Rat is not obfuscated: class, method and variable names are the real ones from this repository, and the jar is built reproducibly by GitHub Actions. Long hexadecimal strings in the code are SHA-256 checksums (for downloaded data files) and Minecraft skull texture IDs that SkyBlock uses to identify items. |
| Bundled jars | Fabric Language Kotlin and Catharsis are bundled unmodified (jar-in-jar), checked by hash at build time. Their own bundled libraries (Kotlin standard library and others) are included as published. |

The strings the rat-mod blocker looks for are kept in [`data/rat-signatures.json`](data/rat-signatures.json) and
downloaded at runtime, so they do not appear in the jar itself.

## Building

Needs Java 25. `./gradlew build` → `build/libs/sbrat-<version>.jar`. Setting up a new PC, releasing and the
project's ground rules are in [DEVELOPMENT.md](DEVELOPMENT.md).
`./gradlew runClient -Pselftest` runs the built-in self-test (sample Hypixel chat, item data, every settings page,
live price downloads, a real release verification) and writes `run/sbrat-selftest.txt`.

## License

MIT © 2026 TheRatManPart2. Bundled third-party mods keep their own licenses ([THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).
