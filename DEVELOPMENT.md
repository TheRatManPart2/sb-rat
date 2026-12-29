# Working on SB-Rat

How to set up, build, test and release SB-Rat.

## Set up a new PC

1. Install **Java 25**, **Git** and the **GitHub CLI** (then run `gh auth login`).
2. Clone: `git clone https://github.com/TheRatManPart2/sb-rat.git`
3. Use the GitHub no-reply email so your real one never shows up in public commits:

   ```powershell
   git config user.name "TheRatManPart2"
   git config user.email "336297221+TheRatManPart2@users.noreply.github.com"
   ```

4. Build once with `.\gradlew.bat build`. The first run downloads Minecraft and the Fabric tools, so it takes a
   while.

Working on the profile backend too? You'll also need **Node.js** and `npx wrangler login`. The Hypixel key stays on
Cloudflare. See [backend/README.md](backend/README.md).

## Everyday commands

| What | Command |
|---|---|
| Build the jar | `.\gradlew.bat build` (ends up in `build/libs/`) |
| Play with the mod | `.\gradlew.bat runClient` |
| Play on another Minecraft version | `.\gradlew.bat runClient -Pmc=26.3` |
| Self-test (about 2 minutes) | `.\gradlew.bat runClient -Pselftest` (look for `ALL PASSED` in the log) |
| Self-test with screenshots | add `-Pscreenshots` (saved in `run/screenshots/`) |

The self-test opens every screen and settings page, feeds in sample Hypixel chat and items, and downloads real
data (prices, a release, dungeon rooms). GitHub runs it on every pull request, on each supported Minecraft version. If
only a download check failed, run that job again.

## Ground rules

- **SkyBlock only.** No features for other Hypixel games.
- **Nothing plays for you.** Helpers show and highlight. You click. One key press for one click (like the
  trapper's quest or the pet hotkeys) is as far as it goes.
- **No account data, ever.** Never read or send session tokens, Microsoft or Discord accounts, or anything private.
  Network calls only go to the public endpoints in `data/Http.java`.
- **Few commands.** New screens go on the Tools page in `/sbr` or a settings row, not a new command.
- **Credit other people's data.** It's either downloaded at runtime or bundled with its license, and listed in
  `THIRD_PARTY_NOTICES.md`. Code is always written from scratch.

## Where things are

| Path | What's there |
|---|---|
| `src/main/java/com/sbrat/SkyTools.java` | Startup: every feature's `init()` and `tick()` |
| `config/SkyToolsConfig.java` | Every setting and its default |
| `config/ui/SettingsRegistry.java` | Settings pages, sections and rows (Tools is the first page) |
| `core/` | HUD, world drawing, themes, fonts, keys, and the parts every screen is built from (`Ui`, `Theme`, `Icon`, `RichText`) |
| `feature/<area>/` | Features by area (dungeon, mining, farming, fishing…) |
| `mixin/` and `resources/sbrat.mixins.json` | Hooks into Minecraft |
| `SelfTest.java` | The self-test |
| `resources/assets/sbrat/data/` | Bundled data (see `THIRD_PARTY_NOTICES.md`) |
| `backend/` | The Cloudflare Worker behind `/pv` |
| `docs/` | The website (GitHub Pages, published from `main`). `site.js` runs the HUD editor, themes, viewer and search. `ui/` has the full screenshots, `site/` the close-ups the page shows |
| `tools/` | Helper scripts. `make_icons.py` holds SB-Rat's icons as pixel art: run it after changing one, and list new ones in `core/Icon.java` |

## Releasing

1. Bump `version` in `gradle.properties` and add a section at the top of `CHANGELOG.md`.
2. If features changed, update `README.md`, `ROADMAP.md` and `docs/index.html` (the website).
3. Run the self-test on every Minecraft version (`-Pmc=26.2`, `-Pmc=26.3`…), commit and push to `main`.
4. Wait for the **Build** check to pass. If it fails with "429 Too Many Requests", Maven Central is rate-limiting
   the runner. Just re-run it (`gh run rerun <id> --failed`).
5. Tag it: `git tag vX.Y.Z` then `git push origin vX.Y.Z`. The tag must start with a lowercase `v`.

The release workflow then builds and checks the jar, publishes it with `SHA256SUMS.txt` and build attestations,
and uploads it to Modrinth (using the `MODRINTH_PAT` secret). To push an older release to Modrinth, run
**Actions › Publish to Modrinth** with its tag.

Afterwards, check that the release jar's SHA-256 matches your local one and that
`gh attestation verify <jar> --repo TheRatManPart2/sb-rat` passes.

## Minecraft versions

One jar runs on every Minecraft version in `targets/`. Each version has a file there (like
`targets/26.3.properties`) with its Fabric API, Mod Menu and bundled mod versions. The jar compiles against the
oldest version (`mc=` in `gradle.properties`), and bundles every version's Catharsis so Fabric picks the right one.

That only works if the code behaves the same everywhere. Most calls are identical, and the few that changed go
through `com.sbrat.compat`:

- **`Compat`** finds calls that differ (keyboard input, opening links, particle packets) by name at runtime. Put
  any new version-specific call here.
- **`Keys`** holds key and mouse codes. Never use `InputConstants.KEY_*`, GLFW or raw numbers: 26.2 (GLFW) and
  26.3 (SDL) use different numbers, and javac bakes them into our code.
- **Moved mixin targets** get one mixin per version, marked `@OnlyOnMinecraft(">=26.3-alpha")` or
  `"<26.3-alpha"`. `MixinPlugin` only applies the right one. See `DropProtectionMixin` for an example.

CI checks all of this. It compiles against every version and fails if any class comes out different, and checks
every mixin target on every version (`tools/check_versions.py`). If it flags a class, that call needs to go
through `Compat`.

Releases also include `sbrat-X.Y.Z-mc26.2.jar` and `-mc26.3.jar`. They're identical copies, kept so that SB-Rat
0.17.0 to 0.26.x can still find them when auto-updating.

**Adding a version** (say 26.4):

1. Run `python -I tools/new_target.py 26.4`. It writes `targets/26.4.properties` with the newest matching mods
   from Modrinth, hashes pinned, and stops if a mod isn't out for 26.4 yet.
2. Push. For each class CI flags, move the changed call into `Compat` (or `Keys`, or split the mixin).
3. Self-test with `-Pmc=26.4` and add the bundled versions to `THIRD_PARTY_NOTICES.md`.

**Dropping a version:** delete its `targets/` file and any mixin only it used. Players on it keep their current
SB-Rat, and the updater tells them new versions don't support their Minecraft.

## Dungeon room data

Secret waypoints use Skyblocker's room files, downloaded from one pinned commit and checked against
`resources/assets/sbrat/data/dungeon_rooms.txt`. To move to a newer commit, clone Skyblocker and run:

```powershell
python -I tools\room_index.py <path to Skyblocker clone> <commit> src\main\resources\assets\sbrat\data\dungeon_rooms.txt
```

Then put the same commit in `DungeonRoomData.COMMIT`.
