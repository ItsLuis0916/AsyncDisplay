# Editor

![The create dialog](../assets/editor-dialog.jpg)

## Editor mode

`/display editor` (or **Editor mode** in the menu) switches the mode on and off. While it is on, your inventory is put
away and the hotbar holds nine tools:

| Slot | Tool | Input |
|---|---|---|
| 1 | Move | Right click grabs, scroll changes the distance, left click places. Sneak + right click centres on the block |
| 2 | Rotate | Right click grabs, scroll turns, left click places |
| 3 | Size | Right click grabs, scroll scales, left click places |
| 4 | Create | Right click opens the create dialog, the object appears where you look. Sneak + right click clones the aimed object. Sneak + swap hands captures display entities into a model |
| 5 | Edit | Right click opens the aimed object |
| 6 | Delete | Right click asks, then moves the object to the trash |
| 7 | Undo / Redo | Left click undoes, right click redoes |
| 8 | Grid | Right click toggles the grid, sneak + right click opens the editor settings |
| 9 | Exit editor | Click leaves the mode |

While you hold an object the scroll wheel does not change the slot. Sneak + scroll switches between Move, Rotate and
Size, swap hands toggles the grid, drop cancels the grab. While a path is being recorded, a left click with a tool adds
a waypoint. Rotating a hologram sets its billboard to `FIXED`.

Only in this mode you can fly, every object has a small name above it (also invisible ones) and the aimed or held
object glows. Your game mode stays as it is.

![The editor tools in the hotbar](../assets/editor-tools.jpg)

### Your inventory is safe

Your inventory (including armor, off hand and the item on the cursor) is written to `editor/<uuid>.yml` before it is
cleared. It comes back when you leave the mode, log out, die or the plugin stops, and after a crash on your next join.
The file is deleted only after the inventory was restored. While the mode is on you cannot drop, move or pick up items,
and the tools cannot leave your hotbar.

Tool materials and item models are under `editor.tools` in `config.yml`, names and lore in `gui/editor.yml`.

```yaml
editor:
  tools:
    move: { material: BLAZE_ROD, model: "" }
    rotate: { material: CLOCK, model: "" }
```

## Dialogs

`/display` without arguments opens the object list. From there you can create objects, switch the editor mode, change
editor settings and open any object. An object's dialog links to its pages (text, style, position, animation,
reactions and so on) and offers actions such as grab, move here, teleport, duplicate, undo and delete. Every button has
a hover tooltip with what it does and the current value.

**Esc** closes a dialog the same way its exit button does: on a sub page it goes back one level, on the first page it
closes. Input that was not saved is discarded.

### `/npc` and `/hologram`

`/npc` opens the menu straight in the NPC list and `/hologram` in the hologram list. `/npc <name>` and
`/hologram <name>` open the editor of that object; the name completes with Tab (only objects of that type). Both need
`asyncdisplay.admin`, like `/display`. They are switched with `commands.npc` and `commands.hologram` in `config.yml` (a
restart applies it). If another plugin already owns the label (FancyNpcs, FancyHolograms), that plugin keeps it and
AsyncDisplay's command stays reachable as `/asyncdisplay:npc` and `/asyncdisplay:hologram`.

### Lines editor

Every multi-line field (hologram text, frames, NPC name, Bedrock text, chat messages, replacement text, click actions,
waypoints) has a **Lines** button. It opens the lines one at a time: the list on top is numbered and shows each line
rendered like in game (colours, bold, heads, placeholders filled in for you), the chosen line is marked. Type into the
line, pick another line with the slider and use **Add**, **Remove**, **Move up**, **Move down** or **Go to line**;
**Save** writes all lines and goes back.

Colour fields show a swatch of the current colour and of every preset. The glow colour of a `GLOW` reaction is picked from
a small palette (names plus Discord blue and Store green) or typed as a name or `#RRGGBB`.

### Emote preview

**Preview** appears on every page that picks an emote (idle emote, rig idle animation, an `EMOTE` reaction). It plays the
emote you just picked on that NPC, only for you, and reopens the page with your unsaved choices. An NPC without a rig
plays what it would really play (for example a swing) and the page says so. The Emotes page plays an emote right away.

The layout of the dialogs (labels, icons, tooltips, button lists) is in `gui/hologram.yml`; the list size and widths are
under `dialog` in `config.yml`, see [Config reference](config.md#dialog).

## Grid and Center

- **Editor settings** (in the dialogs) turns grid snapping on and sets the move step (default choices 1, 0.5, 0.25
  blocks) and turn step (15 or 45 degrees). The setting is stored per player and applies while you hold an object.
- `/display center <name>` (or **Center on block**) moves an object to the centre of its block.

## Undo and trash

- `/display undo` reverts changes, creations, deletions and imports. The Undo tool can also redo. The history keeps
  `store.undo-limit` steps (default 50) in `history.yml`.
- Deleted objects and deleted templates are moved to `trash/<timestamp>/`, not erased.

## Changing a file while you edit it

A broken object file is reported and left untouched. If a file was changed by hand while you edit the same object in
game, it is reloaded and nothing is overwritten.
