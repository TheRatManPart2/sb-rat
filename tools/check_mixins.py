"""Checks that every mixin in src/main/java/com/sbrat/mixin points at classes, methods and fields that exist in
the Minecraft jar we build against. Mixins are only checked by Minecraft at startup (and SB-Rat's are required,
so a missing target crashes the game), so this catches a Minecraft update breaking one at build time instead.

Usage: python -I tools/check_mixins.py <minecraft jar> <minecraft version>
(checks src/main/java/com/sbrat/mixin and the debugger addon's mixins; a mixin marked @OnlyOnMinecraft for other versions is skipped)
"""
import re
import subprocess
import sys
from pathlib import Path


def javap(cp, cls, cache={}):
    if cls not in cache:
        r = subprocess.run(["javap", "-p", "-cp", cp, cls], capture_output=True, text=True)
        cache[cls] = r.stdout if r.returncode == 0 else None
    return cache[cls]


def has_member(listing, name, field):
    # methods: " name(" ; fields: " name;" (constructors use the class name, "<init>" is never targeted here)
    return re.search(r"[ .]" + re.escape(name) + (r";" if field else r"\("), listing) is not None


def version_key(v):
    """"26.3-alpha" -> ((26, 3), 0); "26.3" -> ((26, 3), 1): a pre-release sorts before its release."""
    core, _, pre = v.partition("-")
    nums = tuple(int(x) for x in core.split("."))
    nums += (0,) * (3 - len(nums))
    return nums, 0 if pre else 1


def matches(predicate, mc):
    """The small part of Fabric's version predicates @OnlyOnMinecraft uses: space-separated >=, >, <=, <, =."""
    have = version_key(mc)
    for term in predicate.split():
        op = re.match(r"(>=|<=|>|<|=)?", term).group(1) or "="
        want = version_key(term[len(op) if term[0] in "<>=" else 0:])
        if not {">=": have >= want, "<=": have <= want, ">": have > want, "<": have < want, "=": have == want}[op]:
            return False
    return True


def main():
    cp, mc = sys.argv[1], sys.argv[2]
    dirs = [Path("src/main/java/com/sbrat/mixin"), Path("src/debugger/java/com/sbrat/debugger/mixin")]
    problems = []
    skipped = []
    for f in sorted(f for d in dirs if d.is_dir() for f in d.glob("*.java")):
        text = f.read_text(encoding="utf-8")
        only = re.search(r"@OnlyOnMinecraft\(\s*\"([^\"]+)\"", text)
        if only and not matches(only.group(1), mc):
            skipped.append(f.name)
            continue
        imports = dict((m.group(2), m.group(1) + m.group(2)) for m in re.finditer(r"^import ([\w.]+\.)(\w+);", text, re.M))
        targets = []
        m = re.search(r"@Mixin\(\s*targets\s*=\s*\"([^\"]+)\"", text)
        if m:
            targets.append(m.group(1).replace("/", "."))
        for cls in re.findall(r"@Mixin\(\s*(?:value\s*=\s*)?\{?\s*([\w.,\s]+?)\.class", text):
            targets.append(imports.get(cls, cls))
        if not targets:
            continue
        listings = {}
        for t in targets:
            listing = javap(cp, t)
            if listing is None:
                problems.append(f"{f.name}: class {t} not found")
            listings[t] = listing or ""
        combined = "\n".join(listings.values())

        def need(name, field, what):
            if not has_member(combined, name, field):
                close = sorted({l.strip() for l in combined.splitlines() if name.lower()[:4] in l.lower()})[:8]
                hint = ("; similar: " + " | ".join(close)) if close else ""
                problems.append(f"{f.name}: {what} '{name}' not found in {', '.join(targets)}{hint}")

        for group in re.findall(r"method\s*=\s*(\"[^\"]*\"|\{[^}]*\})", text):
            for selector in re.findall(r"\"([^\"]+)\"", group):
                name = selector.split("(", 1)[0]
                need(name, False, "method")
                # A bare name only ever matches the first method of that name, so with overloads it can pick
                # the wrong one (26.3 added a second slotClicked): those need the full signature.
                overloads = len(re.findall(r"[ .]" + re.escape(name) + r"\(", combined))
                if "(" not in selector and not name.endswith("*") and overloads > 1:
                    problems.append(f"{f.name}: method '{name}' has {overloads} overloads in {', '.join(targets)}; give its full signature")
        for name in re.findall(r"@Accessor\(\s*\"(\w+)\"", text):
            need(name, True, "field")
        for name in re.findall(r"@Invoker\(\s*\"(\w+)\"", text):
            need(name, False, "method")
        for owner, name in re.findall(r"target\s*=\s*\"L([\w/$]+);(\w+)[(:]", text):
            listing = javap(cp, owner.replace("/", "."))
            if listing is None or not has_member(listing, name, False) and not has_member(listing, name, True):
                problems.append(f"{f.name}: call target {owner}.{name} not found")
    for p in problems:
        print("MIXIN TARGET MISSING:", p)
    if skipped:
        print(f"Skipped (not for Minecraft {mc}): {', '.join(skipped)}")
    print(f"Checked mixins in {", ".join(map(str, dirs))}: {len(problems)} problem(s)")
    sys.exit(1 if problems else 0)


main()
