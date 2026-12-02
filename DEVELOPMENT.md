# Working on SB-Rat

Everything you need to pick the project up on a new computer and keep going.

## Set up a new PC

1. Install **Java 25** (any JDK 25 build), **Git**, and the **GitHub CLI** (`gh`, then `gh auth login`).
2. Get the code: `git clone https://github.com/itsme235again/sb-rat.git SBRAT` (or clone the bundle from the
   transfer zip, then `git remote set-url origin https://github.com/itsme235again/sb-rat.git`).
3. Set your commit name and the GitHub no-reply email for this repo, so your personal email never ends up in
   public commits:

   ```powershell
   git config user.name "TheRatManPart2"
   git config user.email "336297221+itsme235again@users.noreply.github.com"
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

To add a Minecraft version: copy a `targets/` file, fill in the versions (Modrinth lists each bundled mod's version
ID and SHA-512), add it to the matrix in `.github/workflows/build.yml`, and build and self-test it with `-Pmc=`.
Drop one by deleting its file. Almost all code is shared. The few Minecraft calls that differ (keyboard input, opening links, particle
packets) go through `com.sbrat.compat.Compat`, which has one copy per version in `src/mc<version>/java`; a mixin
whose target changed (like `DropProtectionMixin`) lives there too. CI checks every mixin target against each
Minecraft version (`tools/check_mixins.py`). Key
codes are `InputConstants.KEY_*`, never GLFW's, because 26.3 moved keyboard input to SDL.

## Releasing a version

1. Bump `version` in `gradle.properties` and add a section at the top of `CHANGELOG.md`.
2. Update `README.md`, `ROADMAP.md`, `FEATURES.md` and `docs/index.html` (the website) if features changed.
3. Run the self-test for every Minecraft version (`-Pmc=26.2` and `-Pmc=26.3`), commit, and push to `main`.
4. Wait for the **Build** check on GitHub to pass. If it fails with "429 Too Many Requests", that's Maven Central
   rate-limiting the runner: re-run the job (`gh run rerun <id> --failed`).
5. Tag and push: `git tag vX.Y.Z` then `git push origin vX.Y.Z`. The release workflow builds a jar per Minecraft
   version, publishes them with `SHA256SUMS.txt` and build attestations, titles the release with the Minecraft
   versions, and marks it as latest.
6. Check it: the release jar's SHA-256 matches your local `build/libs` jar, and
   `gh attestation verify <jar> --repo itsme235again/sb-rat` passes.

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
| `tools/` | Helper scripts (e.g. regenerating the dungeon room index) |

## Dungeon room data

Secret waypoints use Skyblocker's room files, downloaded at runtime from one pinned commit and checked against
`resources/assets/sbrat/data/dungeon_rooms.txt`. To move to a newer Skyblocker commit, clone Skyblocker and run:

```powershell
python -I tools\room_index.py <path to Skyblocker clone> <commit> src\main\resources\assets\sbrat\data\dungeon_rooms.txt
```

then put the same commit in `DungeonRoomData.COMMIT`.
