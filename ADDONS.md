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
