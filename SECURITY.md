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
  Network errors are retried; a file that fails any check is never retried in that session. The previous jar is
  kept in `config/sbrat/updater/previous` (Fabric doesn't load mods from there) so a bad update can be undone.
- Library updates only come from `cdn.modrinth.com` over HTTPS and must match Modrinth's SHA-512.
- All web requests go through `src/main/java/com/sbrat/data/Http.java`: HTTPS only, size-limited, and a request
  carrying an API key never follows redirects.
- The Hypixel API key file is owner-only, and cache files can't be written outside `config/sbrat/cache/`.
- The profile backend serves one endpoint, sends no CORS headers, never follows upstream redirects, and never
  puts its key in a response.
- GitHub Actions are pinned to exact commits and keep no git credentials, the Gradle wrapper is validated on
  every build, CodeQL scans the code, pull requests get a dependency review, and Dependabot watches the
  Actions, Gradle and backend dependencies.
