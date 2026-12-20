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
| Build the jar | `.\gradlew.bat build` (one jar for every Minecraft version, in `build/libs/`) |
| Run on another Minecraft version | `.\gradlew.bat runClient -Pmc=26.3` |
| Run Minecraft with the mod | `.\gradlew.bat runClient` |
| Self-test (about two minutes) | `.\gradlew.bat runClient -Pselftest` (results in the game log, ends with `ALL PASSED`) |
| Self-test with screenshots | add `-Pscreenshots` (saved in `run/screenshots/`) |

The self-test opens every settings page and screen, feeds in sample Hypixel chat and items, and downloads some
real data (prices, a release, dungeon room files). Run it before every release.

## Minecraft versions

One SB-Rat jar (`sbrat-X.Y.Z.jar`) runs on every Minecraft version in `targets/`, so players can switch Minecraft
versions without changing it. Each version has a file there (for example `targets/26.3.properties`) with its
Fabric API, Mod Menu and bundled-mod versions. The jar is compiled against `mc=` in `gradle.properties` (the
oldest version); `-Pmc=26.3` compiles or runs against another. Its `fabric.mod.json` accepts all of them, and it
bundles every version's Catharsis so Fabric Loader loads the one that fits.

That only works if the code means the same thing on every version. Minecraft is unobfuscated, so most calls are
identical; the few that changed go through `com.sbrat.compat`:

- `Compat` looks up the calls that differ (keyboard input, opening links, particle packets) by name when the game
  runs and uses whichever form that Minecraft has. Add any new version-dependent call there.
- `Keys` holds key and mouse-button codes. Never use `InputConstants.KEY_*` or `MOUSE_BUTTON_*` directly: javac
  copies their numbers into our code, and 26.2 (GLFW) and 26.3 (SDL) use different numbers. Never bare numbers
  or GLFW either.
- A mixin whose target moved gets one mixin per form, each marked `@OnlyOnMinecraft(">=26.3-alpha")` (or
  `"<26.3-alpha"`), and `MixinPlugin` applies only the one for the running version. See `DropProtectionMixin`.

CI enforces this (`tools/check_versions.py`): it builds the jar, then compiles the code against every other version
and fails if any class comes out different (`tools/check_binary_compat.py`), and checks every mixin target against
every version (`tools/check_mixins.py`). A difference means that call needs to go through `Compat`.

Releases still carry `sbrat-X.Y.Z-mc26.2.jar` and `-mc26.3.jar`: identical copies of the jar under the names
SB-Rat 0.17.0 to 0.26.x auto-update to. The jar's `sbrat:minecraft` lists every version, and auto-update fetches
the copy for the Minecraft the player is running, so dropping a version later still works.

**Adding a Minecraft version** (say 26.4):

1. `python -I tools/new_target.py 26.4` writes `targets/26.4.properties` from Modrinth: the newest Fabric API,
   Mod Menu, Catharsis and Fabric Language Kotlin for 26.4, with the hashes pinned. It stops if a mod has no 26.4
   build yet.
2. Push. CI compiles against 26.4 and compares. For each class it reports, move the call that changed into
   `Compat` (or a key into `Keys`, or split the mixin with `@OnlyOnMinecraft`).
3. Self-test it: `.\gradlew.bat runClient -Pselftest -Pmc=26.4`, and add the bundled versions to
   `THIRD_PARTY_NOTICES.md`.

**Dropping a Minecraft version:** delete its `targets/` file and any `@OnlyOnMinecraft` mixin only it used.
Players still on it keep their current SB-Rat; when they check for updates, it tells them the new version isn't
built for their Minecraft.

## Releasing a version

1. Bump `version` in `gradle.properties` and add a section at the top of `CHANGELOG.md`.
2. Update `README.md`, `ROADMAP.md` and `docs/index.html` (the website) if features changed.
3. Run the self-test for every Minecraft version (`-Pmc=26.2`, `-Pmc=26.3`, ...), commit, and push to `main`.
4. Wait for the **Build** check on GitHub to pass. If it fails with "429 Too Many Requests", that's Maven Central
   rate-limiting the runner: re-run the job (`gh run rerun <id> --failed`).
5. Tag and push: `git tag vX.Y.Z` then `git push origin vX.Y.Z`. The release workflow builds the jar, checks it
   against every Minecraft version, publishes it with `SHA256SUMS.txt` and build attestations, titles the release with the Minecraft
   versions, and marks it as latest. Then it uploads `sbrat-X.Y.Z.jar` to Modrinth (Fabric, tagged with every
   Minecraft version in `targets/`, changelog from CHANGELOG.md) using the `MODRINTH_PAT` Actions secret (`modrinth.yml`). To upload an older release, run **Actions › Publish to
   Modrinth › Run workflow** with its tag.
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
