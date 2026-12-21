# SB-Rat profile backend

A tiny [Cloudflare Worker](https://workers.cloudflare.com/) that lets `/pv` load SkyBlock profiles without
putting an API key in the mod.

Hypixel's [API policy](https://developer.hypixel.net/policies) doesn't allow a key inside a public mod, or asking
players for theirs. So one key lives here as an encrypted Worker secret, and the mod asks this server for a
profile by UUID.

## What it does

- Serves `GET /v1/profiles?uuid=<32 hex>` and nothing else.
- Adds the key on the server and returns Hypixel's JSON as is.
- Allows 30 requests a minute per IP and caches each profile for 5 minutes, so the key stays well under Hypixel's
  limit.
- Never puts the key in a response, header or error.

## Deploy (the free tier is enough)

```powershell
cd backend
npm install
npx wrangler login
npx wrangler secret put HYPIXEL_KEY
npx wrangler deploy
```

That prints a URL like `https://sb-rat-backend.<you>.workers.dev`. Put it in `Backend.DEFAULT_URL`
(`src/main/java/com/sbrat/feature/pv/Backend.java`) before building the public jar. To test without rebuilding,
run `/sbrat pvbackend <url>` in game.

## Test locally

```powershell
cp .dev.vars.example .dev.vars   # then paste your key into .dev.vars
npx wrangler dev
# in another terminal:
curl "http://localhost:8787/v1/profiles?uuid=069a79f444e94726a5befca90e38aaf5"
```

Never commit `.dev.vars`. It holds your key (it's already in `.gitignore`).
