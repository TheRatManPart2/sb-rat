# Working on SB-Rat

Everything you need to pick the project up on a new computer and keep going.

## Set up a new PC

1. Install **Java 25** (any JDK 25 build), **Git**, and the **GitHub CLI** (`gh`, then `gh auth login`).
2. Get the code: `git clone https://github.com/TheRatManPart2/sb-rat.git`.
3. Set your commit name and the GitHub no-reply email for this repo, so your personal email never ends up in
   public commits:

   ```powershell
   git config user.name "TheRatManPart2"
   git config user.email "336297221+TheRatManPart2@users.noreply.github.com"
   ```

4. Build once: `.\gradlew.bat build`. The first run downloads Minecraft and the Fabric tools, so give it a while.

For the profile backend you also need **Node.js** (see `backend/README.md`). The Hypixel API key is a Cloudflare
Worker secret, so it stays on Cloudflare; on a new PC you only need `npx wrangler login` before deploying.

## Everyday commands

| What | Command |
|---|---|
| Build the jar | `.\gradlew.bat build` (Minecraft 26.2, jar in `build/libs/`) |
| Build for another Minecraft version | `.\gradlew.bat build -Pmc=26.3` (also works with `runClient`) |
| Run Minecraft with the mod | `.\gradlew.bat runClient` |
| Self-test (about two minutes) | `.\gradlew.bat runClient -Pselftest` (results in the game log, ends with `ALL PASSED`) |
| Self-test with screenshots | add `-Pscreenshots` (saved in `run/screenshots/`) |

The self-test opens every settings page and screen, feeds in sample Hypixel chat and items, and downloads some
real data (prices, a release, dungeon room files). Run it before every release.

## Minecraft versions

SB-Rat is built separately for each Minecraft version it supports. Each one has a file in `targets/` (for example
`targets/26.3.properties`) with the Fabric API, Mod Menu and bundled-mod versions for it, and `mc=` in
`gradle.properties` picks the one a plain build uses. Jars are named for their Minecraft version
(`sbrat-0.17.0-mc26.3.jar`), the release workflow builds a jar for every file in `targets/`, and the release title
lists them, e.g. "SB-Rat v0.17.0 (MC 26.2, 26.3)". Auto-update picks the jar for the Minecraft version the player
is on.

Almost all code is shared. The few Minecraft calls that differ (keyboard input, opening links, particle packets)
go through `com.sbrat.compat.Compat`, which has a copy in `src/mc<version>/java`; a mixin whose target changed
(like `DropProtectionMixin`) lives there too. `code=` in a targets file says which of those folders a version uses,
so a Minecraft update that didn't change those APIs can share the previous version's. Key codes are
`InputConstants.KEY_*` and mouse buttons `InputConstants.MOUSE_BUTTON_*`, never GLFW's or bare numbers (26.3 moved input
to SDL, where the left button is 1 and the right is 3).

**Adding a Minecraft version** (say 26.4):

1. `python -I tools/new_target.py 26.4` writes `targets/26.4.properties` from Modrinth: the newest Fabric API,
   Mod Menu, Catharsis and Fabric Language Kotlin for 26.4, with the hashes pinned, reusing the newest version's
   code. It stops if a mod has no 26.4 build yet.
2. `.\gradlew.bat build -Pmc=26.4`. If it doesn't compile, copy `src/mc26.3` to `src/mc26.4`, set `code=26.4`,
   and fix the differences there (keep every copy of `Compat` with the same methods).
3. Push. CI builds every file in `targets/` automatically and checks every mixin target against each version
   (`tools/check_mixins.py`), so a mixin broken by the update fails the build instead of crashing the game.
4. Self-test it: `.\gradlew.bat runClient -Pselftest -Pmc=26.4`, and add the bundled versions to
   `THIRD_PARTY_NOTICES.md`.

Nothing else changes: release titles, jar names, the "Which jar?" note and auto-update all follow `targets/`.

**Dropping a Minecraft version:** delete its `targets/` file (and its `src/mc<version>` folder if nothing else
uses it). Players still on it keep their current SB-Rat; when they check for updates, it tells them the new
version isn't built for their Minecraft. (The release workflow also uploads the 26.2 jar under its old name for
players on SB-Rat 0.16.0 or older; that stops by itself once 26.2 is dropped.)

## Releasing a version

1. Bump `version` in `gradle.properties` and add a section at the top of `CHANGELOG.md`.
2. Update `README.md`, `ROADMAP.md` and `docs/index.html` (the website) if features changed.
3. Run the self-test for every Minecraft version (`-Pmc=26.2`, `-Pmc=26.3`, ...), commit, and push to `main`.
4. Wait for the **Build** check on GitHub to pass. If it fails with "429 Too Many Requests", that's Maven Central
   rate-limiting the runner: re-run the job (`gh run rerun <id> --failed`).
5. Tag and push: `git tag vX.Y.Z` then `git push origin vX.Y.Z`. The release workflow builds a jar per Minecraft
   version, publishes them with `SHA256SUMS.txt` and build attestations, titles the release with the Minecraft
   versions, and marks it as latest.
6. Check it: the release jar's SHA-256 matches your local `build/libs` jar, and
   `gh attestation verify <jar> --repo TheRatManPart2/sb-rat` passes.

## Ground rules for features

- **SkyBlock only.** No Hypixel minigame features.
- **Nothing plays for you.** Helpers show or highlight; you click. A single key press to accept a prompt (like the
  trapper's quest) is the most it does.
- **No account data, ever.** Never read or send the session/access token, Microsoft account, Discord token or
  anything private. Network calls only go to the public endpoints in `data/Http.java`.
- **Few commands.** New screens and lists go on the Tools page in `/sbr` (or a settings row), not a new `/sbr`
  command, unless there's no other way in.
- **Credit third-party data.** Data from other projects is either downloaded at runtime or bundled with its
  license, and listed in `THIRD_PARTY_NOTICES.md`. Code is written from scratch.

## Where things are

| Path | What's there |
|---|---|
| `src/main/java/com/sbrat/SkyTools.java` | Startup: every feature's `init()` and `tick()` |
| `config/SkyToolsConfig.java` | Every setting and its default |
| `config/ui/SettingsRegistry.java` | The settings screen's pages, sections and rows (Tools is the first page) |
| `core/` | HUD (`HudManager`, `HudWidget`), world drawing (`WorldOverlays`, `Waypoints`), screen extras (`ScreenOverlays`), theme, fonts, keys |
| `feature/<area>/` | Features by area: dungeon, mining, farming, fishing, events, item, … |
| `mixin/` + `resources/sbrat.mixins.json` | The hooks into Minecraft |
| `SelfTest.java` | The self-test |
| `resources/assets/sbrat/data/` | Bundled data (see `THIRD_PARTY_NOTICES.md`) |
| `backend/` | The Cloudflare Worker behind `/pv` |
| `docs/` | The website (GitHub Pages, published from `main`) |
| `tools/` | Helper scripts (e.g. regenerating the dungeon room index) |

## Dungeon room data

Secret waypoints use Skyblocker's room files, downloaded at runtime from one pinned commit and checked against
`resources/assets/sbrat/data/dungeon_rooms.txt`. To move to a newer Skyblocker commit, clone Skyblocker and run:

```powershell
python -I tools\room_index.py <path to Skyblocker clone> <commit> src\main\resources\assets\sbrat\data\dungeon_rooms.txt
```

then put the same commit in `DungeonRoomData.COMMIT`.
