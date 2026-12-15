# Permissions

| Permission | Default | Grants |
|---|---|---|
| `asyncdisplay.admin` | op | The command, the dialogs and the editor mode; `/tour start` and `/tour reset` |
| `asyncdisplay.tour` | everyone | `/tour` and the first-join [welcome tour](tour.md) |

`/npc` and `/hologram` use the same permission.

Viewing objects and clicking them needs no permission. `/display` (alias `/ad`) is registered with
`asyncdisplay.admin`, so players without it cannot see or run any subcommand.

Give it to a group with your permission plugin, for example with LuckPerms:

```
/lp group builder permission set asyncdisplay.admin true
```
