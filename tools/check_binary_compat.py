"""Checks that SB-Rat compiles to the same bytecode against two Minecraft versions, so the one jar (built against
the first) runs unchanged on the second.

    python -I tools/check_binary_compat.py <classes built for the jar> <classes built against another version> <mc>

Both arguments are build/classes/java/main folders. Any difference means some call compiles differently on the
other version: a method whose parameters or return type changed, a class that became a record or an interface,
or a constant javac copied in (InputConstants.KEY_* differ between 26.2 and 26.3; use com.sbrat.compat.Keys).
Those would crash or misbehave at runtime on that version, so route them through com.sbrat.compat.Compat, which
looks the call up by name when the game runs.
"""
import difflib
import re
import subprocess
import sys
from pathlib import Path

# Lines that name the file or its build, not what's in it.
SKIP = ("Classfile ", "  Last modified ", "  SHA-256 checksum ", "  MD5 checksum ", "  Compiled from ")
# An InnerClasses entry for someone else's nested class only records that class's modifiers (26.3 made
# Direction.Axis final instead of abstract); the JVM never checks them, so compare those entries without them.
FOREIGN_INNER = re.compile(r"^(\s+)[a-z ]*(#\d+= #\d+ of #\d+;\s+// \w+=class (?!com/sbrat/).*)$")


def normalize(line):
    m = FOREIGN_INNER.match(line)
    return m.group(1) + m.group(2) if m else line


def disassemble(root):
    files = sorted(p for p in Path(root).rglob("*.class"))
    out = {}
    # One javap for many files is much faster than one each; its output starts each class with "Classfile <path>".
    for i in range(0, len(files), 200):
        chunk = files[i:i + 200]
        r = subprocess.run(["javap", "-v", "-p", *map(str, chunk)], capture_output=True, text=True, check=True)
        current = None
        for line in r.stdout.splitlines():
            if line.startswith("Classfile "):
                current = Path(line[len("Classfile "):].strip()).resolve().relative_to(Path(root).resolve()).as_posix()
                out[current] = []
            elif current is not None and not line.startswith(SKIP):
                out[current].append(normalize(line))
    return out


def main():
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    base, other, mc = sys.argv[1], sys.argv[2], sys.argv[3]
    a, b = disassemble(base), disassemble(other)
    problems = 0
    for name in sorted(set(a) | set(b)):
        if name not in b:
            print(f"ONLY IN THE JAR BUILD: {name}")
            problems += 1
        elif name not in a:
            print(f"ONLY WHEN BUILT FOR {mc}: {name}")
            problems += 1
        elif a[name] != b[name]:
            problems += 1
            print(f"DIFFERS ON MINECRAFT {mc}: {name}")
            diff = list(difflib.unified_diff(a[name], b[name], "jar build", f"built for {mc}", n=2, lineterm=""))
            for line in diff[:60]:
                print("    " + line)
            if len(diff) > 60:
                print(f"    ... {len(diff) - 60} more lines")
    print(f"Compared {len(a)} classes against Minecraft {mc}: {problems} difference(s)")
    sys.exit(1 if problems else 0)


main()
