"""Builds SB-Rat's dungeon room index: every room file at one pinned Skyblocker commit, with its sha256 and size.

Hashes are taken from the git blobs (what raw.githubusercontent.com serves), not the working tree.
"""
import hashlib, subprocess, sys

repo, commit, out = sys.argv[1], sys.argv[2], sys.argv[3]
base = 'src/main/resources/assets/skyblocker/dungeons/catacombs/'
tree = subprocess.run(['git', '-C', repo, 'ls-tree', '-r', commit, base], capture_output=True, check=True, text=True).stdout
lines = []
for row in tree.splitlines():
    meta, path = row.split('\t', 1)
    mode, kind, blob = meta.split()
    rel = path[len(base):]
    if '/' not in rel or not (rel.endswith('.skeleton') or rel.endswith('.json')):
        continue
    data = subprocess.run(['git', '-C', repo, 'cat-file', 'blob', blob], capture_output=True, check=True).stdout
    lines.append('%s %s %d' % (rel, hashlib.sha256(data).hexdigest(), len(data)))
lines.sort()
with open(out, 'w', newline='\n') as f:
    f.write('# Dungeon room files from Skyblocker (github.com/SkyblockerMod/Skyblocker) at commit %s.\n' % commit)
    f.write('# SB-Rat downloads these at runtime and checks each against its sha256; they are not bundled.\n')
    f.write('# <shape>/<file> <sha256> <bytes>\n')
    for l in lines:
        f.write(l + '\n')
print(len(lines), 'files,', sum(int(l.split()[2]) for l in lines), 'bytes')
