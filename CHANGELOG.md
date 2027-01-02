# Changelog

All notable changes to SB-Rat. Versions follow `MAJOR.MINOR.PATCH`.

## Unreleased

### Added
- **Voidgloom helper.** While your own boss is alive:
  - A red line from your crosshair to the beacon your boss threw, while it flies and once it landed, with the seconds left
    to break it. Beacons from other players' bosses are left out.
  - A light blue line to each head (Nukekubi Fixation), and a box around it.
  - A "BEACON" title and sound when your boss throws one.
  - The Slayer box shows when a beacon is coming, how many heads are up, hits left on the shield and seconds left of the
    lasers.
  - The lines and the alert each have their own setting under Slayer. "Play it safe" turns the lines off.

## 1.1.1

### Fixed
- **Elizabeth's clock also shows on upgrades that already started**, including ones you started long before opening the
  menu. It's yellow while the upgrade runs and turns green when you can claim it.
- **Kills until your next slayer level show in Maddox's boss menus after a restart.** SB-Rat forgot your slayer XP every
  time the game closed and could only learn it again from a menu line or a boss kill. It's remembered per profile now,
  and that menu line can be worded in more ways.
- **Only the boss and its minibosses are highlighted during a Voidgloom quest.** Zealots and Voidling Extremists are on the
  mob highlight list, so the other Endermen around you glowed too. In the End, nothing on that list glows while you're on a
  Voidgloom quest.
- **"(last seen)" slayer miniboss markers go away.** They used to stay for 3 minutes, also when the miniboss had been
  killed, and could be far across the map. Now one only shows for a miniboss you really walked away from, for 45 seconds
  and within 100 blocks.

## 1.1.0

SB-Rat's own work per frame is down 50 to 64% compared to 1.0.0, measured scene by scene on a test server.

### Changed
- **SB-Rat takes a lot less time out of every frame.** Nothing looks or works differently; the same things are just not
  worked out over and over between two game ticks any more:
  - HUD boxes are written once per game tick instead of every frame, and text that didn't change isn't laid out again.
  - The compact tab list is only put together again when something in it changed.
  - Name tags are searched once per tick for every feature together (slayer minibosses, starred mobs, goblins, pests, sea
    creatures, hotspots, puzzles, Kuudra, Dojo and more). Each feature used to do its own search, some of them every frame.
  - Waypoints for commissions, Emissaries, pests, Fairy Souls, Enigma Souls, frozen treasure and dungeon puzzles are looked
    up once per tick. Boxes around moving mobs still follow them smoothly.
  - Item prices in tooltips, chest value, item locks and the names and price ids of items are remembered while they stay
    the same.
  - Rarity borders, levels and stars on item slots are worked out a few times a second and drawn in fewer pieces.
  - Dungeon score, powder, faction and calendar boxes only read the tab list and sidebar again when there's a new one.

## 1.0.0

The first official release.

### Added
- **See what George pays for your pets.** A pet's tooltip shows his price, and tells you when it beats the auction house.
  The prices come from the SkyBlock wiki. Setting: Prices › Item tooltips › George's pet price.
- **Clock and star in Elizabeth's Community Shop.** The upgrade in progress gets a clock and maxed ones get a star.
  Setting: Items › Slot text › Elizabeth's upgrades.
- **What your next slayer level costs.** After a boss, chat says how many coins in quests are left until the next level
  at the tier you're doing, with your discounts and the mayor's XP bonus counted. It's in the Slayer box too. Setting:
  Skills › Slayer › Cost to next level.
- **RNG meter countdown.** The Slayer and dungeon Score boxes show how many more bosses or runs until the drop you
  picked is guaranteed, and `/sbr rng` lists every meter. Open a meter in `/rngmeter` once so SB-Rat knows your drop.
  Setting: Skills › RNG meter.
- **See if a trade is fair.** Trading with a player now shows what each side is worth, item by item, and how far ahead or
  behind you'd be. Offered coins count at their real amount, upgrades on items count too, and anything without a known
  price shows a ?. Setting: Prices › Inventory value › Trade value.
- **Item value shows each enchant and gem.** Hold Shift over an item to see what its top enchants, gemstones, stars and
  Recombobulator add to its price.
- **Craft flips** (Tools › Craft flips or `/sbr craftflips`): items that sell for more than their parts cost, after tax,
  from every crafting and Forge recipe. Auction items only show once their real sales are in, so one silly listing
  doesn't count as a flip. Sort by profit, return or what a day of it could make, and point at an item for its parts.
- **Upgrade advisor** (Tools › Upgrade advisor or `/sbr upgrades`): what gives the most Accessory Power (it used to be
  called Magical Power) for your coins, whether that's a new accessory, crafting the next one up or a Recombobulator. It
  also shows the cheapest way to your next Alchemy and Carpentry level.
- **Price alerts:** `/sbr alert Hyperion below 900m`, or hold an item and type `/sbr alert above 5m`. SB-Rat tells you when
  the price gets there, with a button to open it. See and remove them in Tools › Price alerts.
- **Smart HUD presets.** Your HUD follows what you're doing: dungeons, Kuudra, farming, fishing, slayer and Diana,
  mining, foraging, the Crimson Isle and the Rift. Open `/sbr hud`, pick a place with the arrows, then move, resize or
  hide boxes just for there. Setting: HUD › Layout › Smart presets.
- **Dungeon run recap.** Once a run is over, one box shows your time (and how it compares to your best), score, secrets,
  deaths and what the reward chests make. Setting: Dungeons › Run timers › Run recap.
- **Share your setup as a code.** `/sbr setup copy` puts your HUD layout, presets, theme and font on the clipboard as
  one line of text. A friend copies it and types `/sbr setup paste`; `/sbr setup undo` goes back. Also in HUD › Share
  your setup.
- **Pick your event reminders.** Choose which events remind you, how many minutes before (1 to 30) and whether you get a
  title too. Dark Auction and Jacob's contests can remind you now; they're off at first. Setting: Misc › Event reminders.
- **Number keys in the wardrobe, loadout and pet menus.** Press 1 to 9 to put on that armor or equipment set, and
  1 to 9, 0, - and = for loadouts and pets. Each slot shows its key, and your favorite pets get the first ones. One
  press is one click, holding a key does nothing more, and it never takes off what you're wearing. Settings: Items ›
  Inventory & menus › Wardrobe hotkeys and Pet hotkeys.
- **Bug report button** (Tools › Bug report, or `/sbr bugreport`). Copies your versions, the settings you changed and
  SB-Rat's recent errors, to paste on Discord or GitHub. It holds no names, chat, coins, coordinates or keys.
- **Press K on an item to customise it**, in any inventory or in your hand. You can change the key in Options › Controls.
- **Make an item look like any other.** Search every Minecraft and SkyBlock item with its picture instead of typing an
  ID. SkyBlock heads work too, so your helmet can be any other helmet.
- **Dyes that move.** Fade between two colors or go through the rainbow. There's a color picker now, and all 16 dyes.
- **Color names with a click**, or use any color with a code like `&#FF8800`. "Edit the real name" starts from the
  item's own name.

### Changed
- **Item value counts normal stars** by the essence and items they cost, not only master stars. Enchants that level up
  as you use the item (Compact, Cultivating, Champion...) count as their first level.
- **Missing accessories is a list you can scroll** instead of 12 lines in chat, with the Accessory Power each one adds. It
  knows every accessory family, counts crafting when that's cheaper than buying, and keeps your profiles apart. Open every
  page of your Accessory Bag once more so it can start over.
- **With smart presets on, dungeons and Kuudra start without the calendar, mayor and skill tracker,** and the fishing,
  trophy fish, slayer, Diana and foraging boxes go away once you're doing something else. Bring any of them back with
  Delete + click in `/sbr hud`.
- **Settings search goes straight to the setting.** The best match comes first. Press Enter, or click its name, and its
  page opens with the setting lit up. ↑ and ↓ pick another result. Words work in any order, small typos are fine, and
  Theme and Font can be found too. `/sbr settings slayer` opens the search from chat.
- **New inventory buttons.** The plain tabs around your inventory are now colored keys that light up and press down.
  - **Put them anywhere:** drag a button to any spot below, above or beside the inventory, up to 40 of them.
  - **Text on a button,** like a Stream Deck key: with its icon or on its own, with & color codes. Make a button up to 3
    spots wide for longer text.
  - **Any icon:** search every Minecraft and SkyBlock item, pets included.
  - **12 looks,** from a light key that matches the inventory to just the icon.
  - **28 ready-made buttons** (warps, bags, Wardrobe, HOTM...) when you click an empty spot, or type your own command.
  - Right-click a button to edit it, or go to Tools › Inventory buttons. Buttons you already had keep their command, icon
    and order.
- The chest value and chest profit boxes stay clear of the inventory buttons on both sides.
- **The Customise items screen is new.** It shows your whole inventory, you wearing it all, and trims as pictures instead
  of a button you click through.

### Fixed
- **Blaze slayer costs were too low** in the slayer menu tooltips until you had seen the real prices.
- The Slayer box no longer shows the last slayer's XP to the next level when you switch to another one.
- **Enchanted books no longer count their enchant twice** in the estimated value.
- **Crimson Isle armor's stars aren't priced as master stars** anymore.
- **Deaths count in the dungeon score estimate** even with the death counter's chat messages off.
- **Customised armor looks right when you wear it.** Before, a new look only changed the icon.
- **Looks work with SkyBlock texture packs.** The pack's own texture used to win over the look you picked.
- Clicking next to the chat waypoints list no longer hides or shows a waypoint.
- **Floor 7 "What starts with" terminals.** Items you clicked in one terminal no longer stay unmarked in the next one,
  a click that didn't count marks the item again, and items that always shine (like a Nether Star) are marked too.
- Going straight from one dungeon or Kuudra run to the next starts fresh. Deaths, the score messages, the mimic, the
  devices and the supplies counted could carry over from the last run.
- The Wishing Compass no longer points to the last lobby's spot after you switch lobbies.
- Turning the inventory search off while something was typed no longer leaves items dark.
- A download that gets stuck can't stop prices, items and updates from loading for the rest of the session anymore, and an
  empty answer never replaces the prices you already have.
- The lock, wiki and price keys do nothing while you're typing in a menu.
- The profile viewer shows the Hunting skill.
- The upgrade advisor keeps your profile when a refresh fails, instead of forgetting it for 10 minutes.
- Messages and hints name the key you picked, not always the default one.
- **A plain & stays in custom text and chat rules.** "Tom & Jerry" used to lose the & and the space after it.
- An old [Cancel] button in the reminder list can't cancel a different reminder anymore.
- Scrolling sideways no longer shrinks a HUD box in the editor or lowers the amount in the crafting menu.
- The calculator and the Floor 7 role timer work with every system language.
- NPC directions and quest guides say Golemforge, the Gold Mine's new name, and the custom text box starts with SB-Rat's own name.
- An ability that comes off cooldown says "ready!" once, not twice.
- Shift-dragging moves locked items again when the item lock is off.
- The update check says when it couldn't reach a library's page, instead of calling everything up to date.
- Text a chat rule catches is put in exactly as it was, even when it has a $1 in it.
- A dungeon teammate whose name starts like someone else's (Al and Alex) no longer gets the other one's class.
- Opening the Hunting Box with shard prices off no longer shows the last chest's value.
- Bingo pets show the right level in the profile viewer.
- The rat celebration's firework twinkle can be heard now.
- **Players typing in chat can't fool SB-Rat anymore.** Someone writing "my first gift (1/20)" could clear your White Gift
  list, and slayer levels, Kuudra phases, the dungeon floor and the run timer could be changed the same way.
- A teammate who switches class in the Party Finder after a run shows their new class, in the party panel and the
  duplicate class warning.
- A repeating reminder shows its seconds too: "every 1m 30s" used to say 1m.
- The Slayer box counts kills, not XP, during a Riftstalker Bloodfiend quest, and the profile viewer says Accessory Power, its
  new name.
- An update that can't be put in place on the first try no longer risks losing the old SB-Rat jar and its backup.
- The Pickobulus preview works with recombobulated pickaxes and drills too.
- `/sbr minions mine` says prices are still loading, instead of showing 0 coins per hour.
- The Slayer box's XP per hour counts the mayor's bonus XP.
- Slayer boss hints (attunement, beacon, laser, fire pillar) go away when the boss is out of sight, and every fire pillar
  warns you from 3 seconds.
- The "ready!" alert for pickaxe abilities shows once instead of twice, and clicking an ability while it's still on
  cooldown no longer skips the alert.
- The Wishing Compass's "move at least 8 blocks away" message no longer fills chat while you hold right-click.

## 0.31.1

### Added
- **Hover a sale in chat for your total income.** Point at the coins or the (x7) in "You sold your [Lvl 1] Ghoul to
  George for 25,000 Coins! (x7)" to see what those 7 made together, everything you sold this session and the total. It
  counts NPCs, the bazaar and your auctions. Setting: Chat › Alerts & tweaks › Sell summary.
- **Hide Hyperion particles.** No more explosion clouds in your face when you or anyone near you uses a Hyperion,
  Astraea, Scylla or Valkyrie. Other explosions still show. Off at first: Misc › Mobs & combat › Hide Hyperion
  particles.
- **Slayer minibosses stay marked while you're in their area** (Crypts, Ruins...). Walk too far away for Hypixel to send
  the mob and a marker shows where you last saw it, for up to 3 minutes. Setting: Skills › Slayer › Miniboss ESP.

### Changed
- **The party panel shows everyone's skin.** Each member has a card with their skin, name, role and dungeon class, with
  the leader's buttons under it. Offline members are darkened. Point at a card to see their rank.

### Fixed
- **Starred pets show their level again.** The level number on a pet's icon went missing once you starred the pet.
- **A slayer miniboss only alerts once.** Leaving its area and coming back no longer sends the alert again.

## 0.31.0

### Added
- **The HUD editor shows one place at a time** (mining, Garden, fishing, dungeons...) instead of every box at once, and
  boxes you never moved start next to each other instead of on top of each other.
