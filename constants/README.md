# constants/

Data files SB-Rat fetches at runtime.

## scammers.json

The community list of known scammers / ratters. SB-Rat **warns** when a listed player is in your lobby
or talking in chat — it never hides messages, kicks, or acts for you. Players can also keep their own
list with `/sbr scammer add|remove|list` (stored in `config/sbrat/scammers-local.json`); the two lists
are merged and the local one wins on a conflict.

Format — an object with a `scammers` array (a bare array also works). Each entry:

| Field | Required | Notes |
|---|---|---|
| `uuid` | one of uuid/name | 32 hex digits, dashes optional. Authoritative: survives name changes. |
| `name` | one of uuid/name | Minecraft username (`[A-Za-z0-9_]`, 1–16). Fallback match; changes when the player renames. |
| `reason` | no | Short text shown in the warning, e.g. `"RAT link in /ah chat"`. |

```json
{
  "scammers": [
    { "uuid": "0123456789abcdef0123456789abcdef", "name": "SomeRatter", "reason": "fake giveaway RAT link" }
  ]
}
```

Prefer a `uuid` where you can: names change, UUIDs don't. Keep entries evidence-based — a warning here
accuses a real player. The mod caps the list and ignores malformed entries.
