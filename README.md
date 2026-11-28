<div align="center">

# 🐀 SB-Rat

**Hypixel SkyBlock quality-of-life for Fabric — Minecraft 26.2**

[![Latest release](https://img.shields.io/github/v/release/itsme235again/sb-rat?label=download&color=5c3df2)](https://github.com/itsme235again/sb-rat/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/itsme235again/sb-rat/total?color=55e0d0)](https://github.com/itsme235again/sb-rat/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
![Minecraft 26.2](https://img.shields.io/badge/Minecraft-26.2-brightgreen)
![Fabric](https://img.shields.io/badge/loader-Fabric-c29d61)

[**⬇ Download**](https://github.com/itsme235again/sb-rat/releases/latest) · [**🌐 Website**](https://itsme235again.github.io/sb-rat/) · [**📋 Features**](FEATURES.md) · [**🐞 Report a bug**](https://github.com/itsme235again/sb-rat/issues)

</div>

Prices, chat tools, a movable HUD, a profile viewer and scam warnings — in one client-side mod.
Features are inspired by SkyHanni, Skyblocker, SkyOcean, Coflnet and Autotip, but all code is written from scratch.

> **Not affiliated with Hypixel.** SB-Rat never reads or sends your account, session token, or any
> private data — see [Network use](#network-use). To publish your own copy, see [RELEASE.md](RELEASE.md).

## Quick start

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1+ for Minecraft **26.2**.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) (26.2) in your `mods` folder.
3. [**Download the latest SB-Rat jar**](https://github.com/itsme235again/sb-rat/releases/latest) and drop it in `mods`.
4. Launch SkyBlock and run `/sbr` (or `/sbrat`) for settings, or `/sbr hud` to arrange the HUD.

## What's in it

- **Settings**: a compact dark settings window — categories on the left, type to search, toggle pills and
  sliders, a footer explaining whatever you hover, right-click any row to reset it.
- **Prices**: bazaar, lowest BIN (Coflnet) and NPC price in tooltips; value of open chests, backpacks, vaults,
  minions and sacks; `/sbr price` and `/sbr bzflips`.
- **Auction house**: listings compared to lowest BIN, plus median price, sales per day, 2nd-lowest BIN and
  resale profit after AH tax (in the AH, or anywhere while holding Shift).
- **Bazaar**: spread, order-flip profit after tax, weekly volume and order counts (in bazaar menus — even on
  menu items — or anywhere while holding Shift).
- **Chat**: All / Party / Guild / Co-op / Officer buttons when chat is open, colored channel tags, filter with
  15 toggleable categories, your own filter regexes, custom chat rules (hide / title / sound / replace), hide
  SkyBlock level, rare drop titles, server restart warning, marked players, Ctrl+click to copy, `/rboop`,
  command aliases (`/f7`, `/m7`, `/t5`, ...), and party commands: party members type `!pt` to get the party
  transferred to them or `!w` to warp it (toggleable).
- **Items**: slot text (pet level, minion tier, book level, dungeon stars, skill/collection levels), ability
  cooldown countdowns on the item (red → orange → yellow → green R), rarity border, scrollable tooltips (name
  pinned on top, Shift scrolls faster), a search & calculator bar above every chest and inventory, etherwarp
  target highlight (purple = you can land, red = you can't), F4 wiki lookup.
- **HUD** (move and resize everything with `/sbr hud`): custom scoreboard (K / M / B / T money), status,
  cooldowns (item and pickaxe abilities, with a "ready" alert), commissions, health/mana bars, skill XP
  tracker, pet, calendar & events, mayor, clock, yaw/pitch, custom text, tab-list widgets, fishing timer.
- **Mining**: commission tracker with a "done" alert; Dwarven Mines waypoints for the areas your commissions
  need, the Emissaries (outlined on the NPC itself), and Glacite Tunnels gemstone spots; a Crystal Hollows
  mini-map with zones, you, the places you've found in your lobby, and your waypoints.
- **Dungeons**: Hypixel's dungeon map always on your HUD, starred (✯) mobs outlined through walls, and
  wither / blood door highlights (green once you have the key, gone once opened).
- **Item value & enchants**: an estimated value that counts enchants, Recombobulator, potato books, gemstones,
  master stars and scrolls (Shift for the breakdown), and Shift to list an item's missing enchants.
- **Jerry's Workshop**: Reindrake / Yeti / Nutcracker popup, frozen treasure helper for the Glacial Cave, gift finder.
- **Fairy souls**: waypoints to every soul you haven't found on your island, ticked off as you collect them
  (`/sbr souls`).
- **Texture packs**: Catharsis is built in, so SkyBlock texture packs that need it just work
  (third-party licences in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).
- **Waypoints** (`/sbr waypoints`): coordinates posted in chat become a list you manage — pick which chats
  count, optional keywords, hide / keep / delete each one; they update instead of stacking, only show on the
  island they were posted on, and vanish when you arrive. Plus your own saved waypoints per island.
- **Misc**: auto tip (off by default; every 15 minutes, lined up with Hypixel's booster waves), fire sale
  notifications, SkyBlock calendar with event reminders.
- **Profile viewer** (`/pv [player]`): overview and net worth, skills, dungeons, slayers, inventory, ender chest,
  backpacks, wardrobe, accessories, pets, vault. Needs your own Hypixel API key (below).

## Profile viewer setup

Hypixel only gives profile data to apps with an API key, and its [API policy](https://developer.hypixel.net/policies)
forbids shipping a key in a public mod or asking players to type one in. So `/pv` reads profiles through
**SB-Rat's own backend** (a tiny Cloudflare Worker in `backend/`) that holds one key server-side.

- **Publishing it:** deploy the backend once and bake its URL into the build — full steps in **[RELEASE.md](RELEASE.md)**.
  Players then just run `/pv` with nothing to set up.
- **Testing before deploy:** run `/sbrat pvbackend <worker-url>` in game to point at your Worker.
- **Dev without a backend:** a developer with their own key can run `/sbrat apikey <key>` to query Hypixel
  directly. That key is saved only in `config/sbrat/hypixel-api-key.txt`, never in the repo, and is only ever
  sent to `api.hypixel.net`. Don't use this path for a public build.

The backend rate-limits per player and caches every profile for 5 minutes, so the single key stays well under
Hypixel's limit however many people use the mod.

## Safety

- **Scam warnings:** SB-Rat flags chat messages that carry external links or classic "free coins / double your
  coins / claim your reward" bait, so account-stealing links passed around in chat are easy to spot. It only warns —
  it never hides the message or acts for you. Toggle it in Misc → Safety.
- SB-Rat never reads or sends your Microsoft/Minecraft session, access token, or Discord — and it never will.
- **Safe auto-updates:** a new version is only installed if it's 12+ hours old, downloaded over HTTPS from this
  repo's GitHub releases, matches its SHA-256 checksum, carries GitHub's build-provenance record (built by this
  repo's release workflow, not uploaded by hand), and is really SB-Rat with the right version. It's swapped in
  after you close the game. Off switch: Misc › Commands & updates › Install updates automatically.

## Commands

| Command | What it does |
|---|---|
| `/sbr` or `/sbrat` | Settings (every `/sbrat` command also works as `/sbr`) |
| `/sbrat hud` | Drag HUD boxes around |
| `/sbrat debug` | Show what SB-Rat reads from the scoreboard and tab list |
| **P** or `/sbr party` | Party panel: members with online status, transfer / promote / kick, warp, invite, leave, disband |
| `/pd` | `/party disband` |
| `/bz <item>` / `/ahs <item>` | Hypixel's bazaar / auction search, with Tab item-name autofill |
| `/sbrat classic` | The older long-form settings screen |
| `/sbrat price <item>` | Bazaar, lowest BIN and NPC price |
| `/sbrat bzflips [count]` | Best bazaar order flips right now |
| `/sbrat calc <expr>` | Calculator, understands `k`/`m`/`b` (`1.5m*64`) |
| `/sbrat sendcoords [party]` | Post your coordinates |
| `/sbrat waypoints` | Manage chat and saved waypoints |
| `/sbrat waypoint add/remove/clear/list` | Waypoints on the current island |
| `/sbrat mark <player>` / `marks` | Mark players (star in chat, outline in world) |
| `/sbrat mayor` | Current mayor and minister |
| `/sbrat refresh` / `reload` | Re-download data / reload the config file |
| `/pv [player]` | Profile viewer |
| `/sbrat copy [n]` | Copy a recent chat message (or Ctrl+click one) |
| `/sbrat update` | Check GitHub for a newer release |
| `/sbrat pvbackend <url>` | Point `/pv` at your profile backend (owner) |
| `/wiki <term>` | Search the wiki |
| `/rboop` | Boop whoever messaged you last |

Key binds (Options → Controls → SB-Rat): wiki lookup on hovered item (F4), price lookup, open settings, open HUD editor.

## Network use

SB-Rat only downloads public data, plus profile data for `/pv` using your own API key. Downloads start once
you're on SkyBlock. It never sends your Minecraft session, account or any player data anywhere:

| URL | What | How often |
|---|---|---|
| `api.hypixel.net/v2/skyblock/bazaar` | Bazaar prices | every 5 min (configurable) |
| `sky.coflnet.com/api/prices/neu` | Lowest BIN prices | every 10 min |
| `sky.coflnet.com/api/item/price/<item>` (+ `/bin`) | Median, volume, 2nd-lowest BIN for one item | when you hover it (cached 10 min, throttled) |
| `api.hypixel.net/v2/resources/skyblock/items` | Item names, rarity, NPC prices | once a day |
| `api.hypixel.net/v2/resources/skyblock/election` | Mayor / minister | hourly |
| `api.hypixel.net/v2/skyblock/firesales` | Fire sales | every 10 min (if enabled) |
| `api.hypixel.net/v2/resources/skyblock/skills` | Skill level tables | once a day |
| `raw.githubusercontent.com/NotEnoughUpdates/...` | Catacombs, slayer and pet level tables; which enchants each item type can have; fairy soul positions | once a day |
| `api.mojang.com/users/profiles/minecraft/<name>` | Player name → UUID for `/pv` | when you open `/pv` |
| your SB-Rat backend (Cloudflare Worker) | SkyBlock profiles for `/pv` | when you open `/pv` (cached) |
| `api.github.com/repos/itsme235again/sb-rat/releases/latest` | Is there a newer SB-Rat? | once per session |
| `github.com/itsme235again/sb-rat/releases/download/...` (redirects to `release-assets.githubusercontent.com`) | The new jar and its `SHA256SUMS.txt` (auto-update) | only when a newer release is 12+ hours old |
| `api.github.com/repos/itsme235again/sb-rat/attestations/sha256:<hash>` | Proof GitHub built that jar | with each auto-update |

Responses are cached in `config/sbrat/cache/`. All requests live in `data/Http.java`.

## Installing

Needs Java 25, Fabric Loader 0.20.1+ and Fabric API for 26.2. YACL (the settings screen library) is bundled.
Mod Menu is optional.

```
./gradlew build
```

Copy `build/libs/sbrat-<version>.jar` into `.minecraft/mods`.

## Testing

`./gradlew runClient -Pselftest` starts a test client that feeds sample Hypixel chat, action bar text and
item data through the real handlers, opens the settings and HUD screens, downloads live prices,
writes the results to `run/sbrat-selftest.txt` and closes. The test client uses an offline account,
so it can't join Hypixel; anything that depends on real Hypixel screens still needs checking in game.

## Layout

```
src/main/java/com/sbrat/
  SB-Rat.java      entrypoint: registers everything
  Commands.java      all /sbrat commands, /wiki, /rboop
  SelfTest.java      dev-only self-test (-Pselftest)
  config/            settings model (JSON), YACL screen, Mod Menu hook
  core/              ChatBus (read/hide/edit chat), HUD manager + editor, keybinds, waypoints, notifications
  data/              HTTP + cached data: items, prices, election, fire sales
  util/              SkyBlock state (scoreboard/tab), tab widgets, item helpers, text, numbers, calculator
  feature/chat/      filter, rules, player chat tweaks, alerts
  feature/item/      price tooltips, chest value, slot text, ability cooldowns, inventory search, hotkeys
  feature/hud/       status/pet/mayor/clock/... widgets, stat bars, skill tracker, fishing
  feature/misc/      auto tip, command aliases, price commands, marked players
  feature/pv/        profile viewer: API fetch, profile parsing, level tables, legacy item conversion, screen
```