- **Storage shows what it's worth**: the total value and your most valuable items are at the top.
- **Play it safe** (Settings › Misc › Safety). One switch turns off every mob, boss, pest and ore outline that shows
  through walls, plus the no-blindness option. Turn it off and what it changed comes back. The README now explains
  Hypixel's rules on mods.
- **Ctrl+Z in the HUD editor** also undoes "Reset all" and a right-click reset.
- **Chat waypoints read almost any coordinates.** Plain numbers (`-123 70 45`), `X=1 Y=2 Z=3`, `(1, 2, 3)` with a word
  like "at" or "coords", and several spots in one message all work, not only `x: 1, y: 2, z: 3`. Prices, dates and
  counting are left alone. Setting: Misc › Chat waypoints › Plain numbers.
- **Buttons in chat.** A message with coordinates gets **[Keep]**, which saves its waypoint for good. If your settings
  skipped the message, it gets **[Waypoint]** instead, which makes one. Setting: Misc › Chat waypoints › Chat buttons.
- **Edit your saved waypoints.** In Tools › Waypoints you can now change a waypoint's name and spot, hide it, pick its
  color, post it in party chat, and undo a delete.
- **Copy and paste waypoint lists.** Copy puts an island's waypoints on your clipboard as text. Paste reads that, any
  list of coordinates, or a JSON list.
- Save a waypoint where you're standing with `/sbr waypoints add [name]` or a key (Controls › SB-Rat, not set at first).
- Hide saved waypoints that are far away: Misc › Waypoints › Show your waypoints within.
- **? and ! over your bobber, in water and lava.** A yellow ? with a soft note when a fish is swimming to your bobber,
  and a red ! with a high ding when it's time to reel in. Only your own bobber counts, not the ones next to it.
  Settings › Skills › Fishing extras: Fish marks, Fish mark sounds.
- **Hover your catches in chat.** Sea creatures show their rarity, where they live, fishing XP and how many you caught
  this session. Trophy fish show how to catch them and how many you have of each tier. Treasure and "You caught…" items
  show the item with its prices. Setting: Skills › Fishing extras › Catch tooltips.
- **Fishing alerts.** A title and a sound when your inventory is full, when your bobber misses the water or lava or sticks
  to a mob, when nothing bites for 40 seconds (you pick how long), and when something hits or moves you while your
  bobber is out. Settings › Skills › Fishing alerts.
- **Forge and composter alerts.** SB-Rat tells you when a Forge item is done, and when your composter is about to run
  out or has stopped, whichever island you're on. Each message has a button to warp there. It reads the Forge and
  Composter widgets in the tab list, so turn those on in `/tablist`, and open Composter Upgrades once. `/sbr ready`
  shows both. Settings › Misc › Forge & composter.
- **Moonglade Beacon helper.** The Tune Frequency menu shows how many left (L) or right (R) clicks the color, speed and
  pitch buttons need to match the signal. Speed and pitch take a few seconds to measure and show a ? until then.
- **Forest Temple helper.** Each floor block that doesn't match the wall shows how to turn it: R2 is two right clicks, L1
  one left click.
- **Desert Temple helper.** The color buttons outside are numbered in the order to press them, and arrows inside show
  which way each statue has to look. All three are under Settings › Skills › Foraging.
- **Dungeon run timers.** A HUD box times each part of the run (blood, boss entry and every boss phase) next to your best
  on that floor. After a win, a chat line says how you did against your best and which parts were your fastest yet.
- **Fire Freeze timer for F3 / M3.** With the staff in your inventory, SB-Rat counts down to when to use it on the
  Professor. It follows the server's speed, and you can change the delay. Both are in Settings › Dungeons › Run timers.
- **Profit tracker.** A box with your most valuable drops, coins and coins per hour from slayer, fishing, Diana and
  pests. It switches to what you're doing, counts items that go to your sacks, takes off what slayer quests cost, and
  pauses when you take a break. `/sbr profit` lists everything and `/sbr reset profit` starts over. Settings › Skills ›
  Profit tracker.

### Changed
- **Only the next dungeon door is shown.** Wither doors and the blood door stay hidden while they're behind another locked
  door. The next one shows in its usual color and turns green once your team has its key.
- **Every screen got a cleanup.** Same layout as before, but flat and calmer: no more gradients, glow or mixed symbols,
  one accent color, icons drawn pixel by pixel to match Minecraft's font, and buttons, search boxes and lists that look
  the same on every screen. The colors stay violet.
- **HUD boxes are easier to read.** The darkest grey, blue, purple and red are lighter, bold titles no longer smudge
  letters like M and w, and progress bars don't touch the text.
- Settings show the whole description: up to three lines in the row, and all of it when you point at a longer one.
- **Better chest profit, for dungeons and Kuudra.** One box ranks the chests and lists what's in the one
  you point at, with its cost. It replaces the two boxes you got at the end of a run. Kuudra's Free and Paid Chest are
  compared too, also in Croesus.
- **Chest profit counts tax**, so it's what you'd really get. New settings under Prices › Reward chests: price loot at
  "Sell now" or "Sell offer", take off tax, count essence, and how many items to list. A second chest's profit now has
  the Dungeon Chest Key taken off.
- Croesus outlines the runs you haven't opened yet and dims the finished ones.
- **`!pt` only works for players you pick.** Add names in Settings › Chat › Party commands › Who can use !pt. When
  someone else asks, you get a [Transfer] button in chat. To let every party member use it again, turn on "Anyone can
  use !pt".
- Less work per frame in inventories: item data, lore and rarity are read once per item instead of several times per
  slot every frame. Goblin and starred mob outlines look for mobs once a tick instead of every frame.
- Settings are saved, and last session's prices and items loaded, in the background, so neither can freeze the game
  for a moment.
- Price and item downloads are compressed when the server supports it.
- The Quest helper box starts in the top left corner, so it no longer covers the calendar. If you moved it, it stays
  where you put it.
- Chat waypoint names are cleaner: "I'm at ... come here pls" is just the player's name, and "A MINOS INQUISITOR has
  spawned near ..." is "MINOS INQUISITOR".
- Waypoints from all chat only show in the lobby they were posted in, so old ones don't follow you into a new Crystal
  Hollows.

### Fixed
- **Many more drops in chat have a tooltip when you hover them**: dungeon chest rewards, pest and crop drops, shards,
  gemstones, Diana digs, gifts and the rows of reward lists. Before, only lines like "RARE DROP!" with Magic Find did.
- **Pet, rune and enchanted book drops in chat show a real tooltip**: the right color, a pet's rarity and the price,
  instead of only a white name.
- After hovering a very tall tooltip, the mouse wheel scrolls chat again.
- A HUD box that runs into an error no longer shifts or resizes everything drawn after it, and an error that keeps
  happening is logged once instead of every frame.
- Del+click in the HUD editor now really turns off the Trophy fish box.
- Searching the bazaar for a reforge finds its stone again for ten reforges that didn't work, because the stones have
  other names in game (Auspicious, Dirty, Fortified, Fruitful, Headstrong, Heated, Hyper, Refined, Spiritual, Toil).
- If the item list fails to download, SB-Rat tries again on its own instead of waiting for a restart.
- **Forge recipes show in the crafting menu.** Drills, refined ores, perfect gems and everything else made in the Forge
  said "No crafting recipe". Now you see what goes in, what it costs (coins included) and how long it takes.
- **Recipes with dyes, logs, fish, wool and other items that share an ID work.** Lapis Lazuli, Spruce Log and the like
  had no recipe, and showed up as "INK_SACK-4" on a piece of paper with no price inside other recipes, which also
  threw off the craft cost.
- **Kat upgrades and villager trades show too**, with the pet, items, coins and time Kat needs.
- **Pets, enchanted books, attribute shards, Kuudra keys, blueprint scraps and Inferno fuel** are in the crafting menu
  with their name, icon and price. O over a pet, book or shard opens its recipe.
- **Auction prices for wool, dyes, enchanted golden apples and similar** were never found, in tooltips and everywhere else.
- When several items share a name (Terminator, Hay Bale, Midas' Sword…), SB-Rat no longer picks one at random: it uses
  the one that's for sale, and the plain one over the dungeon-starred one.
- When a recipe can't be downloaded, the crafting menu says so instead of "Loading recipe…".
- Chat waypoints work for players with a symbol after their name, and NPC lines no longer count as players.
- Keeping a chat waypoint from another island saves it on that island, not the one you're on.
- **Trophy fish are counted again.** Hypixel's message changed, so the Trophy fish box and alert missed your catches.
- Sea creatures Hypixel added or renamed are recognized (Hub Guardian, Outpost Protector, Night Squid, Sea Guardian,
  Manta Ray), and eight had the wrong rarity.
- The bite alert works for every bite of a cast, not only the first one if you let a fish go.
- **Slayers:** the boss alert no longer goes off again when the sidebar is a few seconds behind after a kill. "BEACON!
  Break it!" stays on screen instead of flickering. Tier 5 Sven Packmaster and the newer minibosses (Primordial Jockey, Primordial Viscount, Follower Soul, Primal Soul) are recognized.
- **Upgraded farming tools count.** Better versions of the Cactus Knife, Coco Chopper, Fungi Cutter and Dicers, and the
  Sunflower and Wild Rose hoes, now show their crop's milestone and Jacob's contest reminder.
- Garden visitors say "Request price unknown" when an item has no price, instead of looking free.
- **Shards with another name on the bazaar** (Loch Emperor, Bogged, Inkling and about 15 more) count toward your hunting
  profit and show their price.
- Commission mobs and mineshaft corpses glow with Mob highlights turned off too. They have their own switches.
- The bazaar sell hint uses the tax you set, not always 1.25%.
- The Crimson miniboss box forgets times from another server, and times older than 15 minutes.
- Auction averages load for items that share an ID (wool, dyes, logs).
- If a data server is down for a moment, SB-Rat asks again a few seconds later instead of giving up.
- If Hypixel doesn't say which island you're on right after you join, SB-Rat asks once more.

## 0.30.2

### Added
- **Best value dungeon chest.** Croesus now lists a run's chests from most to least profit next to the menu, with the
  best one marked. A second chest is marked only if it's worth more than the Dungeon Chest Key it needs. At the end of
  a run, the chests you've looked at are ranked the same way. Setting: Prices › Reward chests › Chest profit.

### Fixed
- Dungeon chest profit no longer picks a chest you already opened, no longer shows losses while prices are still
  loading, and counts the Spirit pet, Duplex books and stacked essence. The numbers in Croesus no longer overlap.
- **The Livid finder waits for the fight.** It used to name Hockey Livid before the boss started, because the wool above
  the arena is red until then. Now it names and outlines the real one about 2 seconds after everyone is blinded.
- **Drop tooltips for items missing from Hypixel's item list** (like Fel Pearl): hovering the name in chat no longer
  says "SB-Rat has no item info". It shows the item by name, and its real tooltip once it's in your inventory.
- **Diana next-burrow guess works again.** Right-click with your spade and SB-Rat follows the particle trail to where
  the next burrow should be, with a box, a beam and a line. It no longer needs you to dig a burrow first, and it works
  with the Archaic and Deific Spades and when you're looking at the ground.
- Lost or stray particles no longer throw the guess off (also for the Egglocator and pest locators), and the mark
  settles on the grass once you're close enough for it to load.
- Start and treasure burrows get waypoints too, not only mob burrows.
- The Diana tracker counts burrows in chains longer than 4.
- **Alt+click to party finds the name in many more messages.** "You are now friends with [MVP] Name", friend requests,
  "You have joined Name's party!", party promotions and kicks, guild changes, trades, auctions, island visits and any
  other line with a ranked name. It no longer takes "You" or an NPC for a player.
- Scam warnings also check new friends, and friend requests and party invites Hypixel sends with dashes around them.
- **Crafting menu tabs are readable.** The tab you're not on ("Cheapest from scratch" or "Ingredients") was grey text on
  a bright button. It's now a dark button that lights up when you hover it.

### Changed
- Burrow waypoints say what they are: start (green), mob (red) or treasure (gold). The guess shows its distance.
- **Only the next wither door goes green.** With a wither key, just the door you can walk up to turns green. Doors further
  on, behind another locked door, keep their normal color.
- **Diana waypoints clean themselves up.** A burrow's mark goes when you dig it (and doesn't come back), when its
  particles stop, or when you change servers. The guess goes once the real burrow shows up, you get there, or after
  3 minutes. `/sbr reset diana` clears them all by hand.
- **Starred mobs only show in the room you're in.** Mobs in the rooms around you aren't outlined until you walk in, the
  same way secret waypoints work.

## 0.30.1

