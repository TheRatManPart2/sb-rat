"""Run after `./gradlew build` (which leaves the jar's classes in build/compat/jar-classes, see build.yml and
release.yml): for every Minecraft version in targets/, checks the mixin targets against that version's jar and,
for the versions the jar wasn't built against, compiles the code against them and checks the bytecode is the same.

    python -I tools/check_versions.py
"""
import subprocess
import sys
from pathlib import Path


def version_key(v):
    return [int(x) for x in v.split(".")]


def minecraft_jar(mc):
    caches = Path.home() / ".gradle" / "caches" / "fabric-loom"
    found = sorted(caches.rglob(f"minecraft-merged-deobf-{mc}.jar"))
    if not found:
        sys.exit(f"No Minecraft {mc} jar in {caches}: did Gradle set it up?")
    return str(found[0])


def main():
    default = next(l.split("=", 1)[1].strip() for l in Path("gradle.properties").read_text(encoding="utf-8").splitlines()
                   if l.startswith("mc="))
    versions = sorted((p.stem for p in Path("targets").glob("*.properties")), key=version_key)
    if not Path("build/compat/jar-classes").is_dir():
        sys.exit("Run ./gradlew build and copy build/classes/java/main to build/compat/jar-classes first")
    failed = []
    for mc in [default] + [v for v in versions if v != default]:
        print(f"::group::Minecraft {mc}", flush=True)
        if mc != default:
            # Only compiles: the jar from the default build is the one that ships.
            r = subprocess.run(["./gradlew", "compileJava", "compileDebuggerJava", "--no-daemon", f"-Pmc={mc}"])
            if r.returncode != 0:
                failed.append(f"{mc}: doesn't compile")
                print("::endgroup::")
                continue
        if subprocess.run([sys.executable, "-I", "tools/check_mixins.py", minecraft_jar(mc), mc]).returncode != 0:
            failed.append(f"{mc}: mixin targets missing")
        if mc != default:
            if subprocess.run([sys.executable, "-I", "tools/check_binary_compat.py", "build/compat/jar-classes",
                               "build/classes/java/main", mc]).returncode != 0:
                failed.append(f"{mc}: code compiles differently than in the jar")
            # The SBR-DEBUGGER addon is one jar for every version too (release.yml doesn't build it, so doesn't copy it).
            if Path("build/compat/debugger-classes").is_dir() and subprocess.run(
                    [sys.executable, "-I", "tools/check_binary_compat.py", "build/compat/debugger-classes",
                     "build/classes/java/debugger", mc]).returncode != 0:
                failed.append(f"{mc}: SBR-DEBUGGER compiles differently than in its jar")
        print("::endgroup::")
    if failed:
        for f in failed:
            print("::error::Minecraft " + f)
        sys.exit(1)
    print(f"The jar is good for Minecraft {', '.join(versions)}")


main()
