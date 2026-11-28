# Changelog

All notable changes to SB-Rat. Versions follow `MAJOR.MINOR.PATCH`.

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
