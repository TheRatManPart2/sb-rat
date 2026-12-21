# Security

## Reporting a problem

Please **don't** open a public issue for a security problem. Instead:

1. Use GitHub's private form: [Report a vulnerability](https://github.com/TheRatManPart2/sb-rat/security/advisories/new).
2. If that doesn't work, DM **TheRatManPart2** on [Discord](https://discord.gg/PCD9daTxdC) and say it's a
   security report. Keep the details out of public channels.

Tell us what you found, how to reproduce it, and your SB-Rat and Minecraft versions. You'll hear back within a few
days, and the fix ships in the next release. We'll credit you in the changelog unless you'd rather we didn't.

Only the latest release gets fixes. Auto-update (on by default) installs them for you.

**What counts:**
- Getting SB-Rat to install a jar that this repo's release workflow didn't build, or a library that doesn't match
  Modrinth's hash.
- Anything that leaks a player's session, access token or Hypixel API key.
- A download or cache file landing outside the `mods` folder or `config/sbrat/`.
- Abusing the profile backend (`backend/`) or getting its API key out of it.

## How SB-Rat keeps players safe

- **Releases** are built on GitHub's servers with SHA-256 checksums and a signed build-provenance record. Check
  one with `gh attestation verify <jar> --repo TheRatManPart2/sb-rat`.
- **The auto-updater** only installs a release that's at least 12 hours old, comes over HTTPS from GitHub (every
  redirect checked), matches its checksums, was built by this repo's `release.yml` from a version tag, and
  really is SB-Rat. A file that fails any check isn't retried that session. The old jar is kept in
  `config/sbrat/updater/previous` so a bad update can be undone.
- **Library updates** only come from `cdn.modrinth.com` and must match Modrinth's SHA-512.
- **Web requests** all go through `src/main/java/com/sbrat/data/Http.java`: HTTPS only, size-limited, and a request
  carrying an API key never follows a redirect.
- **Local files:** the Hypixel API key file is owner-only, and cache files can't be written outside
  `config/sbrat/cache/`.
- **The profile backend** has one endpoint, sends no CORS headers, never follows upstream redirects and never
  returns its key.
- **The repo itself:** Actions are pinned to exact commits, the Gradle wrapper is validated on every build, CodeQL
  scans the code, pull requests get a dependency review, and Dependabot watches dependencies.

## Security scanners

Every release is built by GitHub Actions from this repo, so you can always check a jar with `gh attestation verify`
or against `SHA256SUMS.txt` on the release.

**Hash checkers** (SkyCofl's Rat Checker, isthisarat.com) look the jar up in a database of known mods. A brand-new
release shows as "not known" until it's added. That happens to every new version of every mod and doesn't mean
anything was found.

**Pattern checkers** look for code that account stealers often use. SB-Rat has no webhooks, no bot addresses, no
session-token access and no obfuscation, but a few normal features can still get flagged:

| Flag | Why it's there |
|---|---|
| Starts a process | After you close the game, the updater starts Java with SB-Rat's own `FinishUpdate` class to swap the jar (Windows locks jars in use). It never runs downloaded code. See `update/UpdateSwaps.java`. |
| Downloads binary data | The updater downloads SB-Rat from this repo's releases and libraries from Modrinth, all checked by hash. |
| Base64 | Hypixel sends item data as Base64. The rat blocker also looks for Base64-encoded addresses in other mods. |
| Obfuscation / odd strings | Nothing is obfuscated. The long hex strings are SHA-256 checksums and Minecraft skull texture IDs. |
| Bundled jars | Fabric Language Kotlin and Catharsis are bundled unmodified and checked by hash at build time. |

The patterns the rat blocker looks for live in [`data/rat-signatures.json`](data/rat-signatures.json) and are
downloaded at runtime, so they're not in the jar.
