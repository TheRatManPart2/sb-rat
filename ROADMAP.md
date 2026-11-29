# SB-Rat roadmap

What other SkyBlock mods (SkyHanni, Skyblocker, SkyOcean, …) offer, compared with SB-Rat. Ticked = in
SB-Rat. Everything is written from scratch; no automation (SB-Rat only shows and highlights, you click).

## Items, prices & menus
- [x] Bazaar / lowest BIN / NPC prices, stack totals, estimated item value with breakdown
- [x] Auction details (median, volume, 2nd-lowest BIN, resale), bazaar details (spread, flip, volume)
- [x] Missing enchants (Shift), "NPC pays more" tip, obtained date (Shift)
- [x] Inventory search + calculator, slot numbers, rarity borders, cooldown numbers on items
- [x] Chest / backpack / sack value
- [x] Coins per Bit / Copper / Mote / Gem in shop tooltips
- [x] Bazaar order highlighter (filled = green, outbid / undercut = red) · best sell method hint
- [x] Auction highlighter (sold = green, expired = red)
- [x] 24 h price trend in auction details
- [x] Quick-nav tabs · sign calculator
- [x] Storage preview (hover a page in /storage) · storage overlay (`/sbr storage`, every page on one screen, with search)
- [x] Craft cost on Shift + `/sbr recipe <item>` (recipes from the NEU repo)
- [x] Accessory helper (`/sbr accessories`: the cheapest accessories you're missing)
- [x] Drop protection (valuable items need Alt)

## HUD & general
- [x] Movable HUD, custom scoreboard, stat bars, skill tracker (+ level-up ETA), calendar, mayor
- [x] Party panel, chat channel buttons + tags, chat waypoints, spam filters
- [x] Quiver low warning · Booster Cookie warning
- [x] Mob highlights by name (Zealots, Special Zealots, Arachne's Keepers, Corleone… plus your own)
- [x] Chat filters for boss dialogue, fire sale reminders, other players' deaths
- [x] Chat peek key · damage number hider · recently visited server note

## Dungeons
- [x] Map, doors, starred mobs, every puzzle, terminals, devices, Livid, blood alerts, chest profit
- [x] Score estimate with 270 / 300 alerts · death counter

## Slayer
- [x] Quest HUD, spawn / miniboss alerts, boss outline, kill times, XP/h, mechanics
- [x] Boss health · fire pillar countdown · Voidgloom laser phase timer · RNG meter

## Mining
- [x] Commissions, waypoints, Crystal Hollows map, powder tracker, Puzzler, Fetchur
- [x] Mineshaft corpse glow · metal detector helper · wishing compass solver · fossil excavator solver
- [x] Commission mob glow · titanium glow for titanium commissions
- [x] Mining alerts (Mineshaft portal, Suspicious Scrap, Golden / Diamond Goblin, worms) · mining event

## Farming
- [x] Garden HUD (BPS, crops/min), pests (outline + alert), visitor cost, alert and next-visitor timer
- [x] Jacob's contest timer + reminder · coins per Copper in Sky Mart · crop milestone numbers + ETA

## Fishing
- [x] Rare sea creature alerts, double hook, "You caught …", tracker, trophy counts, bite alert, bobber timer
- [x] Sea creatures alive nearby (cap) · hotspot rings

## Foraging & hunting
- [x] Foraging HUD, hunted creature glow, hunting HUD, lasso alert, /sbr hunting guide · shard tracker

## Events & islands
- [x] Jerry's Workshop (sea creature popup, frozen treasure, gifts), fairy souls, experiments
- [x] Diana tracker, Inquisitor alert, Griffin burrow waypoints + next-burrow guess
- [x] Chocolate factory best upgrade + stray rabbits · Rift Enigma Souls + effigies
- [x] Kuudra waypoints + danger warning · Crimson miniboss timers · Dojo Discipline glow

## Not done yet
Each of these needs data or a test plan SB-Rat doesn't have yet:
- Museum donation helper (needs Hypixel's museum item list and a way to read what you've donated).
- Dungeon secret waypoints (needs a database of every room's secrets to recognise each room).
- A recipe browsing screen (craft cost and `/sbr recipe` are in; a full NEU-style browser isn't).
- Attribute fusion helper, anvil helper, Carnival games, Crimson Isle reputation, the other Dojo tests,
  Thunder spark and bait warnings.

## Won't do
- Anything that clicks, moves or fights for you (macros, auto-solvers that click).
- Reading account tokens or anything private.
