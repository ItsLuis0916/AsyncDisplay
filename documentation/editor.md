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
| 7 | Undo / Redo | Right click undoes your last step, left click redoes it |
| 8 | Grid | Right click toggles the grid, sneak + right click opens the editor settings |
| 9 | Exit editor | Click leaves the mode |

While you hold an object the scroll wheel does not change the slot. Sneak + scroll switches between Move, Rotate and
Size, swap hands toggles the grid, drop cancels the grab; the action bar names these keys while you hold something.
While a path is being recorded, a left click with a tool adds a waypoint. Rotating a hologram sets its billboard to
`FIXED`.

**Grab** on an object's page (or `/display grab <name>`) turns editor mode on for you if it was off. Once you place or
cancel that grab, editor mode switches off again and your inventory comes back.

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
    move: { material: BREEZE_ROD, model: "" }
    rotate: { material: CLOCK, model: "" }
```

## Dialogs

`/display` without arguments opens the main menu: one button per kind with its count, in the words of **New object**
(Text, Item, Block, Image or QR code, NPC, Menu, and Model when there is one; a kind with nothing in it is left out),
then **Search** and **New object**. Lists are sorted nearest first. After a delete the list or main menu shows
**Undo delete**. From there you can create objects, switch the editor mode, change editor
settings and open any object. `/display edit` without a name opens the object you look at, or else the nearest one
within `dialog.edit-radius` (8) blocks.

The title of every page is the path to it, for example *test_shop ▷ Style* or *test_shop ▷ Reactions ▷ Reaction 2*.
An object's page has at most six big areas:

| Area | Holograms | NPCs | Models | Menus |
|---|---|---|---|---|
| **Look** | Text, item, block or image | Skin, name, pose, **Equipment**, **Copy my equipment**, the label above it | Model, the label above it | Pages and buttons |
| **Style** | Size, facing, background, view | Glow, size, view distance, click box | Size, view distance | Size, facing, layout, sizes, colours, hover |
| **Reactions** | yes | yes | yes | - |
| **Emotes** | - | Standing, comes near, looked at, on click | - | - |
| **Position** | Grab, Move here, Teleport, Center, **Exact position**, **Follows** | the same plus *Sits on* | the same | the same |
| **More** | Animation, Bedrock, Collision, Duplicate, Copy to, Versions, Undo, Delete | Looking at players, Rig, Walk path, Bedrock, Collision and the same actions | Animation, Bedrock, Collision and the same actions | Sounds, In front of an NPC, Duplicate, Versions, Undo, Delete |

A hologram that follows an NPC or model opens **Follows** from **Position**. Every button has
a hover tooltip with what it does and the current value. The **Text** page of a text hologram links to its **Pages**
and **Text effect** (typewriter, rainbow and the others) and has **Countdowns**. **Play effect** there saves, hides the menu for
`dialog.effect-preview-ticks` (80) so you see the effect from its start, then opens the page again; **Play sound** only
plays the typed sound. Everything that happens on look, near or click is on **Reactions**, sorted by when it happens
(see [Reactions](reactions.md#in-the-editor)). The **Style** page of an item or block hides the fields that
only change text (alignment, wrapping, text opacity and shadow, background).

**Look ▷ Pages ▷ Transition** has four fields: **Type** (a list of the fold transitions, each with one sentence what it
does, and *None*), **Duration**, **Direction** and **Sound**; **More** holds the **Speed curve**. Direction shows only
for types that have one (Roll: up or down, Cube, Swing, Push, Spin in: left or right) and only on boards whose pages turn
for all players; where each player turns their own page the line *Direction follows the button* stands there instead.
Slide and the fade settings are no longer offered; files that use them keep working and keep their values.

A hologram can change what it shows: the **Look** page of a text, item, block or image has a **Shows: ...** button. It opens a
list with **Text**, **Item**, **Block** and **Image** under each other; one click switches and opens the new Look page.
The fields of the old kind stay saved (switch back and your text is still there), fields the new kind lacks get the
values from `defaults.<kind>` in config.yml. Style (size, facing, view distance) is kept. It is one undo step, and it
is a plain button list, so it works the same in a Bedrock form.

New objects appear `create.distance` blocks in front of you. When a wall, a tree or a fence is closer, they stop
`create.wall-gap` blocks in front of it instead of inside it. When another object already stands there, the new one is
placed beside it (`create.free-*`), so objects created in a row do not pile up on one point.

**Versions** on an object's page lists its earlier states, newest first. Each button names what it undoes (*Before 10:51
· undoes Style, Pages*): bringing back a state also takes back every change made after it.

Sliders always name their unit: centimetres for small moves, blocks for distances, % for sizes and text visibility
(stored as `style.opacity` 0-255), seconds or milliseconds for times and blocks per second for walking. Labels avoid
engine words: *Speed curve* is the easing, *Click area* the hit box, *Width from the middle* a half width, *Seen from up
to* the view distance (an object without its own value uses `render.default-view-distance`).

**Esc** closes a dialog the same way its exit button does: on a sub page it goes back one level, on the first page it
closes. The exit button says where it leads (**Back: Main menu**, **Back: List**, **Back: npc_shop**), so an object
opened from the list goes back to that list, and one opened with `/display edit` or the Edit tool closes. Input that was
not saved is discarded. Buttons that open the same page again, like the previews, and a refused **Save** keep what you
typed. The main menu always has **Close**. Titles show the path: lists *AsyncDisplay ▷ NPC*,
objects *NPC ▷ npc_shop ▷ Style*. Results of a search go back to the list the search started from, with its filter.
**Previous page** and **Next page** only show where there is a page to go to.

### Object list

**Search** matches every word against the name, the type (`npc`, `hologram`, `model`, and `text`, `item` or
`block` for holograms) and the text. `type:npc` shows only NPCs. `/display list all <text>` does the same in chat,
`/display search <text>` is short for it.

### Label above an NPC

On the **Look** page of an NPC or model, **New hologram above** makes a label that follows it; with a label the page
shows **Edit <label>** instead. Which NPC or model a hologram follows is set in one place, on the hologram: **Position ▷
Follows** picks the carrier (or *Nothing* to let it go) and sets **Height above the head** with a slider. Each page says whether it counts for the NPC and its label
together or only for the hologram. Details: [Attach in the editor](objects.md#in-the-editor).

### `/npc` and `/hologram`

`/npc` opens the menu straight in the NPC list and `/hologram` in the hologram list. `/npc <name>` and
`/hologram <name>` open the editor of that object; the name completes with Tab (only objects of that type). Both need
`asyncdisplay.admin`, like `/display`. They are switched with `commands.npc` and `commands.hologram` in `config.yml`
(`/display reload` applies it). If another plugin already owns the label (FancyNpcs, FancyHolograms), that plugin keeps it and
AsyncDisplay's command stays reachable as `/asyncdisplay:npc` and `/asyncdisplay:hologram`.

### Copy to...

**Copy to...** on an object's page (or `/display copy <from> <to...> [reactions|style|all]`, default `all`) copies its
reactions, its style or both to one or more other objects. Which keys each part covers is set under `copy.parts` in
`config.yml` (style = `style` and `glow`). All targets change in one step, so `/display undo` takes the whole copy back.

```
/display copy npc_kits npc_shop npc_sell style
/display copy npc_kits npc_shop reactions
```

### Lines editor

Every multi-line field (hologram text, frames, NPC name, Bedrock text, chat messages, replacement text,
waypoints) has an **Edit line by line** button (**Line by line: <field>** when a page has more than one). It opens the lines one at a time: the list on top is numbered and shows each line
rendered like in game (colours, bold, heads, placeholders filled in for you), the chosen line is marked. Type into the
line, pick another line with the slider and use **Add**, **Remove**, **Move up**, **Move down** or **Go to line**;
**Save** writes all lines and goes back.

Colour fields show a swatch of the current colour and of every preset. The glow colour of a `GLOW` reaction is picked from
a small palette (names plus Discord blue and Store green) or typed as a name or `#RRGGBB`.

