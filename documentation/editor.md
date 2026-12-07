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
| 5 | Edit | Right click opens the aimed object. Sneak + right click selects or unselects it, sneak + left click opens the selection |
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
    move: { material: BLAZE_ROD, model: "" }
    rotate: { material: CLOCK, model: "" }
```

## Dialogs

`/display` without arguments opens the main menu: buttons for holograms, NPCs and models with their counts,
**Nearby**, **Search** and **New object**. From there you can create objects, switch the editor mode, change editor
settings and open any object. **Packs** lists the saved packs, a click places one in front of you (see
[Packs](packs.md)); **Statistics** shows the most looked at objects of the last 7 days, a click opens one (see
[Statistics](statistics.md)). The NPC list (`/npc`) starts with **New NPC**, which opens the NPC assistant. `/display edit` without a name opens the object you look at, or else the nearest one
within `dialog.edit-radius` (8) blocks. An object's dialog links to its pages (text, style, position, animation,
reactions and so on) and offers actions such as grab, move here, teleport, duplicate, undo and delete. Every button has
a hover tooltip with what it does and the current value. The **Text** and **Pages** pages of a text hologram link straight
to its **Text effect** (typewriter, rainbow and the others). **Play effect** there saves, hides the menu for
`dialog.effect-preview-ticks` (80) so you see the effect from its start, then opens the page again; **Play sound** only
plays the typed sound. **Click hint** (the text above the hotbar while a player looks at a clickable object) sits next
to **Reactions** on the first page of holograms, NPCs and models. The **Style** page of an item or block hides the fields that
only change text (alignment, wrapping, text opacity and shadow, background).

New objects appear `create.distance` blocks in front of you. When a wall, a tree or a fence is closer, they stop
`create.wall-gap` blocks in front of it instead of inside it.

**Versions** on an object's page lists its earlier states, newest first. Each button names what it undoes (*Before 10:51
· undoes Style, Pages, Group*): bringing back a state also takes back every change made after it.

Sliders always name their unit: centimetres for small moves, blocks for distances, % for sizes and text visibility
(stored as `style.opacity` 0-255), seconds or milliseconds for times and blocks per second for walking. Labels avoid
engine words: *Speed curve* is the easing, *Click area* the hit box, *Width from the middle* a half width, *Seen from up
to* the view distance (an object without its own value uses `render.default-view-distance`).

**Esc** closes a dialog the same way its exit button does: on a sub page it goes back one level, on the first page it
closes. The exit button says where it leads (**Back: Main menu**, **Back: List**, **Back: npc_shop**), so an object
opened from the list goes back to that list, and one opened with `/display edit` or the Edit tool closes. Input that was
not saved is discarded. After **Save** on a sub page the exit button turns into **Done**: it and Esc close the menu
and take you back to the game, **Back: ...** stays as a button next to Save. Results of a search go back to the list the search started from, with its filter.
**Previous page** and **Next page** only show where there is a page to go to.

### Object list, groups and favourites

Each object can be in one group (`group:` in its file). Pick it on the object's **Group** page from the groups that
exist already, or type a new name there (`a-z`, `0-9`, `_` and `-`; spaces become `-`). `/display group <name> <group>`
does the same, `none` takes the object out of its group. Objects without `group:` are in no group; nothing is grouped
for you.

An attached hologram takes the group of its NPC or model when you attach it, and when an NPC or model changes its group,
everything attached to it follows in the same step (one `/display undo` takes it all back).

As soon as one group exists, the list shows a row per group with the number of objects. In a list of one type
(holograms, NPCs) a row says `(2 of 4)` when the group also holds objects of other types. A group row always starts a new
line of the list and takes the whole line, its objects follow below it. Click a row to open or close it. Long names are cut at the end.
Groups start closed, **No group** comes last and starts open. Every named group row has **Shown when...** next to it,
the group's schedule; it is there also while the group is hidden, so a hidden group comes back from the list.
**Add to favourites** on an object's page puts it into the **Favourites** row at the top of your list, **Remove from
favourites** takes it out. New objects are never favourites. Favourites belong to you, other admins keep their own
(they are stored on your player by name, not in the object file, so starring something is not a change and never lands
in the undo history; an object made later under a starred name shows the star again).

**Search** matches every word against the name, the group, the type (`npc`, `hologram`, `model`, and `text`, `item` or
`block` for holograms) and the text. `group:shop` shows only that group, `group:none` the objects without a group,
`type:npc` only NPCs. A search shows a plain list, favourites first. `/display list group:shop` does the same in chat,
`/display search <text>` is short for `/display list all <text>`.

### Show a group only at set times

A whole group can be turned off, or shown only on some dates, weekdays or hours, for example Christmas decorations from
01.12. to 26.12. every year, or a market NPC only on weekends. On an object's **Group** page, **Shown when...** opens
these settings for its group:

- **Shown**: off hides the group for everyone, whatever the schedule says.
- **Dates**: `01.12.-26.12.`, a single day `24.12.`, or with years `20.12.2026-06.01.2027`. Ranges over New Year work.
  **Repeat every year** ignores the year; dates with a year are used once.
- **Weekdays**: one switch per day. All on means every day.
- **Hours**: `18:00-23:00`, also over midnight (`22:00-02:00`). Server time, the page shows the current one.

Every condition you set must fit; an empty one always fits. Hidden objects are gone for all players: no packets, no
reactions, no clicks, no seats. They stay in the list and can be edited. The schedule is checked every minute, a change
on the page applies at once. In the list a hidden group says **hidden**, a group with a schedule that is shown right now
says **on a schedule**.

The same from chat or the console:

| Command | Does |
|---|---|
| `/display group-visible <group>` | Tells whether the group is shown now, and its schedule |
| `/display group-visible <group> on\|off` | Shows or hides it |
| `/display group-visible <group> schedule` | Opens the page (console: same as without `schedule`) |
| `/display group-visible <group> schedule dates 01.12.-26.12. [once]` | Sets the dates, `once` for one time only |
| `/display group-visible <group> schedule days sat,sun` | Sets the weekdays (`mon` to `sun`) |
| `/display group-visible <group> schedule time 18:00-23:00` | Sets the hours |
| `/display group-visible <group> schedule dates\|days\|time all` | Drops one condition, `schedule clear` drops all |

Saved in `groups.yml`, one entry per group that is not simply shown. You can edit the file by hand; it is read again
within a minute.

```yaml
christmas:
  visible: true
  schedule:
    dates: 01.12.-26.12.
    yearly: true
    days: [ SATURDAY, SUNDAY ]
    time: 18:00-23:00