### Added
- **Quest guides.** The quest helper now walks you through SkyBlock's NPC quests step by step: the Dean's Mage
  questline on the Crimson Isle, Helpful Miner (the Lapis Miner's pickaxe), Lost and Found (Lazy Miner), Time to
  Mine, Going Deeper, The Redstone Maniac, There are Dwarves?, First Harvest, Back at the Barnyard, Carpentry, Marco,
  Library Card and Safety First. Pick one with `/sbr quest` (or the [Guide me] button that shows when you talk to the
  NPC who starts it). The box shows the step you're on, the NPC you need gets a waypoint and beam from anywhere on
  the island, and the guide moves on when you talk to the next NPC (`/sbr quest next`, `back`, `stop` by hand).
- **`/sbr npc <name>`.** A waypoint to any of 500+ NPCs, or which island they're on. It clears when you get there.
- The quest helper's scoreboard objective mode now finds the NPC from anywhere on the island, not only once it's in
  sight.

## 0.30.0

### Added
- **Rare sea creature helpers.** Rare sea creatures near you (from your alert rarity up) glow in their rarity's
  color, and the fishing tracker lists each one with its health and distance. A title warns you when the sea
  creatures alive near you reach the cap (20 by default), and you can have SB-Rat tell your party where a rare one
  spawned. Settings: Skills › Fishing › Rare creature glow (on), Tell my party (off); Skills › Fishing extras ›
  Sea creature cap warning (on).
- **Trophy fish tracker.** Every trophy fish you catch is counted by fish and tier and kept per profile, so it
  carries over between sessions. On the Crimson Isle a HUD box shows your bronze / silver / gold / diamond counts
  and how many fish you've never caught, and Gold or Diamond catches get a title. `/sbr reset trophy` starts over.
  Settings: Skills › Trophy fish.
- **Faction reputation HUD.** On the Crimson Isle, a box with your Mage or Barbarian reputation (read from the tab
  list), your title (Neutral → Hero), how much rep until the next title and which Kuudra tier that unlocks, and how
  much rep you've gained this session (with a per-hour rate). Setting: Crimson Isle & Kuudra › Faction reputation HUD.
- **Kuudra HUD.** Shows the run's phase (Supplies, Build, Fuel & stun, Kill, Lair), how long that phase has run, and
  supplies placed (3/6) from the "recovered one of Elle's supplies" messages. Setting: Crimson Isle & Kuudra › Kuudra HUD.
- **Secret counts on the dungeon map.** Each room on the mini-map now shows how many of its secrets are found, like
  `2/5`: white when none are, yellow when some are, green once they all are (also when Hypixel's green tick shows a
  teammate got them). Rooms are recognised as soon as their chunks load, so you see the totals before you walk in;
  once you've been in a room the action bar's count is used. Setting: Dungeons › Map & doors › Secret counts on the
  map (on by default; uses the same room data as secret waypoints).
- **Garden visitors HUD.** Every waiting visitor with what they want, what it costs at the bazaar, the copper you get
  and the profit. A visitor's request shows once you've opened their menu, and stays until they leave.
  Setting: Skills › Farming › Visitors HUD.
- **Visitor rewards and profit.** The Accept Offer button now also shows what each reward item sells for and the
  profit, and rare rewards (Dedication, Overgrown Grass, Flowering Bouquet, Jungle Key...) are marked in purple with a
  title the first time you see one. Settings: Skills › Farming › Visitor cost / Rare visitor reward alert.
- **Jacob's contest crop timers.** A HUD box with the current and next Jacob's contests and their crops, your medal
  bracket during a contest, and when the crop you're farming is up next. Hypixel only lists the crops in /calendar, so
  open a month there once and SB-Rat remembers the whole SkyBlock year. The 2-minute reminder now names the crops and
  shows a title if your crop is in it. Setting: Skills › Farming › Jacob's contests HUD.
- **Minion profit.** `/sbr minions` ranks every minion by coins per hour at today's bazaar and NPC prices
  (`/sbr minions 11` for one tier), and hovering a line shows where the coins come from and whether to sell raw,
  to an NPC or as the enchanted version. Open a minion and a box next to its menu shows what it makes per hour and
  per day, and what the next tier adds. SB-Rat remembers the minions on your island as you open them, and
  `/sbr minions mine` adds them up and suggests your best swap. Fuel and upgrades are one speed bonus setting.
  Settings: Prices › Minions. Also in Tools › Lists.

### Changed
- **Kuudra waypoints are smarter.** Supply piles that still need a chest get a green "Drop supply" box, crates are
  labelled "Fuel cell" once the ballista is built, and pearl spots only show while supplies are being fetched, with
  the nearest one labelled "Pearl spot".

## 0.29.0

### Added
- **Quest helper.** A HUD box with your current SkyBlock objective (the "Objective" lines on the scoreboard). When it
  says to talk to, visit or bring something to an NPC, that NPC gets a waypoint and beam as soon as it's in range,
  and the box shows how far away it is. Settings: Misc › Quest helper (both on by default).
- **Background mode.** Alt-tabbing out (or clicking another window) no longer opens the pause menu, so the game
  keeps running in the background. Esc still pauses. Setting: Misc › Game window › Background mode (off by default).

### Changed
- **Settings are sorted better.** The Trapper settings moved from Skills › Farming to their own Skills › Trapper
  section next to Hunting. Other moves: Bite alert and Fishing timer are under Skills › Fishing extras; Craft cost,
  Bazaar sell hint, Coins per Bit / Copper / Mote, order & auction highlights and Chest profit are under Prices;
  Items › Tools is split into Tools and Inventory & menus; Mining's solvers sit with Crystal Hollows or the new
  Glacite Tunnels & Mineshafts section; Misc › Commands & updates is now Events, Updates and Commands; Hoppity's
  Egglocator sits with the Chocolate Factory. Your settings themselves don't change.
- **Addons only lists SB-Rat addons.** Tools › Addons now shows just the mods made for SB-Rat, not every mod you
  have. A mod links itself as an addon with an `sbrat:addon` entrypoint (SB-Rat calls it once it's loaded) or a
  `"sbrat:addon"` entry in its `fabric.mod.json`. How to make one: [ADDONS.md](ADDONS.md).

### Fixed
- **Chat lines no longer break.** In a narrow chat (or with a big GUI scale) Hypixel's dashed separator lines and
  centered messages used to wrap onto a second line. Separators are now cut to the chat width and extra spaces are
  squeezed out of centered lines. This is redone whenever you change chat width, chat scale, GUI scale or the window
  size, so lines stay whole at any size. Setting: Chat › Fit messages to chat width (on by default).

## 0.28.0

### Added
- **Kuudra chest profit.** The Free / Paid Chest after a Kuudra run shows its profit on the open button, counting
  what the Kuudra key costs to make. Setting: Solvers › Dungeon puzzles › Chest profit.
- **Melody's Harp solver.** The button under the next note turns green when it's time to click; others show how
  many rows the note still has to fall. Setting: Solvers › Other menus.
- **Spirit Leap menu.** Each teammate's head shows their class letter in its color, and dead teammates are tinted
  red. Setting: Solvers › Other menus.
- **F7 Sharpshooter.** The target to shoot is boxed green and targets already hit red. Part of Solvers › Floor 7 ›
  Devices.
- **Egglocator guess.** Right-click the Egglocator during Hoppity's Hunt and SB-Rat marks where its particle trail
  leads, with a beam and a line.
- **Pest locator.** Left-click with a vacuum in the Garden and SB-Rat marks where the nearest pest is.
- **Mineshaft corpse waypoints.** Corpses you've seen in a Glacite Mineshaft get a waypoint until looted, plus a
  [Share] button that posts the spot in party chat.
- **Mirrorverse helpers (the Rift).** Safe blocks in the Lava Maze, Upside-Down Parkour and Tubulator; a Dance Room
  HUD with the move to do now and next; and boxes where the Crafting Room's mirrored mobs really are.
- **Trapper upgrades.** Press **Y** to accept Trevor's quest (was J; a key you already set in Controls stays).
  New **Auto-accept trapper quest** and **Auto-back to Trapper** settings (both off by default, Farming). The
  Hunting HUD now shows your Trapper quest in the Mushroom Desert (rarity, timer, area and animal distance, animals
  caught), and one green waypoint marks the quest area, moving onto the animal once it's in sight. Your animal gets a see-through-walls box with its name and
  distance, plus an optional green tracer line (Farming › Trapper tracer line).
- **Addons.** A new Addons button at the bottom of Tools lists every mod in your mods folder with an On / Off
  switch. Off renames the jar to `.disabled` so Fabric skips it; On renames it back. Changes apply when you restart
  Minecraft. SB-Rat and mods that other running mods need can't be turned off, and a mod that needs something you
  don't have says so.

### Changed
- **Cleaner party panel buttons.** Warp and Invite are the main buttons, Kick, Leave and Disband have a red
  outline, the party-wide actions sit in an even grid, and member buttons only show when you're the leader.

### Fixed
- **Drop tooltips are hoverable more often.** Rare drops whose chat name doesn't match the item list exactly (pets
  with "[Lvl 1]", "Enchanted Book (...)", runes, "... Pet") now find their item. A drop SB-Rat still can't find
  gets a small hover with its name instead of nothing, and the hovered name keeps its colour.
- **Party panel: no more accidental kicks.** When a member's row was half scrolled out of the list, the hidden
  part of its Kick/Promote/Transfer buttons still took clicks, so clicking the close button could kick someone.
- **SB-Rat forgets your party when you leave it.** Leaving, being kicked or the party being disbanded now clears the
  member list right away, so party features (score and Inquisitor messages, carry mode) stop acting as if you're
  still in one.
- **Shift-drag only moves items in storage.** Outside SkyBlock it worked in every chest-like screen, so on Hypixel
  lobbies, minigame shops or other servers it could click menu buttons. Now it's storage only (chests, barrels,
  ender chests, backpacks) everywhere except singleplayer.
- **Downloads recover from a bad connection.** Fairy souls and missing-enchant data are tried again a few minutes
  after a failed download instead of staying off until you restart. The museum and shard lists no longer
  re-download on every tooltip frame while offline, and a recipe that failed to download isn't remembered as
  "no recipe".
- **Fairy souls are up to date.** Checked against the December 2026 (0.28) soul list: NEU's positions already have
  the 6 new souls (Hub, Moonglade Marsh, Deep Caverns, 3 in the Golemforge) and SB-Rat picks them up on its daily
  refresh. New: the Rift's fairy soul at the top of the Fairylosophy Tower (shows after you kill the
  Fairylosopher), and the finder now knows Moonglade Marsh, Torrhus Canyon, the Safari, Lotus Atoll and the Rift
  from the tab list straight away instead of waiting for `/locraw`.

## 0.27.1

### Changed
- **Smaller, cleaner release jar.** The built-in self-test is a development tool, so it's no longer included in
  release jars. It contained sample update URLs, test jars and a helper-process test that mod scanners could
  mistake for real behaviour. Developers still run it with `./gradlew runClient -Pselftest`.

## 0.27.0

### Added
- **Shift-drag to move items.** Hold Shift, press the left mouse button on an item and keep holding it, then drag
  across your inventory: every item you pass over moves into the open chest, backpack or ender chest page (or back
  out, if you drag over the chest's side). Works in storage and your own inventory only, so it never presses SkyBlock
  menu buttons, and it skips locked items. Setting: Items › Tools › Shift-drag to move items.

### Changed
- **One jar for every Minecraft version.** `sbrat-0.27.0.jar` runs on both 26.2 and 26.3, so you can switch
  Minecraft versions without swapping SB-Rat. (The release still has `-mc26.2` and `-mc26.3` files: they're the
  same jar, under the names older versions auto-update to.) It bundles the Catharsis build for each version and
  Fabric picks the right one.
- Auto-update now fetches the jar for the Minecraft version you're running, not the one the jar was built for.
- **Slayer only shows your slayer.** Miniboss outlines and alerts now need an active quest and only count minibosses
  of the slayer you're doing, so other people's Sven Alphas don't light up while you do Revenants. Party bosses no
  longer alert or outline unless **Carry mode** is on (Skills › Slayer › Carry mode); with it on, party members'
  bosses get the alert and the boss outline, and minibosses of any slayer show.
- **Faster miniboss alert.** The name-tag check runs every tick and reaches 20 blocks (was 8), so flying around
  with a Hyperion doesn't leave the spawn out of range. One spawn alerts once: no more title from both the chat line
  and the tag, and no extra SB-Rat chat line next to Hypixel's.
- **ESP boxes reach farther.** Miniboss ESP, Goblin ESP and mob name highlights now look 96 blocks out by default
  (was 48-64), and there's a new slider to pick 32-160: Misc › Highlights & shops › ESP range. Hypixel only sends
  mobs within roughly 48-64 blocks, so a bigger number can't show mobs the server hasn't sent you.
- **Ender nodes stay boxed when you walk away.** Hypixel only sends their particles within about 32 blocks, so the
  box used to vanish a few seconds after you left. A node SB-Rat already found now keeps its box for up to two
  minutes while you're out of particle range but inside the ESP range.
- **Clearer, fully readable safety code.** Community mod scanners reported SB-Rat 0.26.0 for starting a program,
  mentioning Telegram, obfuscated code and binary data. Each report came from SB-Rat's own rat-mod blocker or
  auto-updater. That code is now written so anyone can read exactly what it does:
  - The rat-mod blocker's signatures are no longer stored inside the jar in encoded form. They are a plain file in
    this repository, [`data/rat-signatures.json`](data/rat-signatures.json), downloaded over HTTPS once a day and
    cached in `config/sbrat/rat-signatures.json`. On the first start after installing, mods are scanned in game
    as soon as the list has downloaded (that one time it can warn but not block).
  - Rat-mod warnings now describe what the mod does ("reads your Minecraft session token and contains an address
    to send it to") without naming specific services.
  - The updater's Windows helper is documented in the code and the README (see "Security scanners"). It starts
    the same Java runtime Minecraft uses, only to install a verified update after the game closes.

### Fixed
- Hovering a rare drop's name in chat shows the item tooltip again with Hypixel's new Magic Find format (no `%` or `✯`),
  and shard drops find their item.

### Removed
- The hidden search-bar easter egg.

## 0.26.0

### Added
- **Chat stacking.** When the same message comes in twice in a row ("You don't have enough mana!", ability
  cooldowns, sack notices…), the old copy goes and the new one gets a gray (x2), (x3)… on the end, so spam takes one
  line instead of a screenful. Blank lines never stack. Setting: Chat › Channels › Stack repeated messages.
- **Longer chat history.** Chat now keeps 1000 messages to scroll back through instead of Minecraft's 100. Pick
  anything from 100 to 5000 in Chat › Channels › Chat history.
- **Alt+click to party.** Open chat, hold Alt and click a message with a player in it (their chat line, a party
  invite, "joined the party", a Party Finder join…) and SB-Rat sends `/party invite <name>` for you. Ctrl+click
  still copies. Setting: Chat › Channels › Alt+click to party.
- **Fairy puzzle solver (9f™ Network Relay).** Tia the Fairy's relays (the ones you fix in Fairy Armor for Abiphone
  contacts) make you click four tiles from lowest pitch to highest. Right-click each yellow tile to hear it: SB-Rat
  catches the pitch of the sound Hypixel plays back, marks tiles it hasn't heard with a `?`, and once all four are
  heard numbers them 1–4 with the next one to click in green. Bombs get a red box so you don't miss one. It never
  clicks for you. Settings: Solvers › Fairy puzzle.
- **Kills to next slayer level.** Hover a boss in Maddox's Slayer menu (or the XP item in a boss's menu) and the
  tooltip says how many kills of each tier you still need, e.g. "Kills to LVL 8: 8,000 T1 · 1,600 T2 · 400 T3 ·
  80 T4 · 27 T5". Tier items ("Revenant Horror IV") show just their own count. Uses the XP left from the menu or
  from the last "Next LVL in … XP!" chat line, at base XP per kill (no Aatrox bonus). Setting: Skills › Slayer ›
  Kills to next level. Hold **Shift** for each tier on its own line with what those quests cost, e.g.
  "T4: 80 kills · 4M coins". Fees are read from the tier items in Maddox's menu, so discounts count.
