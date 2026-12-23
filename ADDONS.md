# Making an SB-Rat addon

An SB-Rat addon is a normal Fabric mod that links itself to SB-Rat. Linked mods show up in
**Tools › Addons** in SB-Rat's settings, where players can turn them on or off. Other mods aren't listed there.

## Link your mod

Add SB-Rat as a dependency and an `sbrat:addon` entrypoint in your `fabric.mod.json`:

```json
{
  "depends": { "sbrat": ">=0.29.0" },
  "entrypoints": {
    "sbrat:addon": ["com.example.myaddon.MyAddon"]
  },
  "custom": {
    "sbrat:addon": { "description": "One line players see in the Addons list." }
  }
}
```

```java
package com.example.myaddon;

import com.sbrat.api.SbRatAddon;

public final class MyAddon implements SbRatAddon {
	@Override
	public void onSbRatReady() {
		// SB-Rat has loaded its config and features. Set up your addon here.
	}
}
```

`onSbRatReady()` runs once on the client, after SB-Rat has finished loading. If it throws, SB-Rat logs it and
carries on, so one broken addon can't stop the game.

**No code to run?** Skip the entrypoint and only add `"custom": {"sbrat:addon": true}` (or the object with a
`description`). That's enough to be listed.

## What players see

- Your mod's name and version, and the `description` from `custom.sbrat:addon` (or your mod's own description).
- An **On / Off** switch. Off renames your jar to `.jar.disabled` so Fabric skips it; On renames it back. Changes
  apply on the next restart.
- Your addon can't be turned off while another running mod needs it, and a turned-off addon whose dependencies are
  missing says so.

## Compile against SB-Rat

`com.sbrat.api` is the part of SB-Rat meant for addons. Put the SB-Rat jar from a
[release](https://github.com/TheRatManPart2/sb-rat/releases) in your project, for example in `libs/`, and add it with
`modCompileOnly files("libs/sbrat-X.Y.Z.jar")`. Players install SB-Rat themselves.

## SBR-DEBUGGER

An addon for tracking down SB-Rat bugs, and a working example of one: its code is in `src/debugger`. Building SB-Rat
also builds it, as `build/debugger/SBR-DEBUGGER.jar`. Put it in your mods folder next to SB-Rat 0.30.1 or newer.

It records while you play. When something goes wrong, run `/sbrdebug save` (you can add a note) and it writes a text
file to `.minecraft/sbr-debugger/`.

| Command | What it does |
|---|---|
| `/sbrdebug save [note]` | Save a report. There's also a key for it, unbound until you pick one in Controls |
| `/sbrdebug mark <note>` | Put a note in the recording, like "bug happened here" |
| `/sbrdebug feature <name>` | Show what an SB-Rat feature remembers right now, like `events.Burrows` |
| `/sbrdebug hud` | Show or hide a small live box |
| `/sbrdebug folder` | Open the reports folder |
| `/sbrdebug clear` | Start the recording over |

**In a report:** chat, action bar, titles, clicks, menus with their items, particles, sounds, lag spikes, nearby
entities, the scoreboard and tab list, SB-Rat's settings and errors, what its features remember, and your mod list.
On Diana it also notes how far off each burrow guess was, and what appears around you after a dig.

**Not in a report:** what players write in chat, what you type after a command, your own name, and anything that looks
like an ID, a key or an email address. Other players' names can still show up in game messages. The addon has no
network code, so a report only leaves your computer if you send it.