```

### Edit several objects together

The selection belongs to you and lasts until you log out. There are three ways to fill it:

- **Select several** in the object list switches the list to ticking: a click on an object ticks or unticks it, and
  every group row gets an **All in ...** row next to it that selects or unselects the whole group, also while the group
  is closed. A list without groups, such as search results, starts with **All results**. Ticking ends when you leave
  the list (search included).
- In editor mode, sneak + right click with the Edit tool selects or unselects the object you look at. Chat confirms it
  with the new count (*Selected npc_shop (4 selected)*). When you switch editor mode on while objects are still
  selected from before, chat says how many, with a click that clears them.
- `/display select <name>`, `/display select group:<name>`.

Selected objects glow yellow (`editor.highlight.selection-color`), only for you, also outside editor mode and also while
you look at them, so they do not look like the object's own glow or the aqua glow of the aimed object. As long as something is selected the list shows **Selected: N** instead of
**Select several**. That button, sneak + left click with the Edit tool or `/display select` opens the selection page:

- **Edit together** shows one form with group, view distance and size, and the settings some of the objects have: glow
  and glow colour for NPCs, the background for holograms, the range of their reactions. Such a field says *(only 2 of
  them)* and changes only those. A field whose objects differ says *different* and keeps each value until you change it.
  Three sliders move every object by the same number of blocks, seen from you: right or left, up or down, away or closer
  (snapped to the nearest compass direction). Walk paths move along. An attached hologram only moves with its NPC or
  model, its height stays as set on its **Follows** page (side offsets under **Advanced: side and exact height**). The
  chat line counts it: *3 objects changed, 1 of them moves with their NPC or model*.
- **Delete all** asks once, then moves all files to the trash.
- **Select more** opens the list in ticking mode, **Clear selection** unselects everything.
- **Save as pack** writes the selection with its skins and own emotes into one zip in `packs/`, see [Packs](packs.md).
  An open group in the list has the same button next to it as **Save group as pack**.

Every save and every delete of the selection is one step in the history: one `/display undo` takes back all objects of
it. Changing the group of an NPC or model also moves its attached objects into that group in the same step.

### Label above an NPC

On an NPC or model page, **New hologram above** makes a label that follows it and **Choose hologram** attaches one of
the free holograms nearby. On the hologram, **Follows** picks the carrier and sets **Height above the head** with a
slider; **Detach** on the NPC page lets the label go again. Each page says whether it counts for the NPC and its label
together or only for the hologram. Details: [Attach in the editor](objects.md#in-the-editor).

### `/npc` and `/hologram`

`/npc` opens the menu straight in the NPC list and `/hologram` in the hologram list. `/npc <name>` and
`/hologram <name>` open the editor of that object; the name completes with Tab (only objects of that type). Both need
`asyncdisplay.admin`, like `/display`. They are switched with `commands.npc` and `commands.hologram` in `config.yml` (a
restart applies it). If another plugin already owns the label (FancyNpcs, FancyHolograms), that plugin keeps it and
AsyncDisplay's command stays reachable as `/asyncdisplay:npc` and `/asyncdisplay:hologram`.

### Spawn NPC

**Spawn NPC** (in the create dialog, or `/npc create [name]`) builds a whole spawn NPC in one step: an NPC with a rig
(idle `breathe`), looking at players within 30 blocks, plus a hologram attached 2.05 blocks above it (see
[Attach in the editor](objects.md#in-the-editor)). It asks for name,
title, colour (palette or own name / `#RRGGBB`), a symbol next to the title (the short list `symbols:` in the template,
names from `gui/symbols.yml`, or none), two hologram lines, what a click does (a command or a chat message), skin
(`viewer` = every player sees their own) and the emote when someone comes near. A name typed in the create dialog is
carried over. **Create** sits in the footer next to **Back**, so it is reached without scrolling.