- **Miniboss ESP.** Slayer minibosses (Revenant Champion, Sven Alpha, Voidling Radical, Burningsoul Demon…)
  within 48 blocks get an orange outline you can see through walls. Settings: Skills › Slayer › Miniboss ESP and
  Miniboss outline color.
- **Ender node ESP.** In The End, Ender Nodes get a purple box you can see through walls, so you can find them from
  across the island. A node shows once SB-Rat has seen its particles for a second or two and fades a few seconds
  after they stop (mined, or out of range). Pick the color too. Setting: Islands › The End › Ender node ESP.

### Changed
- **O always opens the crafting menu:** Minecraft's Friends screen (also on O) no longer opens instead of it. Rebind either one in Options › Controls and both work again.
- The key is now just called "Crafting menu" in Options › Controls.
- **Party menu refresh button.** Now a proper themed button with the accent gradient and a circular-arrow icon
  that spins while the party list is re-read, then says "Party list updated". The rest of the party menu follows
  your theme too: themed window and header, frosted-glass buttons tinted with their color that fill on hover, a soft halo
  on the online dots, and a glowing underline on the invite box when you're typing.
- **Frosted-glass HUD.** HUD boxes, the scoreboard and the compact tab list now look like frosted glass:
  softer rounded corners, a translucent body with a light sheen across the top, a bright rim along the top edge
  and a soft shadow. Titles get a glowing line under them that fades out at both ends. Pairs nicely with the
  Frost theme (Settings › General).
- **HUD settings icon** is now a little old CRT TV (antennas, screen, knobs and all), drawn pixel by pixel.
- **Scoreboard.** A soft glow behind the title with a centred glowing line under it.
- **Compact tab list.** Glass panel with a glowing top line, faint column dividers, tinted pills behind Hypixel's
  section headers and faint zebra rows so long columns are easier to read.
- **Miniboss spawned alert.** When a slayer miniboss spawns you now get a big "MINIBOSS SPAWNED" title with its
  name, a chat line and a sound. It also spots the miniboss's name tag near you, so it still works if Hypixel's
  "SLAYER MINI-BOSS … has spawned!" message doesn't come through. Setting: Skills › Slayer › Miniboss alert.

### Fixed
- **The ✕ on the search bar above chests now clears it.** Clicking it did nothing before.
- **No more "BOSS SPAWNED" when you die.** The sidebar still says "Slay the boss!" after you die and respawn,
  which set off the spawn alert again. It now only alerts once per quest.
- **Fewer ways for a helper to crash the game or kick you.** A bug in one of SB-Rat's per-tick helpers, item
  tooltips, or the block, particle and sound listeners is now logged and skipped instead of crashing Minecraft
  or disconnecting you from the server.
- **Miniboss outlines no longer linger** on mobs from a world you've just left.
- **Slayer kill counts only read the slayer menus**, instead of re-reading every item in any open chest each
  frame while a tooltip was up.

## 0.25.1

### Added
- [REDACTED]

## 0.25.0

### Added
- **Reminders.** `/sbr remind 10m Check the minions` reminds you in chat when the time's up, with a title and a
  bell, and a [Snooze 5m] button. Times can be `45s`, `10m`, `1h30m`, `2d`, a clock time (`at 18:30`, `6:30pm`),
  or `every 20m` to repeat. `/sbr remind list` shows them with a [Cancel] button each, and `/sbr remind cancel <n>`
  and `/sbr remind clear` remove them. They're saved, so one that came due while the game was closed goes off as
  soon as you're back in a world. A new Reminders HUD box counts them down (hidden when you have none). Settings:
  Misc › Reminders, and HUD › Reminders.
- **Every Tools entry has a command again.** `/sbr calendar`, `/sbr mayor`, `/sbr museum`, `/sbr accessories`,
  `/sbr hunting`, `/sbr flips [count]`, `/sbr storage`, `/sbr waypoints`, `/sbr customise`, `/sbr souls`,
  `/sbr update`, `/sbr refresh` and `/sbr discord` do the same as their button under Tools, so the commands the
  README and older versions mention work again.
- **`/sbr crafting [item]`** (also `/sbr recipe`) opens the crafting menu, straight on that item's recipe when the
  name matches (Tab fills in names).
- **`/sbr calc <sum>`:** the search bar's calculator in chat (`/sbr calc 1.5m*64 - 20k`), with decimals when the
  answer has them.
- **`/sbr reset <tracker>`** starts the slayer, fishing, Diana, powder, shard or foraging tracker over (or `all`),
  without having to rejoin.
- **Goblin ESP.** Every goblin in the Dwarven Mines and Crystal Hollows (Goblins, Weaklings, Knifethrowers,
  Fireslingers) gets an outline you can see through walls. Golden Goblins are gold and Diamond Goblins aqua; pick
  the color for the rest. Setting: Mining › Commission mobs › Goblin ESP.
- **"EVENT READY" flash for mining events.** When a Dwarven Mines event starts (Goblin Raid, Raffle, 2x Powder,
  Better Together, Gone with the Wind, Mithril Gourmand), a big "EVENT READY" flashes in the middle of the screen
  with a sound, and underneath it says which event it is, how long it has left and what to do. If one of your
  commissions is for that event (Goblin Raid Slayer, Lucky Raffle, 2x Mithril Powder Collector…) it names the
  commission too, and it also flashes when you pick up such a commission while the event is already on. Setting:
  Mining › Commissions › Event ready alert.
- **Rat pet celebration.** When you get a Rat pet, SB-Rat throws a party: a rainbow "RAT PET!!!" title, a bell
  fanfare, fireworks bursting around you, falling confetti and a line in chat, for about 5 seconds. Only you see
  it. Turn it off in Settings › Chat › Alerts & tweaks, or try it any time with `/sbr ratparty`.

### Changed
- **Easier to get around the settings menu.** The open category now lists its sections under it in the sidebar:
  click one to jump straight there, and the one you're reading stays lit as you scroll (the header shows it too,
  like "Misc › Safety"). Search result headings ("Mining › Powder ›") open that section in its page, Enter in the
  search box opens the first match, and searching a category name ("dungeons") lists everything in it. Tab and
  Shift+Tab switch category, Ctrl+↑ / Ctrl+↓ jump between sections, and Home / End go to the top or bottom. Each
  category remembers how far down you were, also after closing the menu, and clearing a search takes you back
  there. The sidebar scrolls when the list is too long for your screen.