### Sound preview

**Play** sits next to every sound field (a `SOUND` reaction, the transition sound, the text effect sound). It plays the
sound you typed, with its volume and pitch, only for you, and reopens the page with your unsaved entries.

### Choose sound

**Choose sound** next to a sound field opens a list like the emote picker: first a kind (**Menu**, **Notes**, **Reward**,
**Warning**, **Doors and blocks**, **Magic**, **Animals**, **Monsters**, **Nature**), then the sounds of it. One click on a sound
puts it into the field, plays it once for you and goes back to the page with your unsaved entries; **Save** keeps it. A volume
and pitch you typed stay, only the sound changes. The kinds and sounds are the `sound-groups` list in `gui/hologram.yml`;
you can still type any other sound key into the field. It is only buttons, so it works the same in a Bedrock form. A page
with several sound fields (menu sounds) has one **Choose sound: ...** button per field.

### Skin preview

**Preview skin** next to the `skin` field of an NPC looks the typed player name up before you save. One click is enough: the
page updates by itself with the head, or says that the skin could not be loaded.

### Entity type and glow

**Entity type** on the **Look** page is a choice of common types with `player` first. The list is the `options` of the
`entity` field in `gui/hologram.yml`. Any other type written in the object file stays and is shown as the selected choice.

The glow on the **Style** page of an NPC is on all the time, its colour is `aqua` unless set. The glow while a player looks at
the NPC is a reaction with its own colour.

