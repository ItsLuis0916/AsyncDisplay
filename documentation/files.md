# Files

All paths are relative to `plugins/AsyncDisplay/`.

| Path | Content | Hand edits |
|---|---|---|
| `objects/` | One YAML file per object | Reloaded live |
| `models/` | Model JSON files | Reloaded live |
| `images/` | Pictures for image holograms, see [Images](images.md) | Read when an image is loaded |
| `templates/`, `templates.yml` | Own and built-in reaction templates | Reloaded live |
| `rig/emotes.yml` | NPC emote clips, see [Emotes](emotes.md#writing-your-own-emotes) | `/display reload` |
| `config.yml` | Settings and defaults for new objects | `/display reload` |
| `messages.yml` | All messages | `/display reload` |
| `gui/hologram.yml` | Dialog layout, labels, icons and tooltips | `/display reload` |
| `gui/editor.yml` | Editor tool names and lore | `/display reload` |
| `seats.yml` | Stairs and slabs made sittable | `/display seat` or `/display reload` |
| `tour.yml` | Welcome tour stations, see [Welcome tour](tour.md) | `/display reload` |
| `tour-seen.yml` | Players who have seen the tour | |
| `backups/` | Object files from before an automatic conversion | |
| `mineskin.key` | Your MineSkin API key (alone in the file, keep it private) | restart or `/display reload` |
| `skins/` | Skin cache, rig parts in `skins/rig/` | |
| `editor/` | Inventories of players in editor mode | Do not edit |
| `trash/` | Deleted objects and templates, one folder per time | |
| `history.yml` | Undo history and the earlier versions of objects, with the time of each change. An unreadable one is kept as `history-broken-<time>.yml` | |

A broken object file is reported and left untouched. If a file was changed by hand while you edit the same object in
game, it is reloaded and nothing is overwritten.

Object, model and template files are watched with the operating system's file events: the folders are only read when
something changed, plus one full check every `store.full-scan-millis` (30 s). `store.watch-millis` (1 s) is how often
the events are looked at. Saving a file in an editor is enough, you do not need `/display reload`. A reload reads the object folder right away as well.

## Updates

`config.yml`, `messages.yml`, `gui/hologram.yml`, `gui/editor.yml` and `templates.yml` are updated on load. The plugin
keeps a copy of the version it shipped last in `.shipped/` and compares three ways:

- a key that is new is added,
- a value you never changed takes the new shipped value (texts, labels, defaults, whole lists such as the dialog
  buttons of a page),
- a value you changed stays yours, even when the update changes it,
- a key the update removed is removed if you never changed it,
- a key or section you deleted stays deleted.

The console says how many keys were added or updated. `.shipped/` is written by the plugin, do not edit it. Before it
exists (the first start with this version) only new keys are added, so a file from an older version keeps its old
texts until you delete it once (it is written again). Back up your edits first.

- A file you deleted is written again on the next start or `/display reload`.
- A file with a YAML mistake is not touched and not updated. The console, and the player who ran `/display reload`,
  get the file name, the line and the problem. Until you fix it, the plugin uses the built-in values for that file;
  a broken `config.yml` on `/display reload` keeps the settings that were loaded before.
- An updated file keeps your comments and the one-line rows of the shipped file (for example the
  `- { key: ..., type: ..., label: ... }` fields of a dialog page). Quotes can change, the values do not.

## An object file

`objects/<name>.yml`, one of `HOLOGRAM`, `NPC` or `MODEL`. The object keys are described in [Objects](objects.md). The
`id` is written by the plugin. JSON object files are read as well.

```yaml
id: 77de8d9a-8d77-49a3-9906-b1888222ff31
type: HOLOGRAM
content: TEXT
position:
  world: world
  x: -8.269
  y: -57.206
  z: 15.037
  yaw: 226.0
  pitch: 0.0
text:
  - "<#00BFFC>🏹 <b>DISCORD</b> 🏹"
  - "<gray><i>{{Server NPC}}</i>"
style:
  billboard: CENTER
  scale: 1.0
  view-distance: 128
  background: transparent
  shadow: true
attach:
  to: npc_discord
  offset:
    y: 2.05
```

Hex colours that start with `#` need quotes when they are a whole YAML value (`color: "#00BFFC"`).
