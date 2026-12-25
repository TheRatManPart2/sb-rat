# UI versions

Ten design mockups for SB-Rat's screens. In the end the mod kept its own layout, cleaned up, so none of these are in it. The numbers and players are sample data and the game world is drawn, not a Hypixel screenshot.

**Top pick: [Tiles](09-tiles.jpg).** Runner-up: [Blackstone](06-blackstone.jpg).

![All ten versions](00-all-versions.jpg)

| | Version | What it's like | Screens |
|---|---|---|---|
| 1 | [Container](01-container.jpg) | The light grey panel every Minecraft inventory uses. Creative-inventory tabs, slots and stone buttons, so it looks like part of the game. | [Settings](screens/01-container-settings.webp), [HUD](screens/01-container-hud.webp), [Profile](screens/01-container-profile.webp), [Party](screens/01-container-party.webp), [Storage](screens/01-container-storage.webp), [Crafting](screens/01-container-craft.webp) |
| 2 | [Chest menu](02-chest-menu.jpg) | Laid out like SkyBlock’s own menus, on a dark pack. Settings are items in a chest. Green dye is on, grey dye is off, and the tooltip explains the rest. | [Settings](screens/02-chest-menu-settings.webp), [HUD](screens/02-chest-menu-hud.webp), [Profile](screens/02-chest-menu-profile.webp), [Party](screens/02-chest-menu-party.webp), [Storage](screens/02-chest-menu-storage.webp), [Crafting](screens/02-chest-menu-craft.webp) |
| 3 | [Options screen](03-options-screen.jpg) | Built like Minecraft’s own Options menu. Tabs on top, two columns of wide buttons, Done at the bottom. Nothing new to learn. | [Settings](screens/03-options-screen-settings.webp), [HUD](screens/03-options-screen-hud.webp), [Profile](screens/03-options-screen-profile.webp), [Party](screens/03-options-screen-party.webp), [Storage](screens/03-options-screen-storage.webp), [Crafting](screens/03-options-screen-craft.webp) |
| 4 | [Columns](04-columns.jpg) | Every category open at once, in columns you can drag. The classic PvP client layout. One look shows everything that is on, and there are no pages to click through. | [Settings](screens/04-columns-settings.webp), [HUD](screens/04-columns-hud.webp), [Profile](screens/04-columns-profile.webp), [Party](screens/04-columns-party.webp), [Storage](screens/04-columns-storage.webp), [Crafting](screens/04-columns-craft.webp) |
| 5 | [Handbook](05-handbook.jpg) | An open book you flip through, one chapter per category. Reads like a guide, not a control panel. Best for people who are new to the mod. | [Settings](screens/05-handbook-settings.webp), [HUD](screens/05-handbook-hud.webp), [Profile](screens/05-handbook-profile.webp), [Party](screens/05-handbook-party.webp), [Storage](screens/05-handbook-storage.webp), [Crafting](screens/05-handbook-craft.webp) |
| 6 | [Blackstone](06-blackstone.jpg) | Carved dark stone with gold trim, like a dungeon door. Heavy and atmospheric. A glowing amber stud means a setting is on. | [Settings](screens/06-blackstone-settings.webp), [HUD](screens/06-blackstone-hud.webp), [Profile](screens/06-blackstone-profile.webp), [Party](screens/06-blackstone-party.webp), [Storage](screens/06-blackstone-storage.webp), [Crafting](screens/06-blackstone-craft.webp) |
| 7 | [Workshop](07-workshop.jpg) | Spruce boards, oak signs and real levers. Warm and hand-built, like a menu you made in your own base. Flip the lever to switch a setting. | [Settings](screens/07-workshop-settings.webp), [HUD](screens/07-workshop-hud.webp), [Profile](screens/07-workshop-profile.webp), [Party](screens/07-workshop-party.webp), [Storage](screens/07-workshop-storage.webp), [Crafting](screens/07-workshop-craft.webp) |
| 8 | [Readout](08-readout.jpg) | Plain text straight on the game, like the F3 screen. No panels at all. It is the fastest to read, works from the keyboard, and hides the least of the game. | [Settings](screens/08-readout-settings.webp), [HUD](screens/08-readout-hud.webp), [Profile](screens/08-readout-profile.webp), [Party](screens/08-readout-party.webp), [Storage](screens/08-readout-storage.webp), [Crafting](screens/08-readout-craft.webp) |
| 9 | [Tiles](09-tiles.jpg) | Your favourite from round one, reworked. Same big tiles, dark blue and peach. Now with pixel-cut corners, real item icons, player skins, and tiles that dim when they are off. | [Settings](screens/09-tiles-settings.webp), [HUD](screens/09-tiles-hud.webp), [Profile](screens/09-tiles-profile.webp), [Party](screens/09-tiles-party.webp), [Storage](screens/09-tiles-storage.webp), [Crafting](screens/09-tiles-craft.webp) |
| 10 | [Transit](10-transit.jpg) | Borrowed from subway signs and timetables. Black, white, and one route colour per category. Sections are stops on a line, so you always know where you are. | [Settings](screens/10-transit-settings.webp), [HUD](screens/10-transit-hud.webp), [Profile](screens/10-transit-profile.webp), [Party](screens/10-transit-party.webp), [Storage](screens/10-transit-storage.webp), [Crafting](screens/10-transit-craft.webp) |

[Tiles, first version](tiles-first-version.jpg) is kept to compare with the reworked one.

## If Tiles gets built

- Three columns only fit when a tile can be about 150 px wide. Use two at GUI scale 4.
- Real descriptions are often longer than two lines, so the full text goes in the bar at the bottom.
- Give each section an icon and let settings inherit it, instead of picking hundreds by hand.
- The mod bundles Nunito in one weight and one size. This look needs a bold file and a smaller size too.

## Fonts

Tiles uses Nunito, which the mod already bundles. Transit uses Overpass (SIL OFL 1.1). The rest use a pixel font adapted from Monocraft (SIL OFL 1.1) as a stand-in for Minecraft's own font.
