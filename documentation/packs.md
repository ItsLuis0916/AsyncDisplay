# Packs

A pack is one `.zip` file in `plugins/AsyncDisplay/packs/` that holds a group or a selection of objects. Copy it to
another server, or keep it as a backup of a build, and place it again wherever you stand.

## Saving a pack

- In the object list, open a group: the row next to it says **Save group as pack**.
- On the selection page (**Selected: N**): **Save as pack**. When every selected object is in the same group, the file
  is named after that group, otherwise `selection`.
- By command: `/display pack export <group|selection> [name]`. `selection` takes your selection, any other word a group.
  Without a name the file is called like the group.

An existing file is never overwritten: the new one gets `-2`, `-3` and so on. The chat answer names the file.

A pack contains:

| Part | Where in the zip |
|---|---|
| Every object of the group or selection, plus the objects attached to them (a label follows its NPC) | `objects/<name>.yml` |
| The cached skin of every NPC with a name or URL skin, so the new server does not download it again | `skins/<hash>.yml` |
| Every model file a model object uses | `models/<name>.json` |
| Your own emotes from `rig/emotes.yml` that the objects use (the built-in ones are on every server already) | `emotes.yml` |
| Name, format, plugin version, time, the original centre and facing, the lists above | `pack.yml` |

Positions are stored relative to the centre of the objects: the middle on x and z, the lowest point on y. Walk paths
move along. An attached object whose carrier is not in the pack is saved at the place where it is shown and loses its
link. All objects of a pack have to be in the same world.

## Placing a pack

**Packs** in the main menu lists every pack in the `packs` folder; a click places it like `here` below and closes the
menu. With no packs yet it says how to save one. `/display pack import <file> [here|original]` places the pack with its
centre `packs.place-distance` (3) blocks in front of you, so nothing lands inside you.

- `here` (the default) turns the whole pack with your view, in steps of `packs.turn-step` (90°): what faced the person
  who saved it now faces the way you look.
- `original` keeps the facing the objects had when they were saved.

Placing is one step in the history: `/display undo` removes every placed object at once.

- A name that is already taken gets `-2`, `-3` and so on. The chat lists every renamed object.
- A group that already exists on this server gets a suffix the same way, so the pack stays its own group.
- A model file with the same name and the same content is reused; with other content the pack's model is saved under a
  new name and the objects use it.
- Skins are added to the skin cache unless that skin is already there.
- New emotes are added to `rig/emotes.yml` before the objects are checked; existing ones are never replaced and the
  rest of the file stays as you wrote it. The plugin reloads once so they play. If the import is refused after
  that, `rig/emotes.yml` goes back to how it was. The import is one step of your own undo history.
- Objects whose click actions or reactions run console commands are listed in red. Check them before players can
  click them.

Every object is checked like a new object: a pack with an unknown item, entity or a broken value is refused as a whole
and nothing is placed.

`/display pack list` shows every pack with the number of objects and its size.

## Safety

A pack is data only. Before anything is placed the plugin checks the whole zip:

- Only `pack.yml`, `emotes.yml`, `objects/*.yml`, `skins/*.yml` and `models/*.json` with plain names are allowed. Any
  other entry (another folder, `..`, a jar, a class, a script) refuses the whole pack.
- Nothing from the zip is unpacked onto the disk under its own name; every file the plugin writes gets a name it
  checked itself.
- The pack file and its unpacked content are limited by `packs.max-bytes` (32 MiB), a single file by
  `packs.max-file-bytes` (8 MiB), the number of entries by `packs.max-files` (2000).
- A skin is only taken when its file name matches its source.
- The pack name in the command is limited to `a-z`, `0-9`, `_` and `-`, so it can only point into `packs/`.

Rig NPCs keep their skin, but the cut body parts (`skins/rig/`) are not in the pack: the new server makes them again
with its own MineSkin key.

## Settings

| Key | Default | Meaning |
|---|---|---|
| `packs.folder` | `packs` | Folder for packs inside the plugin folder |
| `packs.max-bytes` | `33554432` | Largest pack, packed and unpacked |
| `packs.max-file-bytes` | `8388608` | Largest single file inside a pack |
| `packs.max-files` | `2000` | Most entries in a pack |
| `packs.turn-step` | `90` | `here` turns in these steps; `0` turns by your exact view |
| `packs.place-distance` | `3.0` | How far in front of you the centre of the pack lands |