The dialog says what the hologram shows: the title, your two lines, the command (or *Click: a message in your
chat* when a click sends a message) and a click hint. **Hologram: show the command** and **Hologram: show the click hint** drop those rows; the
empty row in front of a dropped row goes with it. Looking makes it glow in the
colour, pop and ring, a click runs the command or sends the message with a sound. The objects are called `npc_<name>` and
`hologram_<name>` and are created as one undo step.

The template is `templates/npc/spawn-npc.yml`; edit it to change what every new spawn NPC gets. These placeholders are
filled in: `{name}`, `{title}`, `{color}`, `{symbol}`, `{line1}`, `{line2}`, `{command}`, `{skin}`, `{emote}`, and a
`{message}` row that becomes the message lines. An empty `title` uses the name in capitals. A hologram row holding
`{action}` or `{hint}` is the row the two switches remove; `hint:` sets the click hint text.

```yaml
names:
  npc: "npc_{name}"
  hologram: "hologram_{name}"
hologram-offset: 2.05
defaults:
  title: ""
  color: "#00BFFC"
  symbol: "⚑"
  skin: viewer
  emote: wave
npc:
  reactions:
    - { trigger: LOOK, effect: GLOW, color: "{color}", range: 6 }
    - { trigger: LOOK, effect: POP, scale: 1.1, range: 6 }
    - { trigger: NEAR, effect: EMOTE, value: "{emote}" }
click:
  command:
    - { trigger: CLICK, effect: COMMAND, value: "{command}", range: 6 }
```

The symbol list in `gui/symbols.yml` is a list of `{ symbol, name }` entries; the template's `symbols:` picks the ones
the assistant offers (only symbols of that list are shown). Test a symbol in game before you add it: some characters
show as a box or a blob with the client font.

### Copy to...

**Copy to...** on an object's page (or `/display copy <from> <to...> [reactions|style|all]`, default `all`) copies its
reactions, its style or both to one or more other objects. Which keys each part covers is set under `copy.parts` in
`config.yml` (style = `style` and `glow`). All targets change in one step, so `/display undo` takes the whole copy back.

```
/display copy npc_kits npc_shop npc_sell style
/display copy npc_kits npc_shop reactions
```

### Lines editor

Every multi-line field (hologram text, frames, NPC name, Bedrock text, chat messages, replacement text, click actions,
waypoints) has an **Edit line by line** button (**Line by line: <field>** when a page has more than one). It opens the lines one at a time: the list on top is numbered and shows each line
rendered like in game (colours, bold, heads, placeholders filled in for you), the chosen line is marked. Type into the
line, pick another line with the slider and use **Add**, **Remove**, **Move up**, **Move down** or **Go to line**;
**Save** writes all lines and goes back.

Colour fields show a swatch of the current colour and of every preset. The glow colour of a `GLOW` reaction is picked from
a small palette (names plus Discord blue and Store green) or typed as a name or `#RRGGBB`.

### Sound preview

**Play** sits next to every sound field (a `SOUND` reaction, the transition sound, the text effect sound). It plays the
sound you typed, with its volume and pitch, only for you, and reopens the page with your unsaved entries.

### Skin preview

**Preview skin** next to the `skin` field of an NPC looks the typed player name up before you save, shows its head, or says
that the skin does not exist. Press it again if the lookup is still running.

### Emote picker

**Choose emote** appears on every page that picks an emote (idle emote, **Rig: animation while standing**, an `EMOTE` reaction, the
spawn NPC). It opens a page with all emotes sorted by kind: Gestures, Dances, Sitting, With tools and Posture, plus
Own emotes for clips a server added to `rig/emotes.yml`. Each emote has an icon, and its tooltip says in one sentence
what it does and how it plays without a rig.

- A click plays the emote on that NPC, only for you. Nothing is saved yet.
- **Use** puts the emote into the form and goes back. Everything else you typed there stays, press Save to keep it.
- On an NPC without a rig, emotes marked ◇ only play as a simpler move (for example a swing). **Rig: turn on** right
  there switches the rig on (needs the MineSkin key); the NPC changes after a few seconds.
- On the spawn NPC page there is no NPC yet, so a click only picks the emote.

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
game, it is reloaded and nothing is overwritten.
