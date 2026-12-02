"""Writes targets/<mc>.properties for a new Minecraft version, filled in from Modrinth.

    python -I tools/new_target.py 26.4            # write targets/26.4.properties
    python -I tools/new_target.py 26.4 --stdout   # just print it

It picks the newest Fabric API, Mod Menu, Catharsis and Fabric Language Kotlin builds for that Minecraft version
and pins Catharsis and Kotlin by Modrinth version ID and SHA-512 (the build checks those hashes). The new version
reuses the newest existing version's code (code=...); if it doesn't compile, copy src/mc<that>/java to
src/mc<new>/java, fix it there, and set code=<new>. Then build and self-test with -Pmc=<new>.
"""
import json
import re
import sys
import urllib.parse
import urllib.request
from pathlib import Path

API = "https://api.modrinth.com/v2"


def versions(slug, mc):
    params = {"loaders": '["fabric"]'}
    if mc:
        params["game_versions"] = json.dumps([mc])
    query = urllib.parse.urlencode(params)
    req = urllib.request.Request(f"{API}/project/{slug}/version?{query}", headers={"User-Agent": "sb-rat-build-tools"})
    with urllib.request.urlopen(req, timeout=30) as r:
        found = json.load(r)
    # Prefer full releases, then betas; newest first (Modrinth already sorts by date).
    found.sort(key=lambda v: {"release": 0, "beta": 1}.get(v["version_type"], 2))
    return found


def newest(slug, mc, required=True):
    found = versions(slug, mc)
    if not found:
        if required:
            sys.exit(f"{slug} has no Fabric build for Minecraft {mc} on Modrinth yet. Try again once it's out.")
        return None
    return found[0]


def primary_file(v):
    return next((f for f in v["files"] if f.get("primary")), v["files"][0])


def version_key(s):
    return [int(x) for x in re.findall(r"\d+", s)]


def main():
    if len(sys.argv) < 2 or not re.fullmatch(r"\d{1,3}(\.\d{1,3}){1,2}", sys.argv[1]):
        sys.exit(__doc__)
    mc, to_stdout = sys.argv[1], "--stdout" in sys.argv
    existing = sorted((p.stem for p in Path("targets").glob("*.properties") if p.stem != mc), key=version_key)
    code = existing[-1] if existing else mc

    fabric_api = newest("fabric-api", mc)
    modmenu = newest("modmenu", mc)
    catharsis = newest("catharsis", mc)
    kotlin = newest("fabric-language-kotlin", mc, required=False)
    kotlin_note = ""
    if kotlin is None:
        # Fabric Language Kotlin isn't tied to a Minecraft version, so its newest build is fine.
        kotlin = newest("fabric-language-kotlin", None)
        kotlin_note = " (not tagged for this Minecraft version; it isn't tied to one)"

    text = f"""# Everything that changes between Minecraft versions. Build for this one with: ./gradlew build -Pmc={mc}
fabric_api_version={fabric_api["version_number"]}
# Version-specific code: src/mc<code>/java. A new Minecraft version with no API changes can reuse an older one.
code={code}
modmenu_version={modmenu["version_number"]}

# Bundled mods: exact Modrinth version IDs and the SHA-512 Modrinth publishes for each file.
# Catharsis {catharsis["version_number"]} for {mc} (MIT)
catharsis_version={catharsis["id"]}
catharsis_sha512={primary_file(catharsis)["hashes"]["sha512"]}
# Fabric Language Kotlin {kotlin["version_number"]} (Apache-2.0){kotlin_note}
kotlin_version={kotlin["id"]}
kotlin_sha512={primary_file(kotlin)["hashes"]["sha512"]}
"""
    if to_stdout:
        print(text, end="")
        return
    out = Path("targets") / f"{mc}.properties"
    out.write_text(text, encoding="utf-8")
    print(f"Wrote {out} (code from src/mc{code}/java). Next: ./gradlew build -Pmc={mc}, then the self-test,")
    print("and add the bundled versions to THIRD_PARTY_NOTICES.md.")


main()
