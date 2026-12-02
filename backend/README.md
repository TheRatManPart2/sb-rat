# SB-Rat profile backend

A tiny [Cloudflare Worker](https://workers.cloudflare.com/) that lets the SB-Rat mod's profile
viewer (`/pv`) read SkyBlock profiles **without shipping an API key to players**.

Hypixel's [API policy](https://developer.hypixel.net/policies) forbids putting a key in a public
mod or asking players to enter one. So one key lives here, as an encrypted Worker secret, and the
mod just asks this server for a player's profile by UUID.

## What it does

- Serves `GET /v1/profiles?uuid=<32 hex>` and nothing else.
- Adds your Hypixel key server-side and returns Hypixel's JSON unchanged.
- Rate limits each client IP (30/min) and caches every profile for 5 minutes, so the one key
  stays far under Hypixel's limit no matter how many players use the mod.
- Never puts the key in a response, header or error.

## Deploy (free tier is enough)

```powershell
cd backend
npm install
npx wrangler login
npx wrangler secret put HYPIXEL_KEY
npx wrangler deploy
```

`wrangler deploy` prints a URL like `https://sb-rat-backend.<you>.workers.dev`.
Put that URL in `Backend.DEFAULT_URL` (`src/main/java/com/sbrat/feature/pv/Backend.java`) before you build the
public jar. While testing you can skip the rebuild and run `/sbrat pvbackend <url>` in game instead.

## Local test

```powershell
cp .dev.vars.example .dev.vars   # then edit .dev.vars and paste your key
npx wrangler dev
# in another terminal:
curl "http://localhost:8787/v1/profiles?uuid=069a79f444e94726a5befca90e38aaf5"
```

Never commit `.dev.vars`: it holds your key and is gitignored.