- **Emissary waypoint shows where to claim.** Once you finish a commission, the closest Emissary gets a gold box
  (around the NPC when it's nearby). Until then no Emissary markers are shown. Setting: Mining › Waypoints ›
  Emissaries.
- **Commission area colors.** Areas you have no commission in are now red instead of yellow, areas with an active
  commission stay green, and the area hosting the current mining event (when the tab list names its zone) is gold
  with the event's name.
- **The ✕ in search boxes is always there now**, not only once you've typed something, so it's easy to spot. It
  stays dim while the box is empty and lights up when there's text to clear.
- **Starred mob ESP is back.** Starred (✯) dungeon mob outlines show through walls again, on by default. Turn it
  off in Dungeons › Starred mobs › Through walls to only outline the ones you can see.

### Improved
- `/sbr help` lists the new commands. `/sbr price` with no match tells you Tab picks from the list, and
  `/sbr flips` says when there are no flips you can afford instead of "none found".

### Fixed
- **Calendar event icons do something now.** The Dark Auction, Jacob's and Star Cult icons showed up in the
  "Calendar and Events" menu with no tooltip, so they looked like dead buttons. They've moved into the full
  calendar (View Full Calendar and the month pages), and hovering one now shows when it starts, its start – end
  time and the SkyBlock date.

## 0.24.0

### Added
- **More Dwarven Mines commission waypoints.** Goblin Slayer now points you to the Goblin Burrows, and Treasure
  Hoarder Puncher to the Upper Mines (the only place Treasure Hoarders spawn). The Glacite Walker marker is now
  labelled "Great Ice Wall", where they spawn, and lights up for Glacite Walker Slayer as before. There's also an
  Emissary marker for Lissandra at the Dwarven Base Camp. Commissions you can do anywhere (Mithril Miner, Titanium
  Miner, Star Sentry Puncher, raid and raffle events) still have no area marker.
- **Start – end times for events.** The calendar HUD, `/sbr calendar` and the calendar's tooltips now show when
  each event starts and ends in your own time ("Dark Auction 12m 3:55 PM – 4:00 PM"), and say "now" while one
  is on instead of dropping it. Harvest Feast is listed too.
- **Bazaar search finds reforge stones by reforge name:** search the Bazaar for a reforge like "Ancient" and it
  searches for its stone, Precursor Gear (Fabled = Dragon Claw, Withered = Wither Blood, Renowned = Dragon Horn…).
  Works on the search sign (it shows "Searches for: Precursor Gear (Ancient reforge stone)" before you press
  Done) and in `/bz`, where typing part of a reforge ("anc") and pressing Tab offers the stone too. Only in the
  Bazaar, so an Auction House search for "Ancient" still finds Ancient gear. Setting: Misc › Commands & updates ›
  Search short names.
- **O opens the crafting menu.** Press **O** anywhere to open it, and press it over an item in any inventory to jump
  straight to that item's recipe (O again or Esc closes it). Rebind it in Options › Controls › SB-Rat. Tools ›
  Recipes is now Tools › Crafting.
- **Shards to max on attribute shards:** in the Hunting Box and Attribute Menu, every shard's tooltip now says how
  many shards you still need to syphon to max the attribute, and how many more that is after the ones you own
  ("You own enough to max it!" when you do). Maxed attributes say "✔ Maxed". The shard counts now show even when
  the bazaar price isn't known. Setting: Hunting › Shard prices.

### Changed
- **Extra events live inside Hypixel's /calendar.** The box beside the calendar is gone. Dark Auction, Jacob's
  Farming Contest and the Cult of the Fallen Star now fill empty slots on the calendar's bottom row with their own
  icons, and hovering one shows a Hypixel-style tooltip: starts in (or "Happening now!"), start – end time, and
  the SkyBlock date. In a month's view, every day's tooltip lists the ones on that day the way Hypixel writes its
  own ("9:00 pm-3:00 am: Dark Auction"). Setting: Misc › More events in /calendar.
- **Museum price estimates show for every item:** the hover line is now "Est. price (BIN)", using the lowest BIN
  (bazaar buy price only for things not sold on the auction house). Items nobody is selling say so instead of
  showing nothing, armor sets with a piece missing from the AH still show the pieces you can buy, and starred or
  skinned versions of an item count as the item itself.
- **A much better crafting menu:**
  - The recipe is shown as a real 3×3 crafting grid with an arrow to the result and how many one craft makes.
    Click any slot to open that ingredient's recipe.
  - **Plan how many to make:** − / + buttons (Shift: 10 at a time), scroll over the number, ↑ ↓, or the ×1 ×16
    ×64 ×160 buttons. Every amount and price updates, and it tells you when a craft makes extra.
  - **Cheapest from scratch** tab: breaks every ingredient down into what you'd actually buy, crafting a part
    yourself whenever that's cheaper than buying it (up to four levels deep), with the total cost. Tab switches views.
  - Items with more than one recipe let you flip between them (◀ 1/2 ▶, or ← →).
  - A clickable trail at the top (Crafting › Hyperion › Necron's Blade…) to jump back any number of steps.
  - A ⚒ next to an ingredient means it has its own recipe. A Wiki button opens the item's wiki page.
  - Recently viewed items when you open it, Enter picks the first search result, and hovering a result highlights it.

### Improved
- **Auto-updater:**
  - Retries downloads a few times when the network or GitHub hiccups, and looks for updates again every 3 hours
    while you play (a release still has to be 12 hours old before it installs). Messages aren't repeated.
  - Shows download progress above the hotbar, the update's size, and a short "What's new" from the release
    notes when it's ready, with a link to the full changelog.
  - Won't install an update that needs a newer Minecraft, Fabric Loader, Fabric API or Java than you have, and
    says what's missing instead of leaving the game unable to start.
  - Keeps the previous version. If an update fails to start three times in a row, SB-Rat puts the previous version
    back by itself and won't auto-install that version again. You can also go back by hand: Tools › Undo last
    update. If the new jar can't be put in place, the old one is restored, so you're never left without SB-Rat.
  - Picks the newest properly tagged release, so a mis-tagged one (like "V1.2.3") can't block updates. The release
    workflow now fails with a clear message on a capital-V tag instead of silently doing nothing.
  - Roll-back and the kept backup start working from the update after this one (this version's own install is
    done by the previous version's updater).

### Fixed
- **`/ahs` autofill suggested items you can't find on the Auction House** (NPC shop items, menu icons, bazaar
  goods). It now only suggests items listed there right now, pets included.
- **`/bz` and `/ahs` autofill looked random:** Minecraft sorts the Tab list A–Z, so names that only contained
  what you typed mid-word crowded out the real matches. Now only names starting with it, or with a word
  starting with it, are offered (mid-word matches only when there's nothing else).
- **Enchanted items had "No crafting recipe"** in the recipe browser and no Shift craft cost: their recipes are
  stored in a different place in the recipe data, which SB-Rat now reads too. The Shift craft cost is now per item
  for recipes that make more than one.
- The Spooky Festival countdown pointed at Late Autumn; it's on Autumn 29th–31st.

## 0.23.0

Everything since 0.20.11 (0.20.12, 0.21.0, 0.22.0 and 0.22.1 were never released on their own).

### Added
- **Party slayer boss alerts:** when a party member's slayer boss spawns near you, you get a title, a ping and a
  chat line saying whose boss it is ("Bob's Revenant Horror spawned!"). SB-Rat keeps the party list up to date in
  the background. Setting: Skills › Slayer › Party boss spawn alert.
- **Duplicate class detection:** the party panel (P) now shows each member's dungeon class and flags anyone
  sharing one ("⚠ 2× Mage" in the header, a ⚠ tag on each of them), or which classes nobody has yet once
  everyone's is known. When someone joins your Party Finder group on a class that's already taken you also get a
  chat warning. Classes come from Party Finder messages, the dungeon tab list, or the class selected on their
  profile (looked up only when you open the panel, cached 10 minutes). Setting: Dungeons › Party classes ›
  Duplicate class warning.
- **Rat protection:** each time Minecraft starts, before other mods' start-up code runs, SB-Rat checks your mods
  for what account-stealing "rat" mods do (reading Discord or browser token storage or saved passwords, or sending
  your session token or other launchers' accounts to a Discord webhook or Telegram bot). If one matches, Minecraft
  won't start and SB-Rat says which file to delete. In game it then tells you how to secure your Microsoft and
  Discord accounts, and reminds you each start until you click "I've secured my account". Setting: Misc › Safety ›
  Block rat mods (off = warn only). Everything happens on your computer; nothing is uploaded or deleted.
- **`/sbr scamcheck <player>`:** check anyone against the scammer list before you trade with them (works even
  with the warnings turned off).
- **Pickobulus preview:** while Pickobulus is ready and you hold a pickaxe, drill or gauntlet with it, the blocks
  it would break around where you're looking are shown in orange, with the center block outlined. Setting:
  Mining › Pickobulus preview.
- **Museum price estimates:** on your museum's pages, hover any item (donated or not yet) to see what it costs to
  buy (bazaar or lowest BIN; a whole armor set is added up piece by piece), its museum XP and the coins per XP, so
  you can pick cheap donations. Tools › Museum donations now lists each item's XP too. Setting: Items › Museum
  price estimates.
- **✕ to clear a search box.** Every SB-Rat search box (settings menu, the bar above chests and inventories,
  /sbr storage and /sbr recipes) shows a small ✕ on its far right while something is typed. Click it to empty
  the box.
- **Six new themes:** Midnight, Aurora, Sunset, Sakura, Frost and Royal. Every theme (old ones too) now has a
  bit more depth: the settings window fades between the theme's two colors, the header and selected category
  glow softly, switches, sliders and the Done button use a gradient, and HUD boxes get a two-tone edge.
- **Two new fonts:** Nunito (soft and rounded) and Rubik (slightly rounded, a little bolder).
- **Pet details setting:** the pet box's extra tab-list lines (pet luck, growth, XP and the like) now have
  their own switch: HUD › Widgets › Pet details (on by default).

### Changed
- **SkyBlock 0.28 (Dec 8) catch-up:** Pet Luck is now Pet Growth, so the Streamer's Century Cake timer tracks
  Pet Growth and the pet box settings say "pet growth". The rebuilt Gold Mine, now the Golemforge, is recognised
  for fairy souls and the Trivia fairy soul question.
- Your own slayer boss spawn alert now also puts a line in chat ("Your Revenant Horror IV spawned!") next to the
  title and ping.
- **Scam warnings only flag known scammers and ratters.** No more guessing from links or "free coins" phrases.
  SB-Rat downloads the SkyblockZ scammer list (players whose scams were proven to the SkyblockZ Discord's staff,
  refreshed every 6 hours) and warns you with a title, a sound and a chat line, with the list's reason, when a
  listed player chats, invites you to a party, joins yours, or sends you a trade or friend request. Their chat
  lines get a red "⚠ SCAMMER" or "⚠ RATTER" (account thief) tag. Nobody else is ever flagged. Setting:
  Misc › Safety › Scam warnings.
- **Friendlier settings menu.** Descriptions now wrap onto two lines instead of getting cut off, switches say
  On or Off, the header shows which page you're on, choices like Theme and Font show a few words about the
  option you picked (Shift+click goes back one), the footer shows handy tips, and hovering something you've
  changed reminds you that right-click undoes it.
- **HUD boxes stay where they are again.** Boxes no longer slide down or jump to another column to dodge each
  other; each one is drawn at its own spot (yours from the HUD editor, or its default), like before 0.14.0.
  If two boxes sit on top of each other, drag one away in the HUD editor.
- **Inter looks crisper:** it's now the Medium weight, which reads better at Minecraft's small text size.
- **Messages sound more human.** SB-Rat's chat messages, update notes and setting descriptions were rewritten
  in plainer words (no more "master switch" or "insta-sell"), and `/sbr help` explains each command.

### Fixed
- **White Gift waypoints vanished** in Jerry's Workshop whenever you right-clicked anything near one (an AOTV
  next to a gift was enough), and stayed gone for good. Only clicking the gift itself hides it now, and it's only
  saved as found once Hypixel confirms the find in chat.
- **Clicks did nothing on Minecraft 26.3:** 26.3 numbers mouse buttons differently (left is 1, right is 3), so SB-Rat's
  menus ignored left clicks, and a left click on a settings row reset it to its default. The settings menu, HUD
  editor, waypoints, recipes, party panel, profile viewer, chat channel buttons, Ctrl+click copy, Salvage All and
  Quick Nav now work on 26.3.
- **Guild chat from ranked members:** lines like "Guild > [MVP+] Name [Officer]: …" were read as coming from
  "Officer", so coordinates they posted never became waypoints. The guild rank is now skipped.
- **One broken feature can't hide chat from the rest:** if one feature failed on a chat line, the features after
  it never saw that line (and chat filters were skipped). Each feature now runs on its own.
- **Skill tracker counted some XP twice:** a gain that stayed on the action bar for more than two seconds was
  counted again, inflating XP/h and the level-up ETA.
- The dungeon score box shows "Secrets 82%" instead of "Secrets 82.0%".

### Security
- **Your own chat rules and filters can't freeze the game.** Chat text comes from other players, and a badly
  written regex could hang Minecraft on a crafted message. Each match now gets a 20 ms budget; a rule that runs
  out is skipped for that message and you're told once which one.
- **Data downloads only follow redirects to known hosts** (same host, or the Hypixel, Coflnet, GitHub, Mojang and
  Modrinth APIs), HTTPS only. Requests carrying your Hypixel API key still never follow redirects.
- **Calculator input is length-capped**, so a huge "((((…" in a sign or search box can't crash the game.
- The profile viewer checks a player's UUID before putting it in a request URL.
- Releases are built in a job with read-only access; only a separate, build-free job can sign and publish them,
  and a release is refused unless its tag is on `main`.
- The website now has a strict Content Security Policy.
- Player names and profile ids are checked again right where request URLs are made, and the SkyCrypt link encodes
  the names it uses.

### Development
- Unit tests (`./gradlew test`, also run by `build` and CI) for the calculator, number formatting, the dungeon
  score, the scammer list and the Pickobulus preview.

## 0.20.11

### Added
- **Drop tooltips:** hover the item's name in a RARE DROP! chat line (also VERY RARE, CRAZY RARE, RNGesus, PET
  and slayer drops in brackets, and Diana's "You dug out a …") to see the item. If it's in your inventory you get
  its real tooltip, the newest one if you have several; otherwise its name, rarity and prices. Setting: Chat ›
  Drop tooltips.

## 0.20.10

### Added
- **More search short names:** `hype` searches Hyperion, `rag` Ragnarock, `sup` Superior Dragon and `daed`
  Daedalus Blade. On their own these also match lots of other items (`hype` finds Hyper Catalyst, Hyper
  Cleaver…), so now they go straight to the one you mean.

## 0.20.9

### Added
- **Search short names:** in Auction House and Bazaar searches, type a short name and SB-Rat searches for the
  item: `aotv` = Aspect of the Void, `aote`, `aotd`, `aots` (Halberd of the Shredded), `gs`, `sf`, `fot`, `fzs`,
  `ld`, `wcs`, `hpb`, `fpb`, `recomb`, `aow`, `ffd`, `godpot`, `gdrag` and more. Old names Hypixel changed work
  too ("daedalus axe" → Daedalus Blade, "ragnarock axe" → Ragnarock). "ench diamond" searches Enchanted
  Diamond. Works on the search sign (it shows "Searches for: …" before you press Done) and in `/ahs` and `/bz`
  (Tab offers the full name first). Add your own in Misc › Commands › Your search short names
  (`short = item name`).

## 0.20.8

### Added
- **Value list points at the items:** hover an item's line in the chest / backpack / sack value list and the
  slots it's in light up green. Lines also show how many there are when it's more than one
  ("Enchanted Diamond x5 1.2M").

## 0.20.7

### Added
- **Crystal Hollows treasure chests:** a chest you dig up glows green, with a line from your crosshair to it and
  its seconds left on top (dug chests vanish a minute after they appear). A HUD box shows the same countdown and
  how far away each one is. Only your own chests, not other players'. Settings: Mining › Crystal Hollows.
- **Bedrock warning (Crystal Hollows):** a title and sound when you get within 3 blocks of the bedrock border
  (the floor and outer walls), with the nearby bedrock outlined red. It warns again once you've moved away.

### Fixed
- **Three Weirdos pointed at the wrong chest:** the three stand two blocks apart, and SB-Rat took the first chest
  it found near the right one, which could be a neighbour's. It now takes the chest right beside them.
- **Creeper Beams was missing the middle beam:** the sea lantern the creeper stands on was left out, so the beam
  straight down through the creeper never showed (and its partner got paired wrongly). It now shows all four.
- **Solvers stay in their room:** the Creeper beams, the Weirdos chest, the Blaze order and the Tic Tac Toe move
  only show while you're in that puzzle's room, and only use things inside it (no more lines left up after you
  walk out, or picking up a creeper or blaze from the room next door).

## 0.20.6

### Fixed
- **Found secrets came back:** a secret's waypoint (and the route spots leading to it) now stays gone for the rest
  of the run. Before, if SB-Rat had to recognise a room again (broken walls from stonks and superbooms can make
  its re-check fail), every waypoint in it came back. Secrets are also caught more reliably: when Hypixel's
  "3/7 Secrets" goes up, the secret you're at is cleared even if the click or pickup wasn't noticed (a bat
  you shot counts from up to 24 blocks away).

## 0.20.5

### Added
- **/w for /warp:** on SkyBlock, `/w hub` warps you to the Hub (`/w <place>` = `/warp <place>`). A `/w` with a
  player and a message (`/w Steve hi`) is still Hypixel's private message. Your own `w = …` command alias wins
  if you have one. Setting: Misc › Commands & updates › /w for /warp.

## 0.20.4

### Changed
- **Salvage All adds what dungeon mobs actually drop:** drops come enchanted and reforged, so neither keeps an
  item out any more, and the 100k price limit is gone (Zombie and Skeleton Lord drops list higher than that).
  Still kept out: chest loot (Livid Dagger, Bonzo's Staff, Shadow Fury…), gear that isn't from dungeons (Arachne,
  Snow Suit, Glacite…, which Hypixel also lets you salvage), starred and locked items, and items that didn't drop
  in a run (no quality or floor tier: bought from an NPC or crafted) or that have a recombobulator, potato books,
  gemstones, dye or a skin. It only adds items; you press salvage.

### Fixed
- **Settings could be lost in a crash:** `config/sbrat.json` (which also holds your museum, accessory and White
  Gift data) is now saved to a temporary file first and then swapped in, so a crash or power cut mid-save can't
  leave it half-written. Each start that reads it fine also copies it to `sbrat.json.bak`; if it ever can't be
  read, it's kept as `sbrat.json.broken-…` and the backup is used instead of starting from scratch.

## 0.20.3

### Changed
- **"You were on this server … ago" no longer shows on private islands:** you keep going back to the same island,
  so it said so almost every time. It still shows everywhere else.

## 0.20.2

### Fixed
- **White Gifts showing up in random places:** gifts players give each other look just like the hidden ones, and
  any that stayed put for a second were saved for the whole year (your list had 43 spots for 20 gifts). Now a
  gift only shows while it sits on its own, away from piles of placed gifts and their "From:" / "To:" tags, for
  a few seconds. The old list of seen gifts is dropped, and a spot is only saved once Hypixel says
  "You found a White Gift!" there. The hidden gifts are in the same places every year, so the spots you've found
  show again (from anywhere on the island) next year.
- **Frozen treasure boxes flickering along the Glacial Cave's edges:** Hypixel's "Glacial Cave" area ends short of
  the cave walls, so the sidebar kept switching areas as you ran along them. Anywhere near a spot the sidebar
  called the cave now counts as the cave.

## 0.20.1

### Changed
- **Wiki lookups use the new Hypixel SkyBlock Wiki:** F4 on a hovered item and /wiki now open
  hypixelskyblock.minecraft.wiki, since the old wikis were discontinued. The "Official wiki" setting is gone.
  Links to the new wiki in chat aren't flagged by the scam warnings.

### Fixed
- **Salvage All added nothing:** dungeon mob drops come with a random reforge ("Fierce Skeleton Master
  Chestplate"), and Salvage All kept every reforged item out. Reforges no longer count. If nothing can be added,
  the message now says why the mob drops in your inventory were kept out (for example "2 enchanted, 1 starred").
- **Colour placeholders in /ahs and /bz autofill:** a few items in Hypixel's item list have names like
  "%%red%%Volcanic Rock". The placeholders are now removed everywhere SB-Rat shows item names.
- **Fire sale messages showed raw IDs** for pet skins ("PET_SKIN_ORCHID_MANTIS_PETAL"); they now read
  "Orchid Mantis Petal Pet Skin".

## 0.20.0

### Added
- **Salvage All button:** in the Blacksmith's Salvage Items menu (Dungeon Hub), a sign in the top-middle slot
  moves every common dungeon mob drop from your inventory into the menu, one item at a time. It only takes items
  Hypixel marks as salvageable mob drops (Zombie Soldier, Skeleton Grunt, Super Heavy and the like), never chest
  loot, and never starred, recombobulated, enchanted, reforged, potato-booked, locked or 100k+ items. You still
  press Hypixel's salvage button yourself. Click the sign again to stop. **Off by default:** one press makes
  several clicks, which Hypixel's rules may count as a macro, so turn it on at your own risk
  (Dungeons › Salvaging › Salvage All button).

## 0.19.0

### Added
- **Storage memory:** backpacks and ender chest pages are now remembered for each profile, even after you restart
  the game (saved in `config/sbrat/storage.json`, only on your computer). Hover a page in /storage or open the
  storage overview (Tools) to see what's inside without opening it. A page you've emptied is remembered as empty.
- **More events in /calendar:** beside Hypixel's calendar, a panel lists the Dark Auction, Jacob's Farming Contest
  and the Cult of the Fallen Star with how long until each and the time it starts. In a month's view, the days
  the Cult meets say so in their tooltip. Setting: Misc › Commands & updates › More events in /calendar.

## 0.18.6

### Fixed
- **Some White Gifts were never boxed:** any gift with ice next to it was taken for frozen treasure, and Jerry's
  Workshop is full of ice. Frozen treasure is now recognised exactly (the item sits inside the ice block two
  above its stand), so gifts on or beside ice show up again.
- **Gifts placed by players broke the White Gift finder:** a gift someone places for another player looks like a
  hidden White Gift and was remembered for the whole year (and counted, so you could reach "33 found").
  Placed gifts, recognised by their "From:" / "To:" tags, are skipped, and the ones already saved are cleared.
  A gift is now only remembered once it's still there a second later.
- **Frozen treasure boxes stayed after leaving the Glacial Cave:** they're now only shown while you're in it.

## 0.18.5

### Changed
- **Century Cake boxes no longer show through walls:** the boxes and their labels are hidden behind blocks, like
  real blocks, whatever the "through walls" waypoint setting is.

## 0.18.4

### Fixed
- **Century Cake boxes were all over the place:** Hypixel builds each cake from three invisible armor stands, and
  SB-Rat boxed every one of them, so boxes floated above and in front of the cakes. Each cake now gets one box over
  the 1×2 blocks it stands in, with its name (and time left) above it. Labels of neighbouring cakes alternate
  heights so a row of cakes stays readable.
- **Wrong cake names:** SB-Rat no longer tries to "learn" cakes from what you click, which could tag your own
  helmet or the cake next to the one you ate. The item list already knows every cake, and the bad entries are
  dropped from your settings.

## 0.18.3

### Fixed
- **Dungeon features didn't turn on (map, score, starred mobs, secret waypoints...):** Hypixel's sidebar now hides
  invisible "§" codes inside its lines ("The Catac§vombs (F5)"), so SB-Rat never saw the floor. Text is now cleaned
  the way Minecraft draws it, which also brings back the server id (so /locraw works again), the hidden
  www.hypixel.net footer and collapsed blank lines on SB-Rat's scoreboard.
- **Dungeon floor from chat:** the "entered The Catacombs" line is no longer forgotten when Hypixel moves you to the
  dungeon server a moment later.

## 0.18.2

### Fixed
- **White Gift finder boxed gifts in the Glacial Cave:** White Gifts frozen in the ice are frozen treasure, not one of
  the 20 hidden gifts, so they're no longer boxed as gifts.
- **Some White Gifts never showed:** Hypixel only sends nearby gifts, so each gift you've come across is now remembered
  for the rest of the SkyBlock year and keeps its box after you walk away (until you open it).

### Changed
- **Frozen treasure helper is more accurate:** it boxes the exact ice block each item is frozen in, names it from the
  item list (no more "Player Head") and colors it by rarity.

## 0.18.1

### Fixed
- **Century Cakes weren't boxed:** cakes are now found however Hypixel shows them (on an armor stand, an item
  display, an item frame or as a placed head), the island check no longer waits for /locraw, and the "Yum!" message
  is read more loosely. If a cake still isn't recognised, the one you right-click and eat is remembered from then on.

### Changed
- **White Gift finder:** a gift's box disappears as soon as you right-click it, and every gift comes back at the start
  of each new SkyBlock year.

## 0.18.0

### New
- **Item lock:** hover an item in any inventory and press **L**. A locked item can't be dropped or thrown out of a
  menu, and you can't click it into sell, salvage, auction, bazaar, shop, trade or museum menus (NPC shops too).
  A small padlock marks it. Press L again to unlock (Settings › Items).
- **Century Cakes:** on a private island, a green box around each Century Cake you can eat for its buff, and a red
  box with the time left while its 48-hour buff is still running (Settings › Misc › Buffs).
- **Waypoint beacon beams:** an optional beam over your own waypoints and another over chat waypoints, each with its
  own color (Settings › Misc › Waypoints).
- **More calendar events:** Dark Auction, Jacob's Farming Contest, Cult of the Fallen Star, Spooky Festival, Season
  of Jerry and the Mayor election now show in the calendar.
- **Dungeon reward chests:** the chest value box now also works in the end-of-run chests: what the contents are
  worth, what the chest costs to open and your profit or loss.
- **Dungeon chat:** a "Dungeon spam" filter (Settings › Chat › Spam filter) hides mob rare drops, Mort, buff
  pickups, "has obtained Superboom TNT", class ability and milestone lines, essence finds and searched chests, only
  while you're in a dungeon. Rare drop titles no longer pop up in dungeons (turn "Rare drop title in dungeons" back
  on in Settings › Chat).
- **Score and blood in party chat:** optionally say "270 score", "300 score" and "Blood done" in party chat when
  you're in a party (off by default, Settings › Dungeons › Alerts).

### Changed
- **Loadouts** is now the default inventory tab instead of Wardrobe (unless you had changed that tab).
- **Fishing hotspots** are a flat, glowing filled circle on the water.
- **Minion value** only counts the items the minion has made, not its upgrades, fuel or skin.
- **More accurate item values:** applied upgrades (enchantments, recombobulator, potato books, Art of War,
  Farming for Dummies, Jalapeño Book, Wood Singularity, Mana Disintegrators, Tuned Transmissions, dyes, power
  scrolls) count at roughly what they add when you sell, and nothing is valued below its NPC sell price. Unique
  gear in chests now includes its upgrades.
- **White Gift finder** only shows the 20 hidden White Gifts, with how many you've found (#/20), and hides each one
  once you've opened it.
- The blocky rat-head logo is back.

### Fixed
- **Dungeon features didn't work** (in solo runs too): Hypixel's new scoreboard icons hid where you were. Dungeons
  are now also recognised from /locraw and the "entered The Catacombs" message, which brings back the door
  highlights, mini-map, score, blood alerts, puzzle helpers and secret waypoints. The same fix covers the Carnival,
  Metal Detector, Titanium highlight and Crystal Hollows map.
- **Minecraft 26.3 crashed** with SB-Rat 0.17.0: a container-click hook matched a method 26.3 added. The build now
  checks for this.
- **/bz and /ahs autofill** suggested player names instead of items.
- **Recipe browser** showed "Head" instead of the item's name.
- **Hide www.hypixel.net** now also works on Hypixel's own sidebar, not just SB-Rat's.
- **Teleport preview** no longer flickers when you walk up a slab or stairs.
- **Dungeon mini-map** finds the map even if you moved it out of the last hotbar slot.

### Security
- **Your Hypixel API key can't leak through a redirect:** requests that carry it no longer follow redirects
  (before, a redirect from api.hypixel.net would have sent the key along to the new address).
- **Every download is HTTPS only and size-limited** while it downloads, not after.
- **Auto-update checks the build record itself:** a release is only installed if GitHub's signed record says it
  was built by this repository's release workflow from a version tag, for that exact file.
- **Jars with two `fabric.mod.json` files are refused** by the auto-updater and library updater.
- **Trapper hotkey** only ever sends Hypixel's `/chatprompt ... YES`, nothing else a chat message carries.
- The update message only links to this repository's releases page.
- Cache files can't be written outside `config/sbrat/cache/`, and are written safely (no half-written files).
- The API key file is readable only by you (macOS and Linux).
- Profile backend: no CORS (websites can't use it), refuses extra parameters, upstream redirects and huge
  replies, and sends strict security headers. Its tooling dependencies are patched.
- GitHub: CodeQL code scanning, dependency review on pull requests, Gradle wrapper validation, and
  Dependabot for Gradle and npm. Workflows no longer keep git credentials around.

## 0.17.0

### New
- **Minecraft 26.3:** SB-Rat now has a jar for Minecraft 26.3 as well as 26.2. The 26.3 build is new, so
  please report anything that doesn't work on it.
- **Every jar and release says its Minecraft version:** `sbrat-0.17.0-mc26.2.jar` and `sbrat-0.17.0-mc26.3.jar`,
  release titles like "SB-Rat v0.17.0 (MC 26.2, 26.3)", and the version at the bottom of the settings menu. Auto-update
  installs the jar for the Minecraft version you're playing on, and tells you if a release isn't built for it.
- **Library updates:** the auto-updater now also keeps Fabric API, Fabric Language Kotlin and Catharsis up to date,
  matched to the Minecraft version you're running. Updates come from Modrinth and are only installed once they're
  12 hours old, match Modrinth's SHA-512, are the right mod, and fit your game. They take effect next start.
  Turn it off in Settings › Misc › Commands & updates › Update Fabric API and libraries.

## 0.16.0

### New
- **Font picker** (Settings › General › Font): Minecraft, **Inter**, **Open Sans** or Unifont for all of the game's
  text. Symbols a font doesn't have (✯ ❤ ⚔…) still come from Minecraft's font, so Hypixel's icons keep working.
- **Compact tab list** on SkyBlock: Hypixel's columns without the blank rows, player heads, ping bars and advert
  lines, in one tidy panel (Settings › HUD).
- **Inventory tabs are customisable:** put them below, above, or down the left or right side of the inventory, in
  small, normal or large (Settings › Items). They keep clear of the search bar, and the chest value box moves to
  the other side when the tabs are on the right.

### Fixed
- HUD boxes (including the custom scoreboard) hide while you hold Tab, so they no longer overlap the tab list.

### Changed
- HUD boxes, the chest value box and the bazaar hint use the same clean, flat style as the menu: a hairline border,
  a thin accent edge and a simple line under the title instead of the glow and gradients.

## 0.15.3

### Fixed
- When bazaar prices hadn't loaded, `/sbr price` told you to run `/sbrat refresh`, which no longer exists. It now
  points to Refresh data in Tools.
- Item customisation could, in a rare case, switch itself off if two threads read an item's real name at the same
  time.

### Changed
- Friendlier wording in chat messages, the README and the website (fewer robotic dashes, plainer sentences).

## 0.15.2

### Changed
- **Cleaner, more professional settings menu:** a flat window with hairline borders instead of the purple glow and
  gradients, a plain "SB-Rat | Settings" header, normal-size page titles, quiet grey section labels, a simple
  sidebar highlight, outlined buttons (only Done is filled) and flatter toggles. The tab, item and list editors match.

## 0.15.1

### Changed
- **Easier-to-read settings menu:** every option shows what it does right under its name (the full text is in the
  footer when you hover), faint lines separate the rows, and the window is bigger on large screens. Buttons keep
  their size, the footer hint and the author credit no longer get cut off, and the General page's intro is one line.

## 0.15.0

### New
- **F7 / M7 role helper:** a HUD box with what your class does now and next using the standard (ADG) roles —
  crystals in Maxor, Storm's pads and aggro, your terminals, devices and levers in each Goldor section, then Necron —
  plus a timer since the phase started. Your class comes from the tab list and the phase from the boss's lines.
  Your party's calls always come first (Settings › Dungeons › F7 / M7 roles).

## 0.14.6

### Changed
- The inventory search bar now says **"Search or do maths"**.

## 0.14.5

### Changed
- **Potion effects are hidden next to the inventory** on SkyBlock (all those SkyBlock effects cluttered it). Turn
  "Hide potion effects" off in Settings › Items to see them again.

## 0.14.4

### Fixed
- **Inventory search bar is centred** on the inventory (it sat about 7 pixels to the left) with a small gap above
  it, and it follows the inventory when the recipe book slides it over.
- On small screens, where the search bar goes under the inventory, the inventory tabs move below it instead of
  overlapping it.

## 0.14.3

### New
- **"Press Shift for more info"** at the bottom of item tooltips, only when holding Shift really shows more for that
  item (price details, value breakdown, missing enchants, when you got it, craft cost). Turn it off in
  Settings › Prices.

## 0.14.2

### New
- **No trapper blindness:** on the Farming Islands the dark blindness fog is hidden so you can still see your
  animal (Settings › Skills › Farming, on by default). Only the look changes; the effect itself stays.

## 0.14.1

### New
- **Zoom:** hold **V** (rebind in Controls › SB-Rat) to zoom in; scroll while zoomed to zoom further or less
  (1.5× to 50×). It eases in and out and the mouse slows down while zoomed. Settings › Misc › Zoom sets the
  starting level (2× to 10×) and can make V a toggle instead.

## 0.14.0

### New
- **Trapper helper** (Mushroom Desert): when Trevor offers a quest, press **J** (rebind in Controls › SB-Rat) to
  accept it. Then one waypoint shows the area your animal is in until the quest ends, and the animal glows through
  walls in its rarity's color. You still chase and kill it yourself.
- A short how-to the first time SB-Rat runs, with an [Open SB-Rat] button.

### Fixed
- **HUD boxes no longer overlap:** boxes you haven't moved yourself are laid out so they never cover each other
  (several shared the same default spot). The HUD editor shows the same layout.
- **Chat and the tab list draw over HUD boxes** instead of under them.
- **Item tooltips are always on top:** the chest value box, inventory tabs, solver highlights and the bazaar and
  sign hints are drawn under the tooltip you're reading instead of over it.


### New
- **Teleport preview:** holding the Aspect of the End or Void, a Wither Impact blade or any item that teleports
  you a set distance, a thin line runs out to where you'd land and that block is shown see-through. It counts
  Transmission Tuners and stops short of walls like the teleport does. Purple by default; pick another color, or
  turn on "matches the item" to use the item's rarity color (Settings › Items).

## 0.13.0

### New
- **Tools page:** `/sbr` now opens on Tools — storage, recipes, waypoints, Party Panel, inventory tabs, item
  customisation, and the lists (museum donations, missing accessories, hunting guide, bazaar flips, mayor,
  calendar). Update check, data refresh, website and Discord are there too.
- **Item customisation** (Tools): pick an item from your hotbar or armor and give it a name (& for colors), another
  item's look, an armor dye, an armor trim or a glint. Only you see it; the item itself never changes.
- **Inventory tabs are editable:** right-click any tab under an inventory (or Tools › Inventory tabs) to change its
  name, command and icon, reorder, add or delete tabs.
- **Themes:** Original (the current look), Ocean, Forest, Ember, Rose and Mono, in Settings › General.
- **Highlight colors:** choose the color of starred mobs, wither and blood doors, the etherwarp target, fairy
  souls, pests, your slayer boss and the placement preview (click the swatch to change, right-click to reset).
- **Placement preview:** on your island and in the Garden, see where the Builder's Wand, Builder's Ruler (red:
  what it removes while sneaking) and Infinidirt Wand will put blocks.

### Changed
- Fewer commands: everything the Tools page opens lost its own `/sbr` command (`storage`, `recipes`, `recipe`,
  `waypoints`, `waypoint`, `museum`, `accessories`, `secrets`, `hunting`, `souls`, `mayor`, `calendar`, `bzflips`,
  `update`, `refresh`). `/sbr hud`, `/sbr party`, `/sbr help`, `/sbr price`, `/sbr sendcoords`, `/pv`, `/bz`, `/ahs`
  and the rest stay.
- The "P skips Minecraft's Social Interactions" setting is now called **Party Panel**.


### New
- **Dungeon secret waypoints:** SB-Rat recognises the room you're in from its blocks (every room, in every
  rotation) and boxes its secrets — chests, items, bats, wither essence and redstone keys — plus the spots that
  lead to them (superbooms, stonks, entrances, levers). A secret goes once you open it, pick it up or kill its bat,
  and every secret goes when the action bar says the room is done. `/sbr secrets` names the room and what's left.
  The room data comes from Skyblocker and is downloaded once (about 16 MB), each file checked against a pinned
  SHA-256; it isn't bundled in the jar.
- **Carnival Fruit Digging solver:** reads every clue (Mines, Treasure, Anchor) and every fruit that shows up,
  works out how likely each square is to hold each fruit or a bomb, and boxes the best square to dig with the
  shovel mode to use. A HUD shows the suggestion, digs used and the best fruit still in the ground.
- **Shard prices:** in the Hunting Box and Attribute Menu, each shard shows what the ones you own are worth and
  what the next level and the max level would cost; the Hunting Box gets a total value box.


### New
- **Recipe browser:** `/sbr recipes [search]` lets you search every item, see its recipe with what each ingredient
  costs, and click an ingredient to see its recipe in turn.
- **Museum helper:** look through your museum's pages once; items you haven't donated get a "Not in your museum
  yet" line wherever you see them, finished categories turn green, and `/sbr museum` lists the cheapest donations.
- **Anvil helper:** with one item in the anvil, the items in your inventory it combines with light up; two books
  that won't combine mark the result red.
- **Dojo:** helpers for every test — Force (timers, minus-point zombies glow red), Stamina (holes in the walls),
  Mastery (countdown on each block, a line to the next), Swiftness (the newest block), Control (where to aim) and
  Tenacity (where each fireball lands).
- **Faction quests HUD** on the Crimson Isle, read from the tab list.
- **Carnival:** Zombie Shootout zombies glow by how many points they're worth with a timer over each, and the lit
  lamp is boxed with its countdown; in Catch a Fish the yellow fish glow.
- **Fishing bait:** a warning when your bait changes or runs out (and, if you turn it on, when you cast without
  bait); your bait and how many are left on the fishing HUD.
- **Thunder sparks** on the Crimson Isle are boxed so you don't lose them in the lava.

## 0.10.0

### New
- **Storage overlay:** `/sbr storage` shows every backpack and ender chest page you've opened this session on one
  screen, with search.
- **Craft cost:** with Shift, a craftable item shows what its ingredients cost and whether crafting beats buying.
  `/sbr recipe <item>` lists the recipe with prices (recipes from the NotEnoughUpdates repo).
- **Accessory helper:** open your Accessory Bag once, then `/sbr accessories` lists the cheapest accessories you're
  still missing (skipping lower tiers of ones you have).
- **Diana next-burrow guess:** after digging a burrow, use your Ancestral Spade — where its echo line crosses the
  dust trail is marked as the likely next burrow.
- **Crop milestone ETA:** open Crop Milestones once and the farming HUD shows how long until the next tier of the
  crop your tool farms.
- **Shard tracker:** shards you capture this session, with their bazaar value, on the hunting HUD.
- **Crimson Isle miniboss timers:** a HUD with how long ago each miniboss went down.
- **Dojo Discipline:** the zombie matching the sword you hold glows in that sword's color.

### Removed
- The Status HUD box (area, purse, bank, bits, server); the scoreboard already shows all of it.
- The old "classic" settings screen, and with it the bundled YACL library (smaller jar). Everything is in the
  normal SB-Rat settings (R or `/sbr`).

## 0.9.0

### New
- **Hunting** (Moonglade Marsh, Torrhus Canyon, Safari):
  - **Hunted creature glow:** Hideonleaf, Shellwise, Coralot, Hideonsun, Blue Jay, Hideonfloor, Bloodbat and
    Sparkling critters glow in their own color, through walls.
  - **Hunting HUD:** the creatures near you with their distance and shard price, plus your lasso's reel timer.
  - **Lasso reel alert:** title and sound the moment you can reel.
  - A line to the nearest huntable creature.
  - `/sbr hunting`: the guide — every creature, where it lives, what it looks like and its shard price.
- **Dungeon score estimate** with S (270) and S+ (300) alerts.
- **Slayer:** RNG meter on the HUD and the Voidgloom laser phase timer.
- **Mining event** (Goblin Raid, Raffle…) on the powder HUD, and the **next visitor** time on the farming HUD.
- **Griffin burrow waypoints** (Diana) from the burrows' particles.
- **Booster Cookie warning** when it isn't active or has under a day left.
- **Bazaar sell hint:** on a product page, how many you carry and how much more a sell offer gets than selling now.
- **Kuudra:** supply / fuel cell spots, ballista build spots, safe spots and pearl spots (positions from
  Skyblocker, LGPL-3.0), and a DANGER title when the floor under you turns colored.
- **Fossil Excavator solver:** the chance of fossil under each covered tile, from what you've dug, and the best tile
  to dig next (every fossil, every way it can face, every position).
- **Mining alerts:** titles for a Glacite Mineshaft portal, a Suspicious Scrap, Golden and Diamond Goblins, and
  worm spawns (counted on the powder HUD in the Crystal Hollows).
- **Fishing hotspots:** a ring on the water and the buff for each hotspot nearby.
- **Recently visited server note:** "You were on this server 12 minutes ago."
- **Titanium glow:** titanium glows green while you have a titanium commission for the area you're in
  ("Royal Mines Titanium" in the Royal Mines, "Titanium Miner" anywhere in the Dwarven Mines).
- **Metal detector helper** (Mines of Divan): stand still a few times while it reads a distance; SB-Rat narrows it
  to the treasure chest and marks it.
- **Wishing compass solver:** use it twice from spots 8+ blocks apart; SB-Rat marks where the trails cross.
- **Chocolate Factory:** the best-value rabbit to upgrade (green if affordable) and stray rabbits to click.
- **Crop milestone numbers** in the Crop Milestones menu.
- **The Rift:** Enigma Soul finder (off by default; positions from Skyblocker, LGPL-3.0) and Stillgore Château
  effigies you still need to break.
- **Mineshaft corpses glow** by type (Lapis, Umber, Tungsten, Vanguard).
- **Chat peek:** hold Z (rebindable) to see the whole chat without opening it.
- **Hide damage numbers** option (the floating ✧12,345✧ splashes).
- **Storage preview:** in /storage, hover a backpack or ender chest page to see what's inside.
- **24h price trend** in auction details (▲ / ▼ percent).
- **Chat filters:** boss dialogue, fire sale reminders, and other players' death messages (all off by default).
- **Drop protection:** Q or throwing an item worth 1M+ (you pick the limit), or a Legendary+ with no price,
  does nothing unless you hold Alt.
- **Quick-nav tabs** under every inventory: one click for SkyBlock Menu, Bazaar, Auction House, Storage, Pets,
  Wardrobe, Sacks, Skills, Collections (edit the list in Settings › Items).
- **Sign calculator:** type maths on a sign (custom amounts, prices) and see the answer above it.
- **Diana tracker:** burrows, every mythological mob, coins, mobs since your last Inquisitor, and a big
  Inquisitor alert (optionally post your coordinates in party chat).
- **Blaze slayer fire pillar countdown** on the slayer HUD, with a title at 3 seconds.
- **Commission mobs glow** (Goblins, Ice Walkers, Treasure Hoarders… whatever your commissions ask for).
- **Mob highlights:** mobs glow by the name over their head — Zealots, Special Zealots, Arachne's Keepers,
  Corleone and more by default, and any names you add.
- **Quiver warning** at 50 and 10 arrows, and when it's empty.
- **Coins per Bit / Copper / Mote / Gem / North Star** in shop tooltips.
- **Bazaar orders:** filled ones green, outbid or undercut ones red. **Your auctions:** sold green, expired red.
- **Slayer HUD** shows the boss's health.
- **Garden:** new visitor alert, Jacob's contest timer on the farming HUD, and a reminder 2 minutes before.
- **Fishing tracker** shows how many sea creatures are alive near you (Hypixel caps it).
- **Dungeon death counter:** team deaths so far and roughly what they cost in score.
- `ROADMAP.md`: what other SkyBlock mods offer and what's next for SB-Rat.
- **Powder tracker** (mining): Mithril, Gemstone and Glacite powder, gained this session and per hour.
- **Skill tracker:** now says how long until your next level, for every skill.
- **Price tooltips:** an "NPC pays more" tip when selling to an NPC beats the bazaar and auction house, and
  (with Shift) when you got the item.

### Fixed
- `/bz` and `/ahs` Tab completion showed player names from Hypixel; now it only offers items.
- The inventory search bar's hint no longer runs past the bar; it shortens to fit.

## 0.8.0

### New
- **Solvers.** They only highlight and show answers; you still click everything yourself.
  - **Experimentation table:**
    - **Chronomatron:** remembers the color chain and highlights the next color.
    - **Ultrasequencer:** remembers every number, shows them again once they're hidden, and
      highlights the next one.
    - **Superpairs:** every card you've flipped is shown again once it's turned back over. Known
      pairs are yellow, and the partner of the card that's up is green.
  - **Dungeon puzzles:**
    - **Three Weirdos:** the reward chest is outlined and the right NPC's line turns green.
    - **Trivia:** the right answer is green and the wrong ones are crossed out.
    - **Blaze:** the next blaze is shown, with a line to the one after.
    - **Creeper Beams:** lantern pairs, each pair in its own color.
    - **Tic Tac Toe:** your best move is highlighted.
    - **Ice Fill:** the path over every ice square on all three floors.
    - **Ice Path (silverfish):** the stops the silverfish must slide through to reach the exit.
    - **Boulder:** the way through the boulders and the next button to press.
    - **Teleport Maze:** used pads turn red; the last pad left is marked green with a line to it.
    - **Water Board:** each lever shows CLICK, WAIT or a countdown, with a line to the next one. The lever
      timings were measured by the Skyblocker team (LGPL-3.0, see THIRD_PARTY_NOTICES.md).
  - **Floor 7 terminals:** click in order, starts with, select color, correct panes, same color
    (clicks per pane: + is left, − is right) and melody.
  - **Floor 7 devices:** Simon Says (the next buttons), Lights On (levers to flip) and Arrow Align
    (clicks per frame).
  - **Dungeon chest profit** in Croesus and in end-of-run chests. It shows what each chest is worth
    after its cost; the best is outlined green and a second one yellow when it's worth more than the key.
  - **Dwarven Mines:** Puzzler (highlights the right block) and Fetchur (shows the item he wants).
- **Dungeons:** blood room alerts (all mobs spawned / blood done) and a Livid finder for F5/M5.
- **Slayer:**
  - A HUD with your quest, progress, kills, average and best kill time, bosses and XP per hour, and
    XP to the next level.
  - Boss spawn and miniboss alerts, an outline on your own boss, and the kill time in chat.
  - Boss mechanics: Voidgloom beacons, Inferno attunement, and Bloodfiend twinclaws, mania and stake.
- **Fishing:**
  - Alerts for rare sea creatures; you pick the lowest rarity, Legendary by default.
  - A double hook alert.
  - After each catch, **"You caught 2× Raw Salmon"** in the item's rarity color.
  - A tracker HUD: sea creatures caught and per hour, time and catches since each rare one, and
    trophy fish by tier.
- **Farming (Garden):**
  - A HUD with blocks per second, crops per minute from your tool's counter, pests and visitors.
  - Pest outlines and pest spawn alerts.
  - A visitor's request cost and coins per copper, on the Accept Offer button.
- **Foraging:** a HUD with trees felled, trees per hour, the last tree and your last sweep.
- **R** opens SB-Rat's settings (rebind it in Controls).
- **Chat channel stays right:** every time you join, SB-Rat checks you're back in the channel you last
  used (e.g. guild), and the channel buttons show the real one.
- **P only opens the party panel:** Minecraft's Social Interactions screen no longer opens on the same key.
- `/sbr souls on` / `/sbr souls off`.
- New **Solvers** and **Skills** settings pages.

### Changed
- **Bolder look:**
  - HUD boxes have a purple-to-teal accent bar, a soft glowing border and a tinted title band.
  - The settings window has a gradient header, a bigger logo, bolder categories and headings.
- Starred mob outlines no longer show through walls (the setting is gone).
- The fairy soul finder is now **off by default** (turn it on in Settings › Islands or with
  `/sbr souls on`).

## 0.7.0

### New
- **Jerry's Workshop:**
  - **Rare sea creature popup:** a big title and sound when a Reindrake, Yeti or Nutcracker
    appears, including the lobby-wide Reindrake announcement.
  - **Frozen treasure helper:** items frozen in the Glacial Cave's ice are outlined with their name,
    so you know which ice to break. They disappear once taken.
  - **Gift finder:** gifts lying around the island are outlined.
- **Fairy soul finder:**
  - Waypoints to every fairy soul you haven't found on the island you're on. The nearest few are
    labelled; the rest are dots.
  - When Hypixel says you found a soul, or that you already had it, the nearest one is ticked off
    and remembered.
  - `/sbr souls` shows your count; `/sbr souls markall` and `/sbr souls reset` fix up an island.
  - Soul positions come from the NotEnoughUpdates repo.
- New **Islands** settings category for these.
- SB-Rat now asks Hypixel which island you're on (`/locraw`, once per server, reply hidden), like
  other SkyBlock mods, so per-island features know exactly where you are.

### Removed
- Commands `/sbr copy`, `/sbr mark`, `/sbr marks`, `/rboop`, `/sbr calc`, `/sbr classic` and
  `/sbr config` (`/sbr` alone opens settings).
  - Ctrl+click to copy a chat message still works.
  - The calculator still lives in the inventory search bar.
- Marked players (the ★ in chat and the outline), since players can no longer be marked.

### Changed
- SB-Rat is now credited to **TheRatManPart2**.
- **Discord:** our server ([discord.gg/PCD9daTxdC](https://discord.gg/PCD9daTxdC)) is linked from Settings ›
  General, the end of `/sbr help`, Mod Menu, the README and the website.

## 0.6.0

### New
- **Cooldowns on items:** a countdown number on the item itself, red → orange → yellow as it gets
  close, then a green **R** when the ability is ready. Pickaxes and drills share the pickaxe ability.
- **Search & calculator bar** above every chest and inventory.
  - Type to dim everything that doesn't match (name or lore); the search carries over to the next
    chest you open.
  - Type maths (`1.5m*64 - 20k`) to see the answer; Enter copies it.
  - Ctrl+F jumps to the bar.
- **Party panel (press P, or `/sbr party`):**
  - Everyone in your party with a green / red online dot and their role (★ leader, ◆ moderator).
  - **Transfer**, **Promote/Demote** and **Kick** buttons for each member.
  - **Warp**, **Kick offline**, **Party chat**, **All chat**, **Leave** and **Disband** (click twice).
  - An **Invite** box.
  - It reads `/party list` quietly when it opens and refreshes when the party changes.
  - P replaces Minecraft's Social Interactions screen; rebind it in Controls › SB-Rat if you want
    that back.
- **`/pd`** runs `/party disband`.
- **`/bz` and `/ahs` autofill:** start typing an item and press **Tab** for matching names. `/bz`
  only suggests things sold on the bazaar; `/ahs` suggests any item. The command still goes to
  Hypixel as typed.
- **More accurate item prices:** a new **Est. value** line adds what's on the item to its lowest
  BIN, each at current bazaar/AH prices:
  - enchantment books, Recombobulator, Hot/Fuming Potato Books, Art of War/Peace
  - gemstones, master stars, ability scrolls, dye, and more
  - Hold **Shift** for the breakdown. Lowest BINs now refresh every 5 minutes (was 10).
  - Not counted (no public price data): regular dungeon-star essence, reforges, skins.
- **Missing enchants:** hold **Shift** over a weapon, tool or armor piece to see which enchants it
  could still get. It skips ones blocked by an enchant it already has (Sharpness/Smite/Bane...) and
  folds every ultimate into one entry. The enchant data comes from the NotEnoughUpdates repo.
- **Etherwarp target:** while sneaking with an Etherwarp item (Aspect of the Void with the Etherwarp
  Merger, or an Etherwarp Conduit), the block you'd land on is outlined. It's **purple** if you can
  land there and **red** if you can't (no room to stand on top). The range counts Tuned
  Transmissions.
- **Dungeon door highlights:** wither doors in black, the blood door in red, and either one in
  green once your team has its key. A door's highlight disappears as soon as it's opened.
- **HUD editor:** hold **Delete** (or Backspace) and click a box to turn it off; **Ctrl+Z** brings
  it back.
- **Commissions as `#/#`:** a setting to show `157/350` instead of `45%`. SB-Rat learns each
  commission's amount the first time you open the Commissions menu (it remembers them).

### Changed
- **HUD boxes stay where you put them:**
  - A box remembers which screen edge it's placed against (right side, or near the bottom).
  - When it changes size it grows away from that edge, and goes back to the same spot when it
    shrinks. This stops the scoreboard drifting as lines and values change.
  - Positions saved by older versions are converted automatically.
  - The scoreboard's default spot has a fixed top instead of re-centring on every new line.
- **Waypoint labels** are one steady, readable size at every distance (like a name tag a few blocks
  away). They no longer shrink up close. The size slider still works.
- **Dwarven Mines waypoints:** every commission area is always shown in **yellow**. The areas your
  current commissions need are **green**, and so are the Emissaries when you have one to claim.
- **Commission tracker fixed and more accurate:**
  - Completed commissions are counted again. SB-Rat was looking for the wrong chat wording; it now
    matches Hypixel's real "*Name* Commission Complete! Visit the King…" message.
  - A finished commission shows **DONE** (and its waypoint updates) the moment that message
    arrives, instead of waiting for the tab list.
  - Each completion is counted exactly once, whether chat or the tab list reports it first.
  - The box only shows on mining islands, and an old list is cleared instead of showing stale numbers.
  - `100%` counts as done; counts like `120/250` are read correctly.

## 0.5.0

### New
- **Dungeon mini-map:** Hypixel's dungeon map, always on your HUD (rooms, doors, every player's
  marker). Move and resize it in the HUD editor. Settings › Dungeons.
- **Starred mob highlighting:** starred (✯) dungeon mobs get an outline, through walls by default.
- **Crystal Hollows mini-map:**
  - Shows the five zones, your position and facing, and your chat and saved waypoints.
  - Remembers places you've found in this lobby: Jungle Temple, Mines of Divan, Goblin Queen's Den,
    Lost Precursor City, Khazad-dûm, Fairy Grotto, Dragon's Lair, Odawa and King Yolkar.
  - Found places also get a marker in the world.
- **Catharsis built in:** SB-Rat now bundles Catharsis (MIT, by Meowdding) and Fabric Language Kotlin,
  so SkyBlock texture packs that need Catharsis work without installing anything else. The bundled
  files are the exact ones published on Modrinth; the build checks their SHA-512 and fails on any
  mismatch. If you already have newer versions installed, Fabric uses yours. Licences in
  `THIRD_PARTY_NOTICES.md`.

### Fixed
- **Waypoints were slightly off:**
  - Labels now sit just above their box at any distance (they used to float higher the further
    away you were).
  - Everything in the world is now drawn every frame instead of every tick, so outlines on moving
    mobs and players no longer trail behind.
- **Mining waypoints:**
  - Commission areas and gemstone spots are approximate, so they're now markers instead of
    pretend-exact block boxes.
  - Emissaries are outlined on the actual NPC (with its real name) when it's nearby.

## 0.4.0

### New
- **Waypoint manager** (`/sbr waypoints`, or Settings › Misc › Manage waypoints).
  - **Chat tab:** every coordinate posted in chat, with who posted it and the text next to it
    ("Bob · Inquisitor here!"), distance and age. Click a row to hide or show it, ★ to keep it as a
    saved waypoint, ✕ to delete it, or Clear all.
  - **Saved tab:** your own waypoints on this island. Add one by name at your position ("Here") or at
    typed X / Y / Z, and delete any.
- **Smart chat waypoints:**
  - Pick which chats count: all chat, party, guild, co-op, private.
  - Optional "only if it mentions" keywords (e.g. `inquis, corpse`).
  - The same spot posted twice updates one entry instead of stacking.
  - Only shown on the island where it was posted, and removed once you reach it.
  - Adjustable lifetime (default 3 minutes).
- **Party commands:** when someone in your party types `!pt` (or `!PT`, `!ptme`, `!transfer`...) the
  party is transferred to them; `!w` (or `!W`, `!warp`, `!pw`...) runs `/party warp`. Party chat only,
  never your own messages, and the whole message has to be the command. Toggles in Settings › Chat ›
  Party commands.

### Changed
- **`/pt` is Hypixel's playtime command again.** The old `/pt = party transfer` alias is removed,
  including from existing settings.
- Auto tip no longer has an interval setting: it's always every 15 minutes, lined up with booster waves.
- The Dwarven Village emissaries are labelled "Dwarven Village (west)" and "(east)" (one was wrongly
  called "Forge").

## 0.3.1

### Changed
- Scrollable tooltips no longer add "Scroll to read more", "▲ N above", "▼ N below" or "— end —"
  lines; the tooltip shows only the item's own text (name pinned on top), with more room for it.
- Removed the "open /calendar for more" line from the events box and the "scroll for more" note in
  the list editor.

## 0.3.0

### Fixed
- **Chat filters now actually hide messages in game.** Fabric decides whether to show a message
  before mods get to edit it, and SB-Rat was deciding too late — so spam filters, custom filters,
  chat rules that hide, and tip-reply hiding did nothing on a real server. They work now, whichever
  order Fabric uses.
- **Ability damage** messages like "Your Implosion hit 1 enemy for 188,887.4 damage." are hidden
  (any ability, any numbers, singular or plural). Chat › Spam filter › Ability damage.
- **Balance display:** money that Hypixel splits across the scoreboard's two halves is joined back
  together, so the purse shows as `12.35M` instead of raw digits; rounding never shows `1000K`
  (it's `1M`); the Status box also shows your **bank** from the tab list.
- **www.hypixel.net** footer: recognised in any spelling, and Hypixel's own sidebar can no longer
  show through behind SB-Rat's.

### New
- **Automatic updates.** New releases are downloaded, verified and installed when you close the
  game. A release is only installed if it's at least 12 hours old, comes from this repository's
  GitHub releases over HTTPS, matches its published SHA-256, has GitHub's build-provenance record
  (built by this repo's release workflow, not uploaded by hand), and really is SB-Rat with the
  version it claims. Turn it off in Misc › Commands & updates. You'll see "Updated to X" once after.
- **Waypoint labels** are bigger and shrink as you walk up to them; size slider in Misc › Waypoints.

## 0.2.0

### New
- **New settings screen.** Compact dark window with categories on the left (General, Prices, Items,
  Chat, HUD, Mining, Misc), instant search (just start typing), toggle pills and sliders, a footer
  that explains whatever you hover, and right-click to reset any option. Sub-options fade while
  their master switch is off. The old screen is still there under General › Classic settings.
- **`/sbr`** works exactly like `/sbrat` (every subcommand).
- **Custom scoreboard.** SB-Rat's own sidebar: movable and scalable in the HUD editor, money shown
  as K / M / B / T, the `www.hypixel.net` footer dropped, and blank lines collapsed. Hides the vanilla
  sidebar while it's showing (optional).
- **Commission tracker.** HUD with each commission's progress bar and how many you've finished this
  session, plus a "Commission done!" alert.
- **Dwarven Mines waypoints.** The areas your active commissions need, the Emissaries once one is
  done, and (optional) Glacite Tunnels gemstone spots.
- **Cooldown tracker.** HUD list of item and pickaxe ability cooldowns with progress bars and a
  "ready!" alert.
- **Chat channel buttons.** All / Party / Guild / Co-op / Officer buttons above the chat box, and a
  colored tag in front of party, guild, co-op, officer and private messages.
- **Auction details.** Median price, sales per day and 2nd-lowest BIN (Coflnet), and resale profit
  after AH tax when you hover a listing. Shown in the auction house, or anywhere while holding Shift.
- **Bazaar details.** Spread, order-flip profit after tax, weekly volume and order counts — in
  bazaar menus (even on menu items without an ID), or anywhere while holding Shift.
- `/sbr debug` shows what SB-Rat reads from the scoreboard and tab list.
- Mascot icon in Mod Menu.

### Changed
- Money everywhere uses **K / M / B / T** (e.g. `12.3K`, `4.56M`, `1.2B`) instead of a lowercase k.
- Scrollable tooltips: the item name stays pinned at the top, "▲ N above / ▼ N below" shows what's
  hidden, and Shift scrolls 5 lines at a time.
- Auto tip: every 15 minutes by default (the minimum — boosters come in 15-minute waves) and lined
  up with the waves (:00 / :15 / :30 / :45) so each new booster is caught.
- HUD boxes have a cleaner rounded look with an accent edge.

### Build
- Version 0.2.0, contact links and icon in the mod metadata, licence inside the jar.
- Reproducible jars, SHA-256 checksums, and a tag-triggered release workflow with signed build
  provenance, so anyone can verify an official download.

## 0.1.0

- First release: price tooltips, chest value, chat filters and rules, HUD widgets and editor,
  waypoints, profile viewer, calendar and events, update checker, scam warnings, Ctrl+click copy,
  scrollable tooltips, auto tip.
