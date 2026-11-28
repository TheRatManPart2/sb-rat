# Publishing SB-Rat

Everything you need to do to put SB-Rat on GitHub, stand up the profile backend, and (optionally)
release on Modrinth/CurseForge. **What I need from you** is marked ⬜ — those need your accounts.

## 0. Before anything: no secrets in the repo

- Your Hypixel API key must **never** be committed. It lives only in:
  - `backend/.dev.vars` (gitignored) for local testing, and
  - a Cloudflare Worker secret in production (`wrangler secret put HYPIXEL_KEY`).
- Your personal `/pv` dev key (if you ever used `/sbrat apikey`) is saved under `run/` or your
  `.minecraft/config/`, both outside the repo.
- The root `.gitignore` already excludes `build/`, `.gradle/`, `run/`, and IDE files;
  `backend/.gitignore` excludes `.dev.vars` and `node_modules/`.

## 1. GitHub

⬜ Create an **empty** repo on github.com (e.g. `sb-rat`), public, with no README/license (we have them).

Then, from the project folder:

```powershell
git add .
git commit -m "SB-Rat 0.1.0"
git branch -M main
git remote add origin https://github.com/<you>/sb-rat.git
git push -u origin main
```

(I've already run `git init` and made the first commit for you; you just add the remote and push.)

## 2. The profile backend (needed for `/pv` to work for other players)

⬜ A free Cloudflare account, and ⬜ a free Hypixel **Personal** application key from
[developer.hypixel.net](https://developer.hypixel.net).

```powershell
cd backend
npm install
npx wrangler login
npx wrangler secret put HYPIXEL_KEY   # paste your Hypixel key when asked
npx wrangler deploy                   # prints https://sb-rat-backend.<you>.workers.dev
```

Then bake that URL into the mod so players need no setup:

- Open `src/main/java/com/sbrat/feature/pv/Backend.java`
- Set `DEFAULT_URL = "https://sb-rat-backend.<you>.workers.dev";`
- Rebuild (`./gradlew build`).

While testing you can skip the rebuild and just run `/sbrat pvbackend <url>` in game.

## 3. Icon (optional but nice)

⬜ Add a 128×128 (or 256×256) PNG of your rat mascot at `src/main/resources/assets/sbrat/icon.png`,
then add `"icon": "assets/sbrat/icon.png"` to `src/main/resources/fabric.mod.json`.
Use art you own or have a licence for.

## 4. Build the jar

```powershell
./gradlew build
```

The release jar is `build/libs/sbrat-0.1.0.jar`. Everything — mod id, commands, config file
(`config/sbrat.json`), namespaces — uses `sbrat`. GitHub Actions also builds the jar on every push
(`.github/workflows/build.yml`); testers can download it from the **Actions** tab without building.

## 5. The website (GitHub Pages)

A ready-made landing page is in `docs/`. To publish it at `https://<you>.github.io/sb-rat/`:

1. Edit the last `<script>` block in `docs/index.html` and set `USER` to your GitHub username
   (and `REPO` if you named the repo something other than `sb-rat`). This points the download and
   GitHub buttons at your repo.
2. On GitHub: **Settings → Pages → Source: Deploy from a branch → `main` / `/docs`**.

## 6. Modrinth / CurseForge (optional)

⬜ Accounts on the sites you want. For each listing: name **SB-Rat**, client-side, Fabric, Minecraft
26.2, licence MIT, and a description. Keep the description honest about what it does and add
"Not affiliated with Hypixel." A Modrinth upload token also enables `./gradlew` publishing later if
you want it — ask and I'll wire up the Minotaur plugin.

## Rules this project follows

- No code reads or transmits your session token, account, or any private data. All network calls are
  in `src/main/java/com/sbrat/data/Http.java`, to public endpoints plus your own backend.
- The Hypixel key stays server-side; the mod never ships it (Hypixel API policy).
- No macros or automation that plays the game for you; solvers only show information.