### Emotes page

An NPC has one **Emotes** page with fixed moments: **Standing**, **Every few seconds**, **When someone comes near**,
**When looked at** and **On click**. Each shows its emote (*On click: Nod*); a click opens the emote picker for exactly
that moment, and **Use** saves it at once. **No emote** clears the moment. **Standing** is the endless loop of a rigged
NPC (`rig.idle`) and only shows when the NPC has smooth moves. **Every few seconds** is for every NPC (`emote.idle`);
how often is the slider on the same page (`emote.idle-seconds`). The last three are `EMOTE` reactions with that
trigger; on the Reactions page they show as a hint like *Wave (Emotes)* that opens this page.

### Emote picker

The picker opens from the Emotes page (and from an `EMOTE` reaction that is not one of the four moments). It shows the emotes sorted by kind: Gestures, Dances, Sitting, With tools and Posture, plus
Own emotes for clips a server added to `rig/emotes.yml`. Each emote has an icon, and its tooltip says in one sentence
what it does and how it plays without a rig.

- The first page shows the kinds as big buttons (Greet, Dance, Sit, Tools, Pose, Own), only kinds this NPC can play.
- A kind opens its emotes (path like *npc ▷ Emotes ▷ Standing ▷ Dance*), the current one marked (▶). A click sets that
  emote right away and goes back to the Emotes page; **No emote** clears the moment.
- Only emotes the NPC can play are listed. Without smooth moves (the rig) the ones that need it are left out; **Smooth moves: turn on** right
  there switches the rig on (needs the MineSkin key) and shows them.

To just watch an emote once, use `/display emote <npc> <emote>`.

The layout of the dialogs (labels, icons, tooltips, button lists) is in `gui/hologram.yml`; the list size and widths are
under `dialog` in `config.yml`, see [Config reference](config.md#dialog).

## Grid and Center

- **Editor settings** (in the dialogs) turns grid snapping on and sets the move step (default choices 1, 0.5, 0.25
  blocks) and turn step (15 or 45 degrees). The setting is stored per player and applies while you hold an object.
- `/display center <name>` (or **Center on block**) moves an object to the centre of its block.

## Undo and trash

- **Versions** on an object's page lists its earlier states from `history.yml`, newest first; every button shows the
  time and the parts that changed then (Text, Pages, Style, ...), the tooltip the exact keys (up to `dialog.versions.max`, time as `dialog.versions.time-format`). A click brings that state back; the
  restore is a change of its own, so `/display undo` takes it back. Entries written before this version have no time and
  show as an older change.
- `/display undo` reverts changes, creations, deletions and imports. Its message names the parts it took back
  (`Undone on npc_shop: Skin, Reactions. It was your own step.`). The Undo tool can also redo. The history keeps
  `store.undo-limit` steps (default 50) per player in `history.yml`.
- Every player has an own history, and so do the console and plugins using the API: undo never takes back someone
  else's step. An undo only reverts the keys of that step, so what someone else changed on the same object afterwards
  stays. If they changed the same keys, the step is dropped and the message says so. Steps saved before this version
  belong to nobody and can only be restored through **Versions**.
- Deleted objects and deleted templates are moved to `trash/<timestamp>/`, not erased.

## Changing a file while you edit it

A broken object file is reported and left untouched. If a file was changed by hand while you edit the same object in
game, it is reloaded and nothing is overwritten. If somebody else moved or changed the reaction or page you have open,
**Save**, **Up**, **Down** and **Remove** do nothing and say so.
