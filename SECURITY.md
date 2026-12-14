# Security policy

## Supported versions

Only the latest SB-Rat release gets security fixes. Auto-update (on by default) installs them for you.

| Version | Supported |
|---|---|
| Latest release | ✅ |
| Anything older | ❌ please update |

## Reporting a vulnerability

Please **don't** open a public issue for a security problem.

1. Use GitHub's private reporting: [Report a vulnerability](https://github.com/TheRatManPart2/sb-rat/security/advisories/new).
2. If that page isn't available, message **TheRatManPart2** privately on our [Discord](https://discord.gg/PCD9daTxdC)
   and say it's a security report. Don't post details in public channels.

Include what you found, how to reproduce it, and which SB-Rat and Minecraft versions you used. You'll get a reply
within a few days, and a fix in a new release as soon as it's ready. You'll be credited in the changelog unless you
ask not to be.

## What counts

- Anything that could make SB-Rat install a jar that wasn't built by this repository's release workflow, or a
  library jar that doesn't match Modrinth's published hash.
- Anything that leaks a player's session, access token, or Hypixel API key.
- Path tricks that let a download or cache write land outside the `mods` folder or `config/sbrat/`.
- Problems in the profile backend (`backend/`) that expose its Hypixel API key or let it be abused.

## How SB-Rat protects players

- Releases are built on GitHub's servers, with SHA-256 checksums and a signed build-provenance attestation.
  Check a jar yourself with `gh attestation verify <jar> --repo TheRatManPart2/sb-rat`.
- The auto-updater only installs a release that is 12+ hours old, comes over HTTPS from GitHub (every redirect
  checked), matches both checksums, has a provenance record saying it was built by this repository's
  `release.yml` from a version tag, and really is SB-Rat (exactly one `fabric.mod.json`, right id and version).
- Library updates only come from `cdn.modrinth.com` over HTTPS and must match Modrinth's SHA-512.
- All web requests go through `src/main/java/com/sbrat/data/Http.java`: HTTPS only, size-limited, and a request
  carrying an API key never follows redirects.
- The Hypixel API key file is owner-only, and cache files can't be written outside `config/sbrat/cache/`.
- The profile backend serves one endpoint, sends no CORS headers, never follows upstream redirects, and never
  puts its key in a response.
- GitHub Actions are pinned to exact commits and keep no git credentials, the Gradle wrapper is validated on
  every build, CodeQL scans the code, pull requests get a dependency review, and Dependabot watches the
  Actions, Gradle and backend dependencies.

## Is SB-Rat a RAT? (for mod scanners and anti-RAT tools)

No. The name is a joke — "SB-Rat" is a SkyBlock quality-of-life mod, and one of its features even **warns you
about** scam/RAT links and known ratters in chat. It steals nothing. If an anti-RAT scanner or a cautious
friend flags it, here is every behaviour that can look suspicious from the outside, and why it is safe. All of
it is in this open repository, and every release is reproducible and has a GitHub build-provenance attestation,
so you can prove a jar was built from this code (`gh attestation verify <jar> --repo TheRatManPart2/sb-rat`).

What SB-Rat **never** does — you can check with any decompiler or by searching this repo:

- No reading of Minecraft/Microsoft session tokens, `launcher_accounts.json`, `.minecraft` login data, saved
  passwords, Discord tokens, or browser data. It never touches files outside `config/sbrat/` and its own jar.
- No Java reflection in a built jar: no `setAccessible`, `getDeclaredField`, `defineClass`, custom class
  loaders, `getDeclaredMethods`, or `Class.forName`. The one runtime spot that once used reflection (tidying the
  `/bz` and `/ahs` command trees) now uses a Mixin. (A developer self-test uses reflection to check mixins, but
  it is excluded from every built jar — see below.)
- No keylogger, screen capture, `java.awt.Robot`, or reading your system clipboard. It only ever *writes* the
  clipboard, through Minecraft's own API, when you press a "copy" key.
- No webhooks, no uploading your data anywhere, no connections to arbitrary or hidden hosts, no obfuscated or
  encoded URLs. It never downloads code from the internet to run.

The things a scanner may still notice, and why they are there:

- **It launches a short-lived Java process on exit** (`ProcessBuilder` + a shutdown hook, in `AutoUpdater` —
  the only `ProcessBuilder` in a built jar). Windows keeps a running mod's jar locked, so the auto-updater can
  only swap the jar *after* Minecraft closes.
  It runs the normal `java`/`javaw` with `FinishUpdate` (extracted from SB-Rat's own jar — not downloaded) and
  the exact jar paths; it only renames files in your `mods` folder. Turn auto-update off in settings to stop it.
- **It makes network requests**, all through `Http.java`: HTTPS only, size-limited, to a fixed list of public
  endpoints — `api.hypixel.net`, `api.mojang.com`, `sky.coflnet.com`, `cdn.modrinth.com`/`api.modrinth.com`,
  `github.com`/`api.github.com`/`raw.githubusercontent.com`, and the optional profile backend. Your Hypixel API
  key is only ever sent to `api.hypixel.net`, and that request never follows a redirect.
- **It reads and writes files in `config/sbrat/` and your `mods` folder** — settings, caches, the known-scammer
  list, and (for auto-update) the new jar. Nothing else.
- **A developer self-test** (`SelfTest`) lives in the source and uses reflection (`getDeclaredMethods`,
  `Class.forName`) and a `ProcessBuilder` to confirm the Mixins loaded and to exercise the updater. It is
  **excluded from every built jar** (`jar { exclude … }` in `build.gradle`) and only runs in a dev workspace
  with `-Dsbrat.selftest=true` — so it is not in the jar you download, reads no tokens, files, or personal
  data, and never runs in a normal client.

Found something that looks wrong? Please report it privately (see "Reporting a vulnerability" above) rather than
telling people SB-Rat is a RAT — a false accusation spreads fast. If you maintain a scanner's allow-list, this
repository and its signed attestations are a reliable way to recognise a genuine SB-Rat build.
