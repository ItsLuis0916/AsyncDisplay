# AsyncDisplay

AsyncDisplay is a plugin for holograms, NPCs and display-entity models on Paper and Folia. Everything is drawn with packets only, so nothing is added to your world as a real entity. Objects are edited in game with dialogs and an editor mode, and each object is stored as its own YAML file.

## Requirements

- Paper, Folia or Leaf 26.x (the plugin declares `api-version: 26.2`)
- Java 25
- [packetevents](https://github.com/retrooper/packetevents) (required)
- PlaceholderAPI (optional, placeholders in text)
- Floodgate, usually together with Geyser (optional, Bedrock support)

## Install

1. Put packetevents and the AsyncDisplay jar into `plugins/`.
2. Start the server. `plugins/AsyncDisplay/` is created with its default files.
3. Give editors the permission `asyncdisplay.admin` (operators have it by default).

When an update adds new keys, they are merged into `config.yml`, `messages.yml`, `gui/hologram.yml`, `gui/editor.yml` and `templates.yml` on load.

## Quick start

1. `/display create welcome` creates a text hologram in front of you.
2. `/display edit welcome` opens its dialog. Under **Text**, write one line per row (MiniMessage works) and save.
3. `/display editor` puts the editor tools into your hotbar.
4. With the Move tool, right click the hologram to grab it, look where you want it, left click to place it.
5. `/display undo` reverts the last change if needed. `/display editor` again leaves the mode.

`/ad` is an alias for `/display`. Object names use `a-z`, `0-9`, `_` and `-`, up to 48 characters.

## Editor

### Editor mode

`/display editor` (or **Editor mode** in the menu) switches the mode on and off. While it is on, your inventory is put away and the hotbar holds nine tools:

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

While you hold an object the scroll wheel does not change the slot. Sneak + scroll switches between Move, Rotate and Size, swap hands toggles the grid, drop cancels the grab. While a path is being recorded, a left click with a tool adds a waypoint. Rotating a hologram sets its billboard to `FIXED`.

Only in this mode you can fly, every object has a small name above it (also invisible ones) and the aimed or held object glows. Your game mode stays as it is.

**Your inventory** (including armor, off hand and the item on the cursor) is written to `editor/<uuid>.yml` before it is cleared. It comes back when you leave the mode, log out, die or the plugin stops, and after a crash on your next join. The file is deleted only after the inventory was restored. While the mode is on you cannot drop, move or pick up items, and the tools cannot leave your hotbar.

Tool materials and item models are under `editor.tools` in `config.yml`, names and lore in `gui/editor.yml`.

### Dialogs

**Copy to...** on an object's page (or `/display copy <from> <to...> [reactions|style|all]`, default `all`) copies its reactions, its style or both to one or more other objects. Which keys each part covers is set under `copy.parts` in `config.yml` (style = `style` and `glow`). All targets change in one step, so `/display undo` takes the whole copy back.

**Spawn NPC** (in the create dialog, or `/npc create [name]`) builds a whole spawn NPC in one step: an NPC with a rig (idle `breathe`), looking at players within 30 blocks, plus a hologram attached 2.05 blocks above it. It asks for name, title, colour (palette or own name / `#RRGGBB`), a symbol from the symbol list (`gui/symbols.yml`), two hologram lines, what a click does (a command or a chat message), skin and the emote when someone comes near. Looking makes it glow in the colour, pop and ring, a click runs the command or sends the message with a sound. The objects are called `npc_<name>` and `hologram_<name>` and are created as one undo step. The template is `templates/npc/spawn-npc.yml`; edit it to change what every new spawn NPC gets (`{name}`, `{title}`, `{color}`, `{symbol}`, `{line1}`, `{line2}`, `{command}`, `{skin}`, `{emote}`, and a `{message}` row that becomes the message lines).

`/npc` opens the menu straight in the NPC list and `/hologram` in the hologram list. `/npc <name>` and `/hologram <name>` open the editor of that object; the name completes with Tab (only objects of that type). Both need `asyncdisplay.admin`, like `/display`. They are switched with `commands.npc` and `commands.hologram` in `config.yml` (a restart applies it). If another plugin already owns the label (FancyNpcs, FancyHolograms), that plugin keeps it and AsyncDisplay's command stays reachable as `/asyncdisplay:npc` and `/asyncdisplay:hologram`.

`/display` without arguments opens the object list. From there you can create objects, switch the editor mode, change editor settings and open any object. An object's dialog links to its pages (text, style, position, animation, reactions and so on) and offers actions such as grab, move here, teleport, duplicate, undo and delete. Every button has a hover tooltip with what it does and the current value.

**Preview** appears on every page that picks an emote (idle emote, rig idle animation, an `EMOTE` reaction). It plays the emote you just picked on that NPC, only for you, and reopens the page with your unsaved choices. An NPC without a rig plays what it would really play (for example a swing) and the page says so. The Emotes page plays an emote right away.

Every multi-line field (hologram text, frames, NPC name, Bedrock text, chat messages, replacement text, click actions, waypoints) has a **Lines** button. It opens the lines one at a time: the list on top is numbered and shows each line rendered like in game (colours, bold, heads, placeholders filled in for you), the chosen line is marked. Type into the line, pick another line with the slider and use **Add**, **Remove**, **Move up**, **Move down** or **Go to line**; **Save** writes all lines and goes back. Colour fields show a swatch of the current colour and of every preset; the glow colour of a `GLOW` reaction is picked from a small palette (names plus Discord blue and Store green) or typed as a name or `#RRGGBB`.

**Play** sits next to every sound field (a `SOUND` reaction, the transition sound, the text effect sound). It plays the sound you typed, with its volume and pitch, only for you, and reopens the page with your unsaved entries.

**Esc** closes a dialog the same way its exit button does: on a sub page it goes back one level, on the first page it closes. Input that was not saved is discarded.

### Grid and Center

- **Editor settings** (in the dialogs) turns grid snapping on and sets the move step (default choices 1, 0.5, 0.25 blocks) and turn step (15 or 45 degrees). The setting is stored per player and applies while you hold an object.
- `/display center <name>` (or **Center on block**) moves an object to the centre of its block.

### Undo and trash

- **Versions** on an object's page lists its earlier states from `history.yml`, newest first, with the time and what changed then (up to `dialog.versions.max`, time as `dialog.versions.time-format`). A click brings that state back; the restore is a change of its own, so `/display undo` takes it back. Entries written before this version have no time and show as an older change.

- `/display undo` reverts changes, creations, deletions and imports. The Undo tool can also redo. The history keeps `store.undo-limit` steps (default 50) in `history.yml`.
- Deleted objects and deleted templates are moved to `trash/<timestamp>/`, not erased.

## Objects

### Hologram

Content is `text`, `item` or `block`: `/display create <name> [text|item|block]`.

| Key | Meaning |
|---|---|
| `text` | List of rows (MiniMessage) |
| `item`, `item-transform` | Shown item and its display transform |
| `block` | Block state |
| `style.scale`, `style.view-distance` | Size and visibility range |
| `style.billboard` | `CENTER`, `FIXED`, `VERTICAL`, `HORIZONTAL` |
| `style.background` | `transparent`, `default`, `#RRGGBB` or `#AARRGGBB` |
| `style.alignment`, `style.line-width`, `style.opacity`, `style.shadow`, `style.see-through` | Text appearance |
| `style.double-sided` | `true`: a text hologram with `billboard` `FIXED` or `HORIZONTAL` is also readable from behind. A second display turned by 180 degrees shares every packet (text, placeholders, frames, pages, reactions, moves), clicks from behind hit the same page lines. Text displays are one-sided, so nothing shows through from the front. Bedrock players see one display that turns to them. |
| `animation.*` | Frames, transitions, progress bar, sound, hover and clickable pages (text holograms) |
| `animation.lines.per-line` | `true` (default): one display per row. `false`: one display per frame or page, see below |
| `bedrock.visible`, `bedrock.text` | Hide from Bedrock players, or replacement rows for them, see [Bedrock](#bedrock) |

### Frames and pages as one block

With `animation.lines.per-line: false` every frame or page is a single text display, so `style.alignment`, `style.background`, `style.line-width`, `style.opacity`, `style.shadow` and `style.billboard` work like on a static hologram (columns, leaderboards).

- The first row stays where it would be with `per-line: true`. A row is twice `interact.text-center` high (0.25), `row-spacing` and `row-delay-millis` do not move text rows.
- Slide, fade and page switches move and fade the whole display. The progress bar sits below the block, with `bar.row: 0` above it.
- Click and hover zones are one row each, counted from `line` and the rows wrapped by `line-width`. `offset-x`, `half-width`, `hit-offset-y` and `hit-half-height` shape the zone only. `offset-y`, `offset-z`, `scale`, `hover-scale` and `static` of a page line do not apply. `hover-text` replaces its row. Lines with the same `line` are joined.
- As in a static hologram, a MiniMessage tag left open continues into the next row.
- Bedrock players always get one display per row.

Clickable page lines accept `page-next`, `page-prev`, `page:<x>`, `command:<command>` and `message:<text>`.

If PlaceholderAPI is installed, placeholders are resolved per viewer. `%player%` works without it.

### Model

A model is a set of display parts read from a file in `models/`. See [Importing](#importing).

| Key | Meaning |
|---|---|
| `model` | File name in `models/` without `.json` |
| `style.scale`, `style.view-distance` | Size and visibility range |
| `animation.trigger` | `NONE`, `LOOP`, `CLICK`, `NEAR` |
| `animation.click-button` | `ANY`, `LEFT`, `RIGHT` |
| `animation.near-radius` | Radius for `NEAR` |
| `animation.repeat` | Repeat for click and near triggers |
| `animation.clip`, `animation.sound` | Clip name (empty = first) and sound track |
| `bedrock.mode`, `bedrock.text` | See [Bedrock](#bedrock) |

### NPC

`/display create <name> npc [entity]`. The default entity is a player.

| Key | Meaning |
|---|---|
| `entity` | Entity type |
| `skin` | Player name, `viewer` (the skin of whoever looks) or `none` |
| `name` | Rows above the head |
| `pose` | `STANDING`, `SNEAKING`, `SLEEPING`, `SWIMMING`, `SITTING` |
| `glow.enabled`, `glow.color` | Glow outline |
| `look.enabled`, `look.radius`, `look.mode` | Turn towards players (`HEAD` or `BODY`) |
| `equipment.main-hand`, `.off-hand`, `.helmet`, `.chestplate`, `.leggings`, `.boots` | Items. A rig NPC shows hands, helmet and chestplate as item displays (placement under `npc.rig.equipment` in config.yml), no leggings or boots |
| `actions.left`, `actions.right`, `actions.cooldown-millis` | Click actions |
| `path.points`, `path.speed`, `path.mode` | Walk path, waypoints as `x y z pause-ms`, mode `LOOP` or `BOUNCE` |
| `emote.idle`, `emote.idle-seconds` | Emote played every few seconds, or `NONE` |
| `emote.idle-pool.emotes`, `emote.idle-pool.gap-seconds` | Calm emotes picked at random by weight, every `[min, max]` seconds (see below) |
| `rig.enabled`, `rig.idle`, `rig.model` | Rig NPC (item displays with elbows and knees), its base loop and `AUTO`/`WIDE`/`SLIM` |
| `hitbox.width`, `hitbox.height` | Click box (0 = automatic) |

Click actions are lines of the form `command:`, `console:`, `message:`, `sound:` or `dialog:` followed by the value. `%player%` is replaced with the player name. `console:` runs with console rights. `dialog:` takes an id from `npc.dialogs` in `config.yml` or the key of a registered dialog.

`wave` and `swing` need an entity with arms (`npc.emotes.arm-entities`). Hostile entity types stay invisible while the world is on Peaceful.

#### Emotes

Rig NPCs need a MineSkin API key to cut the skin into its parts. The key is read only from its own file, never from `config.yml`: `npc.rig.mineskin-key-file` (default `mineskin.key` in the plugin folder, a relative path is resolved there, an absolute path is used as is). Put the key alone into that file and keep it private (`chmod 600`). An old `npc.rig.mineskin-key` in `config.yml` is moved into that file on the next start or `/display reload` and removed from `config.yml`; an existing key file is kept and wins.

Rig NPCs play the clips in `rig/emotes.yml`: `breathe`, `wave`, `swing`, `nod`, `point`, `clap`, `cheer`, `bow`, `look-around`, `sit`, `sitting`, and since the animation pack `dance`, `jump`, `cheer-jump`, `laugh`, `think`, `facepalm`, `shrug`, `kneel`, `wave-both`, `point-at`, `flex`, `stretch`, `yawn`, `arms-crossed`, `lean`, `sweep`, `sit-down`, `seated`, `stand-up`, `celebrate`, `bow-deep`, `glance`, `shake`, `sneak`, `hammer`, `gavel`, `present`, `weigh` and `scout`. Forearms and shins are own bones (`right-forearm`, `left-forearm`, `right-shin`, `left-shin`), so arms bend at the elbow and legs at the knee; old clips look the same.

- **Chains:** `/display emote <npc> wave>bow-deep` or a reaction `{ effect: EMOTE, value: "wave>bow" }` (a list works too) plays the emotes one after another.
- **Blend:** every switch (emote to emote, emote to idle, idle to idle) blends the poses over `npc.rig.blend-ticks` (6) instead of jumping. Poses are sampled `npc.rig.lead-ticks` (2) ahead so the client reaches each keyframe on time.
- **Idle pool:** instead of always `breathe`, pick calm emotes by weight. A looping clip (`arms-crossed`, `lean`, `seated`) becomes the new base loop, a one-shot clip plays once.

```yaml
emote:
  idle-pool:
    gap-seconds: [6, 14]
    emotes:
      - { emote: arms-crossed, weight: 3 }
      - { emote: lean, weight: 2 }
      - "look-around:1"
```

- **Facing:** a clip with `face: head` (`glance`) turns the head to the player for its length, `face: body` (`point-at`) turns the whole body, even without `look.enabled`.
- **Without a rig** every clip has a `fallback`: `wave`, `swing`, `sit`, `look-around`, `nod` (head nods), `sneak` (crouches) or `shake` (shakes the head). Timing per fallback under `npc.emotes.<name>` in `config.yml`.
- Walking bends the knees by `npc.rig.walk.knee-angle` (20).

NPCs and models can carry another object: set `attach.to` to their name, and optionally `attach.offset.x`, `.y`, `.z`. An attached hologram keeps its place when the carrier pops or bobs: it moves and grows with it in the same packet bundle.

An attached hologram is linked to its carrier (`attach.link: true`, the default): both react as one. Looking at, walking up to or clicking either one starts the reactions of both, and pop, glow and bob run on the same tick with the same curve. The label's own reactions join the group: a `TEXT` reaction still changes the object it belongs to, an `EMOTE` plays on the carrier. Set `attach.link: false` to let the hologram react on its own. Editing stays per object.

A linked label is part of the carrier's hitbox: its interaction box reaches down to the top of the carrier, and a left or right click on it runs the carrier's `actions` (NPC) or click animation (model), the same as a click on the carrier. `attach` is read from YAML and JSON object files alike.

### Setting values by command

`/display set <name> <key> [value]` changes one key. Leaving out the value removes the key. Values are checked, and ranges can be tightened under `limits` in `config.yml`.

```
/display set welcome style.scale 1.5
/display set welcome style.billboard FIXED
/display set welcome animation.frames.0.text <white>First
/display set welcome animation.frames.1.text <white>Second
```

A number in a key is a list position, counted from 0. The next free position adds an entry, a gap is rejected. A whole list can also be written as `[first, second]`.

Hologram frames play without a trigger (`animation.trigger` only applies to models). `animation.enabled` counts as `true` when it is missing. You get a hint when saved frames cannot play: `animation.enabled: false`, clickable pages switched on, an object that is not a text hologram, or `animation.frames` not being a list.

Looping hologram frames run on the shared server clock: objects with the same frame durations and transition length switch together, also after a reload; `/display play` runs one transition early and then locks back on, while `random-order: true` and `loop: false` keep their own timing.

#### Text effects

`animation.text-effect` animates the letters of every row; a row that starts with `<fx:type[:number][:#colour:#colour]>` gets its own effect (the number is the step in ms, the marquee width or the counter time).

| Type | Look |
|---|---|
| `TYPEWRITER` | Letters appear one after another, with a cursor while typing |
| `SCRAMBLE` | Random letters settle into the text from the left |
| `MARQUEE` | A long row runs through `width` letters |
| `WAVE` | A bright band runs over the letters (`color`, `second-color`) |
| `RAINBOW` | Moving rainbow |
| `GRADIENT` | Gradient that slides back and forth over `duration-millis` |
| `COUNTER` | Numbers count up from zero over `duration-millis`, separators stay |
| `BLINK` | The row switches between its colours and `second-color` |

```yaml
animation:
  text-effect: { type: TYPEWRITER, step-millis: 45 }
  frames:
    - ["<b>TOP MONEY", "<fx:counter:1800><white>Steve <gray>▶ <green>12,500"]
```

Effects start again with every frame, only change text when a step changes, and play only while a player is within `text-effects.animate-distance` (32); farther away the row stands still. Defaults per type under `text-effects` in `config.yml`. Effects work on rows without placeholders.

What an effect costs is set per type: `step-millis` is the speed (one letter or one colour position per step), `update-millis` how often a new text is sent (WAVE, RAINBOW and GRADIENT 200, so 5 updates a second at the same speed; 0 = every step), `color-steps` rounds the colours to that many levels so neighbouring letters share one colour and the packet gets smaller (WAVE 12, RAINBOW 16, GRADIENT 8; 0 = off). A row is only sent when its text really changed, as one flat list of coloured runs, and only to players looking towards it: rows outside `text-effects.view-cone-degrees` (75, measured from the view direction, 0 = always send) are held back and sent the moment the player turns, rows closer than `text-effects.view-always-within` (6) always go out. `/display debug perf` lists the updates per effect type and how many were held back.

With `transition.fade: true` the old text slides out and fades out completely before the new text comes in (`transition.fade-full: true`, the default). Text opacity is a signed byte on the client, so the fade crosses 50 % with one snap and the exit phase is 250 ms longer; `fade-full: false` restores the old half fade. `lines.keep-unchanged: true` keeps rows whose text is the same in both frames in place. With `per-line: true` each row slides on its own: rows start `lines.row-delay-millis` apart, counted only over rows that move (rows that are blank or, with `keep-unchanged`, the same in every frame take no slot), and the whole old page is gone before the first new row comes in. With `bar.row: -1` the bar sits under the last row that has text, trailing blank rows do not push it down; `bar.thickness` scales its height (4 reads well from 5 to 8 blocks), `bar.offset-y` moves it. The time bar (`bar.mode: BAR`) grows from the middle to both edges (`bar.grow: BOTH`, the default); `RIGHT` and `LEFT` grow from one edge.

`transition.type` can also fold the whole board with scale alone, without touching the text opacity, so glyphs and their shadow stay solid and the client interpolates every step at its own frame rate:

| Type | Look |
|---|---|
| `FLIP` | The board squashes to a line in its middle and opens again with the new page, like a card turning over |
| `ZOOM` | The board shrinks to a point in its middle and grows back with the new page |
| `ROLL` | The page rolls up into its top edge and the new one unrolls from the bottom edge (`transition.direction: DOWN` turns it around) |
| `BLINDS` | Every row folds on its own, `lines.row-delay-millis` apart, the old page is gone before the first new row opens |
| `CUBE` | The page turns away around its vertical axis like the side of a cube, the new one turns in from the other side (`transition.direction: LEFT` mirrors it) |
| `SWING` | The board swings open on its left edge like a door and closes with the new page (`RIGHT`: right edge) |
| `DROP` | The old page tips forward and falls by `transition.distance`, the new one drops in from above |
| `PUSH` | The old page is squeezed out to one side, the new one grows in from the other |
| `BOUNCE_IN` | The page shrinks away, the new one pops up with an overshoot |
| `SPIN_IN` | The page spins half a turn while it shrinks, the new one spins in |

Turning types end edge-on and shrink in the last quarter, so two pages are never visible at once.

`transition.duration-millis` is the whole fold, half to close and half to open, and `transition.easing` shapes the opening; closing plays the same curve backwards (`EASE_OUT` gives a card that keeps turning through its edge, `EASE_IN_OUT` a soft stop at both ends). The text changes only while the board is closed, the bar folds with the board and its time only starts running once the new page stands. A fold keeps the board closed for 50 ms longer than half the duration, so 600 ms folds switch on the same clock as a 400 ms slide with `fade-full`.

From the console and RCON, `/display` waits for the change to finish before it returns, so the answer is part of the command output (at most `commands.console-wait-millis`).

## Collision

Objects can stop players from walking through them. No blocks are placed in the world: Java players get invisible shulkers as packet entities, Bedrock players get client-side barrier blocks.

| Key | Meaning |
|---|---|
| `collision.mode` | `OFF`, `BOX` (one box around the object) or `PARTS` (a box per larger model part, merged). Default: `BOX` for models, `OFF` for NPCs and holograms (`collision.defaults` in `config.yml`). NPCs and holograms treat `PARTS` like `BOX` |
| `collision.padding` | Blocks added on every side, negative shrinks (-0.5 to 2) |

Also under **Collision** in the dialog.

| `config.yml` | Meaning |
|---|---|
| `collision.range` | Only players this close to the object get its collision (16) |
| `collision.max-boxes` | Most shulkers per object (24). `PARTS` uses at most a third of it as boxes |
| `collision.min-size` | Smallest shulker edge in blocks. Shulkers are cubes of at most 3 blocks, so long thin boxes become a row of cubes |
| `collision.min-part-size`, `collision.merge-slack` | `PARTS`: smaller parts are ignored, boxes are merged while that adds no more than this volume |
| `collision.stand-without-kick` | Cancel the "flying is not enabled" kick for players standing on a collision |
| `collision.bedrock.*` | `enabled`, `block`, `min-overlap` (share of a block a box must cover), `max-blocks`, `refresh-millis` |

- Boxes are axis aligned. A model turned by 45 degrees gets a wider box; use `PARTS` for arches, lamps with arms and other shapes you walk under.
- Collision uses the resting pose of a model, not its animation.
- Bedrock collision is block sized and only replaces air. Geyser draws invisible shulkers and cannot seat them on display entities, so Bedrock does not get the shulkers.
- A click on a collision counts as a click on the object. While you grab an object in editor mode, its collision is off for you.
- Dialog buttons live in lists in `gui/hologram.yml`, and lists are not merged on update: delete that file once to get the **Collision** button.

## Reactions and templates

Any object can have a `reactions` list (up to `life.max-reactions-per-object`, default 32). Reactions run per player: only the triggering player sees them.

```yaml
reactions:
  - { trigger: LOOK, effect: POP, scale: 1.2 }
  - { trigger: RIGHT_CLICK, effect: MESSAGE, value: "<green>Hello %player%" }
```

### Triggers

| Trigger | Fires when |
|---|---|
| `LOOK` | A player starts looking at the object |
| `LOOK_AWAY` | A player stops looking at it |
| `NEAR` | A player comes within range |
| `LEAVE` | A player leaves the range |
| `LEFT_CLICK` | A player left clicks it |
| `RIGHT_CLICK` | A player right clicks it |
| `CLICK` | A player left or right clicks it (one reaction, one cooldown for both; `ANY_CLICK` is read as `CLICK`) |
| `IDLE` | Continuously, or every `every-millis` |

### Effects

| Effect | Does | Main keys |
|---|---|---|
| `POP` | Scales the object up | `scale` |
| `GLOW` | Glow colour | `color`: a colour name (`aqua`, `red`, ...) or `#RRGGBB` |
| `TEXT` | Replaces the text | `text` |
| `BOB` | Floats up and down | `height`, `period-millis` |
| `SPIN` | Turns | `period-millis` |
| `PULSE` | Grows and shrinks softly | `scale`, `period-millis` |
| `SWAY` | Tilts left and right | `angle`, `period-millis` |
| `FLOAT` | Floats and tilts a little | `height`, `angle`, `period-millis` |
| `SHAKE` | A short wobble that dies down | `angle`, `period-millis`, `duration-millis` |
| `BOUNCE` | Hops, lower each time | `height`, `period-millis`, `duration-millis` |
| `EMOTE` | NPC emote, or a chain `wave>bow` | `value` |
| `ANIMATION` | Plays a model clip | `value` |
| `SOUND` | Sound for the player | `value`: `sound [volume] [pitch]` |
| `PARTICLE` | Particles around the object (particles without extra data, or dust) | `value`, `count`, `color` |
| `COMMAND` | The player runs a command | `value` |
| `CONSOLE` | The console runs a command | `value` |
| `MESSAGE` | Chat message | `value`: one string (`<newline>` breaks lines) or a list, one row per entry |
| `DIALOG` | Opens a dialog | `value` |
| `SERVER` | Sends the player to another server behind Velocity or BungeeCord (plugin message `Connect` on `actions.proxy-channel`, Velocity needs `bungee-plugin-message-channel = true`) | `value`: server name |
| `TELEPORT` | Teleports the player (async, Folia safe) | `value`: `world x y z [yaw pitch]`, placeholders work |
| `GIVE` | Gives an item, extra items drop at the feet | `value`: `item [amount] [name] \| lore \| lore`, MiniMessage in name and lore, at most `actions.give-max-amount` |

Further keys: `range` (0 = default), `delay-millis`, `duration-millis`, `cooldown-millis`, `cancel-on-end` (drop a delayed reaction if the condition ends first), and for `IDLE` `every-millis` and `when` (`ALWAYS`, or `ALONE` to pause while a player is in range). `COMMAND`, `CONSOLE`, `SERVER`, `TELEPORT` and `GIVE` always have at least `life.command-cooldown-millis` of cooldown. NPC click actions take the same ones as lines: `server: lobby`, `teleport: world 0 64 0`, `give: diamond 3 <aqua>Shiny | <gray>From the NPC`. Defaults are under `life` in `config.yml`.

`LEFT_CLICK`, `RIGHT_CLICK` and `CLICK` work from further away than vanilla reach: a swing or use in the air checks the line of sight
against the object up to `range` blocks (default `life.click.range`, 12), and a solid block in between stops it. A click that
already hit the object counts once, and every reaction of that click runs (for example `MESSAGE` and `SOUND` together),
each with its own `range` and `cooldown-millis`. The client only reports a right click in the air while an item is in the hand,
so far right clicks with an empty hand only work within the client reach below.

`life.click.client-reach` (6.0, 0 = off) raises the player's entity interaction range on the Java client only, and only
while the player looks at a clickable NPC, model or hologram within its click `range` and that reach (same ray as `LOOK`,
solid blocks stop it). The moment the look leaves it, the client gets back exactly the server's value (modifiers such as
creative included), so mobs and players are targeted at normal range. Packets go out only on a change. The client then hits
the hitbox with both buttons, also with an empty hand. The server keeps the vanilla value: attacks and interactions with real
entities further away than that value plus `life.click.entity-guard-slack` are cancelled. Bedrock players are left out. A click on a hitbox
still has to be within the reaction's `range`. `LOOK` uses the same hitbox and stops at solid blocks, so a pop or sound only
plays where a click would land.

A `MESSAGE` can be written like hologram text, one row per entry; an empty entry is an empty row (sent as a space,
some clients drop truly empty chat rows). Old single strings with `<newline>` keep working. In the reaction dialog the
message is a multi-line field (one row per line), and rows can be set on their own:

```yaml
reactions:
  - trigger: LEFT_CLICK
    effect: MESSAGE
    value:
      - "<#FFF59D>☀ <b>WELCOME</b> ☀"
      - ""
      - "<white>Hello <#FCD600>%player%<white>!"
```

```
/display set welcome reactions.0.value.2 <white>Have fun, <#FCD600>%player%<white>!
/display set welcome reactions.0.value.3
```

The second line removes row 4.

`CLICK` saves writing the same reaction twice; it runs next to `LEFT_CLICK` or `RIGHT_CLICK` reactions on the same object,
each reaction once per click. Fancy NPC imports turn `ANY_CLICK` actions into `CLICK` reactions.

```yaml
reactions:
  - { trigger: CLICK, effect: MESSAGE, value: ["<#00BFFC><b>DISCORD</b>", "<white>discord.example.net"], cooldown-millis: 3000 }
  - { trigger: LOOK, effect: GLOW, color: "#00BFFC" }
```

A hex `color` is exact on model parts, holograms and rig NPCs (display glow colour). NPCs without a rig (also past
`npc.rig.lod-distance`) and Bedrock players glow in a team colour, so they get the nearest of the 16 chat colours.

`POP` on a player or mob NPC without a rig changes the scale attribute, which the client does not interpolate. It grows in small eased steps over `life.defaults.attribute-scale-ticks` (default 8); rigged NPCs, models and holograms interpolate on the client over `life.defaults.transition-ticks`.

`PULSE`, `SWAY` and `FLOAT` are continuous like `BOB` (use `trigger: IDLE` with `when: ALWAYS`, or `LOOK`); `SHAKE` and `BOUNCE` play once per trigger, for example on a click or `IDLE` with `every-millis`. They work on holograms, models and rig NPCs (a rig tilts as a whole). Defaults under `life.motion` in `config.yml`; waves send one keyframe per `life.motion.segments` of their period, shakes and bounces one per tick, all a step ahead.

`BOB` and `SPIN` send one keyframe per `life.bob-segments` (default 12) or `life.spin-segments` (default 24) of their period, never more often than `life.motion-step-ticks`; the client interpolates in between.

### Templates

| Built in | Effect |
|---|---|
| `pop-look` | Pop on look |
| `glow-look` | Glow on look |
| `wave-near` | NPC waves when you come closer |
| `float` | Floats gently |
| `spin` | Turns slowly |
| `click-sound` | Sound on left and right click |
| `pulse`, `sway`, `float-sway` | Breathes, sways, floats and tilts |
| `shake-click`, `bounce-click` | Shakes or bounces when clicked |
| `pulse-look` | Pulses while you look at it |
| `glance-near` | NPC glances at you when you come closer |
| `nod-click` | NPC nods when clicked |
| `greet-chain` | NPC waves, then bows |

Use **Add from template** and **Save as template** in the reactions dialog, or the `/display template` commands. Applying a template adds its reactions to the existing ones. Your own templates are saved in `templates/`; only those can be deleted with the command.

## Sounds

Every animation plays a quiet vanilla sound, only for players within `sounds.radius` (16) and never more than
`sounds.max-per-second` (8) per player with `sounds.min-gap-millis` (60) between two sounds, so a wall of boards cannot spam.
Reaction sounds (`effect: SOUND`) have their own budget, `sounds.reactions.max-per-second` (8) and
`sounds.reactions.min-gap-millis` (0), so typing text or emotes nearby never swallow a click or look sound.
Fake players get none. Sound values are `"<key> [volume] [pitch]"`; `none` switches one off.

- NPC emotes: `sounds:` per clip in `rig/emotes.yml`, `- { at: 10, sound: "minecraft:block.anvil.use", volume: 0.15, pitch: 1.5 }`
  (tick inside the clip, loops repeat). `sounds.emotes: false` mutes all of them.
- Transitions: `sounds.transitions.types.<TYPE>` is the default per type (FLIP page turn, SLIDE toast, ZOOM spyglass, PUSH piston, ...),
  `animation.transition.sound` overrides or mutes it per object.
- Text effects: `sounds.text-effects.<effect>.sound` and `.every` (TYPEWRITER every 2nd letter, COUNTER every 2nd step, SCRAMBLE once,
  BLINK off by default), `animation.text-effect.sound` per object.
- Reactions: effect `SOUND`; the templates `pop-look`, `glow-look`, `pulse-look`, `shake-click`, `bounce-click`, `click-sound` bring one.

## View distance

`style.view-distance` defaults to 128 blocks (`render.default-view-distance`, `npc.rig.view-range` 4.0, 128 blocks even at 50 % entity distance) and goes up to 512 (the client's largest render distance, 32 chunks) for objects that need it.
A display entity is drawn up to `view-range x 64 x Entity Distance`; the plugin sends `view-distance / 32`, so 512 holds even at
50 % entity distance. Player NPCs render up to 640 blocks on the client. The real limit is the chunks the client has loaded:
nothing is drawn outside them. `render.send-view-distance` (0 = server setting, max 32) raises the chunk send radius per real player
(measured on the test server: view-distance 8 = objects up to ~100 blocks, send-view-distance 16 = up to ~230 blocks).
Animation only runs where a player can tell what happens: `render.animate-distance` and `models.animate-distance` (32), text effects (32) and rig emotes (`npc.rig.lod-distance`, 24). Beyond that boards hold their page, idle motions and NPC looks pause and a rig NPC is a plain player entity.

## Seats

Models and item/block holograms can have seats; a sofa gets one entry per place:

```yaml
seats:
  - { offset: [-0.6, 0.5, 0], yaw: 0 }   # seat surface, turns and scales with the object
  - { offset: [0.6, 0.5, 0], yaw: 0 }    # yaw = facing relative to the object
```

By command: `/display set sofa seats [{offset: [0, 0.5, 0], yaw: 0}]`.

Right-click the object (empty hand, `seats.require-empty-hand`) to sit on the free place you aim at, else the nearest
free one; sneak to stand up. One player per seat. Teleport, death, world change, quit, `/display reload` and a moved or
deleted seat stand the player up.

Stairs and bottom slabs: `/display seat add [x y z] [yaw]` (default: the block you look at; stairs face away from their
back, slabs take your direction), `/display seat remove [x y z]`. Stored in `seats.yml`.
`/display seat sit <player> <object[#n]>` and `/display seat stand [player]` do it by command; `n` counts from 0.

The mount is an invisible marker armor stand that is never saved. A real entity, not a packet mount: the server knows the
player sits, so everyone (late joiners and Bedrock through Geyser too) sees it, sneak dismounts the vanilla way and
nothing flickers. `seats.bedrock: false` refuses Bedrock players with a message.

NPCs sit with `seat: <object>` or `seat: <object>#1`; the NPC takes that place, players cannot sit there. NPCs with a
walk path ignore `seat`. Rig NPCs play `seats.npc.rig-clip` (`sitting`) lowered by `seats.npc.rig-drop`; for bent knees
use `seated` with `rig-drop: 0.23`.

## Importing

### BDEngine

- By export id: `/display import <6-digit id> [name]` downloads the export from block-display.com, stores it in `models/` and creates the model in front of you. Export ids expire after about 10 minutes.
- By file: put the export JSON into `models/` and run `/display import <file name without .json> [name]`.

Models published by others are subject to the Block Display License chosen by their author (BY, BY-NC, BY-ND or BY-NC-ND). Check it before use: https://block-display.com/bdl-licenses

### Capture

`/display capture [radius] [name]` turns the block, item and text display entities around you into a model (default radius 3, maximum 16 blocks). **The captured entities are removed from the world.** On Folia only entities in your current region are taken.

### FancyNpcs, FancyHolograms, AsyncHoloAnim

1. Keep the old plugin folders (`FancyNpcs`, `FancyHolograms`, `AsyncHoloAnim`) in `plugins/`.
2. Run `/display import fancy --dry`. It reports what would be imported and what would be left out, and writes nothing.
3. Run `/display import fancy`.
4. Remove the old plugins, otherwise everything shows twice.

Folder names and conversion settings are under `import` in `config.yml`.

## Bedrock

Bedrock players are detected through Floodgate. Without Floodgate, or with `bedrock.enabled: false`, they receive the same output as Java players.

- Text holograms and NPC names are rendered in a separate flat layout (row spacing `bedrock.line-spacing`). Glow, bob and spin reactions are not applied to it.
- `POP` does not scale that text on Bedrock. While a pop runs, the text changes instead: `life.bedrock.pop` is `tint` (colour `life.bedrock.pop-color`, default), `bold` or `none`. `bold` shows nothing on text that is already bold.
- Item and block holograms show `bedrock.text` instead. Text holograms and NPC names with `bedrock.text` show those rows instead of their own text, frames or pages.
- `bedrock.visible: false` hides a hologram, model or NPC from Bedrock players completely.
- Heads, sprites and other object components are removed from Bedrock text. `bedrock.object-symbol` in `config.yml` puts a symbol in their place (empty by default).
- A row that is only spaces is sent empty and without background.
- Models follow `bedrock.mode`:

| Mode | Bedrock players see |
|---|---|
| `SIMPLIFIED` (default) | The model without small parts (`models.bedrock.min-size`), at most `models.bedrock.max-parts` parts |
| `OFF` | Nothing |
| `HOLOGRAM` | The lines from `bedrock.text` instead of the model |

When a model has no part Bedrock can show, `bedrock.text` of the object or `models.bedrock.fallback-text` (white and bold by default) appears above it, with `models.bedrock.text-background` and `models.bedrock.text-shadow`. Geyser may ignore text size and background: `models.bedrock.text-scale` sets the row spacing, so use bold or more lines for a larger label.

## Files

All paths are relative to `plugins/AsyncDisplay/`.

| Path | Content | Hand edits |
|---|---|---|
| `objects/` | One YAML file per object | Reloaded live |
| `models/` | Model JSON files | Reloaded live |
| `templates/`, `templates.yml` | Own and built-in reaction templates | Reloaded live |
| `editor/` | Inventories of players in editor mode | Do not edit |
| `config.yml` | Settings and defaults for new objects | `/display reload` |
| `messages.yml` | All messages | `/display reload` |
| `gui/hologram.yml` | Dialog layout, labels, icons and tooltips | `/display reload` |
| `gui/editor.yml` | Editor tool names and lore | `/display reload` |
| `trash/` | Deleted objects and templates | |
| `skins/` | Skin cache | |
| `history.yml` | Undo history | |

A broken object file is reported and left untouched. If a file was changed by hand while you edit the same object in game, it is reloaded and nothing is overwritten.

## Commands

| Command | Description | Console |
|---|---|---|
| `/display` | Object list dialog (help text on console) | yes |
| `/display create` | Create dialog | no |
| `/display create <name> [text\|item\|block]` | Create a hologram | no |
| `/display create <name> npc [entity]` | Create an NPC | no |
| `/display edit <name>` | Open the object's dialog | no |
| `/display list` | List objects | yes |
| `/display delete <name>` | Move an object to the trash | yes |
| `/display clone <name> [new name]` | Duplicate an object | yes |
| `/display movehere <name>` | Move an object in front of you | no |
| `/display tp <name>` | Teleport to an object | no |
| `/display center <name>` | Centre on its block | yes |
| `/display grab <name>` | Grab with the Move tool (turns editor mode on) | no |
| `/display set <name> <key> [value]` | Change or remove a setting | yes |
| `/display play <name>` | Animated hologram: skip to the next transition. Model: play its animation | yes |
| `/display path <name> add [pause ms]` | Add a waypoint at your position | no |
| `/display path <name> record` | Toggle waypoint recording (turns editor mode on) | no |
| `/display path <name> remove [number]` | Remove a waypoint (default: last) | yes |
| `/display path <name> clear` | Remove all waypoints | yes |
| `/display emote <name> <wave\|swing\|sit\|look-around> [player]` | Play an NPC emote | yes |
| `/display template list` | List templates | yes |
| `/display template save <template> <object>` | Save an object's reactions as a template | yes |
| `/display template apply <template> <object>` | Add a template to an object | yes |
| `/display template delete <template>` | Delete your own template | yes |
| `/display seat add [x y z] [yaw]` | Make stairs or a bottom slab sittable | no |
| `/display seat remove [x y z]` | Remove a block seat | no |
| `/display seat sit <player> <object[#n]>` | Seat a player | yes |
| `/display seat stand [player]` | Stand a player up | yes |
| `/display import <id\|file> [name]` | Import a model | no |
| `/display import fancy [--dry]` | Import Fancy plugins and AsyncHoloAnim | yes |
| `/display capture [radius] [name]` | Capture display entities into a model | no |
| `/display editor` | Editor mode on or off | no |
| `/display undo` | Undo the last change | yes |
| `/display reload` | Reload the plugin | yes |
| `/display debug` | Show runtime statistics | yes |
| `/display debug perf [seconds] [jfr]` | Measure for a while: main and render thread time and allocations per tick, packets and bytes per player, placeholder calls. `jfr` also writes a Java Flight Recording to `debug.perf-recording-file` | yes |

## Permissions

| Permission | Default | Grants |
|---|---|---|
| `asyncdisplay.admin` | op | The command, the dialogs and the editor mode |

Viewing objects and using their click actions needs no permission.

## Performance

- Packets only: objects are client-side and cost no server entities.
- The render tick runs asynchronously every `render.tick-period` ticks (default 1). Viewer range is checked every `render.viewer-check-ticks` ticks; placeholders refresh every `render.placeholder-refresh-millis`.
- Models use level of detail: beyond the distances in `models.lod-levels` (16, 28 and 40 blocks), small parts are not sent. Parts are only taken away again once the viewer is `models.lod-hysteresis` (3) blocks past a step, so standing on a border never flickers. `models.max-parts-per-player` (default 1500) caps the parts one player receives, `models.max-parts-per-model` (default 2000) the size of a model.
- Model animations are only sent to players within `models.animate-distance` blocks (default 48, 0 = always). A player who comes closer gets the current pose first, then the animation continues.

- Reaction checks have their own intervals (`life.look-ticks`, `life.near-ticks`).
- Entity budget: one player gets at most `render.entity-budget` (120, 0 = off) hologram and NPC entities (a hologram row counts once, twice when double-sided; a rig NPC counts 1 + 11 parts + gear, its name rows and hitbox are added). When more are in range, the least visible are left out first: score = size / distance, times `render.budget.behind-weight` (0.35) outside the view cone. Everything within `render.budget.always-within` (8) blocks always stays. A shown object keeps a bonus of `render.budget.hysteresis` (30 %), so two objects on the border never swap back and forth, and at most `render.budget.changes-per-check` (6) shown objects are taken away per range check, so a crowded place thins out over a second instead of at once. Labels attached to an NPC or hologram follow their carrier. Models have their own part budget (`models.max-parts-per-player`). Bedrock players are not limited.
- Merged lines: an animated hologram whose lines never move on their own (no staggered transition, no BLINDS, no `keep-unchanged`, no pages, transparent background, centered, no line that wraps) is sent as one text display instead of one per line, like `lines.per-line: false`. Text effects still run per line: each line is animated on its own and the lines are joined, so typewriter, wave or rainbow look the same as on separate rows. The client draws a block with its own line height (0.25), so this only happens while `lines.row-spacing` (animation section) is within `render.merge-lines.spacing-tolerance` (0.03) of it; set the tolerance to 0 for pixel-identical spacing or `render.merge-lines.enabled: false` to switch it off.
- Text level of detail: beyond `render.text-lod-distance` (40 blocks, times the scale, 0 = off) a static hologram shows only its first `render.text-lod.lines` (2) lines; the rest become empty lines of the same height, so the title does not move. Text shadow is switched off there (`render.text-lod.shadow-off`). Back to full text below `distance - render.text-lod.hysteresis` (36).
- Behind the player: transitions, row moves, model animations, rig poses, NPC head turns and reaction motion are not sent for objects outside the view cone (`text-effects.view-cone-degrees`, 75; everything within `text-effects.view-always-within`, 6 blocks, counts as seen). The cone is `render.pause-behind.hysteresis-degrees` (10) wider before something that is shown pauses. When the player looks back, the current pose is sent with `render.pause-behind.resume-ticks` (3) ticks of interpolation, so it glides into place instead of jumping. Sounds keep playing. `render.pause-behind.enabled: false` turns it off.
- Fold transitions (FLIP, ROLL, CUBE, ...) build their layout once per page instead of every tick (`render.fold-cache`).
- View distance defaults to 128 blocks (`render.default-view-distance`, `defaults.*.style.view-distance`, `npc.rig.view-range` 4.0), up to 512 per object. The send radius follows each object's `style.view-distance`; model animations (`models.animate-distance`), model LOD and rig LOD (`npc.rig.lod-distance`) keep their short limits. Beyond `npc.rig.lod-distance` (16) a rig NPC is shown as one plain player entity with the full skin and no rig animation; it turns back into the rig once the viewer is closer than `lod-distance - lod-hysteresis` (13), so walking along the border never flickers. The swap happens inside one packet bundle, the label follows both forms. The player's own client render distance still applies.
- Reactions fire up close: `LOOK` within `life.look.range` (4.5) of the object's box, `NEAR` within `life.near.radius` (3.5). A `GLOW` reaction lights the NPC or model only; labels linked to it grow with it but never get a coloured background.
- Holograms, NPCs and models of one render tick go out as one packet bundle per player, so linked objects start their client interpolation on the same client tick.
- Nothing renders for nobody: an object whose range holds no viewer only advances its animation clock and is checked again on the next range tick. Config values are read once per load, not per tick.
- Placeholders refresh only for viewers within `render.placeholder-distance` blocks (default 48, times the scale, 0 = always); farther viewers keep the last value until they come closer. Placeholders listed in `render.shared-placeholders` (globs, default `server_*`, `asyncleaderboard_*_name_*`, `asyncleaderboard_*_amount_*`) are the same for everyone and are resolved once per refresh instead of once per viewer. Only list placeholders that do not depend on the player.
- Measured on the test server (Leaf 26.2, 6 cores) with 100 viewers at the spawn: 0.36 ms of main thread per tick, nearly all of it PlaceholderAPI. Numbers, method and limits: `docs/PERFORMANCE.md`.
- `/display debug` shows object, viewer and entity counts, packets and tick times for holograms, models, NPCs and reactions. Packet counts are those of the last tick that sent any; NPC packets include their names. The reaction count covers the packets that apply a new look (also counted for their object), not sounds, particles or commands.

- Object, model and template files are watched with the operating system's file events: the folders are only read when something changed, plus one full check every `store.full-scan-millis` (30 s). `store.watch-millis` (1 s) is how often the events are looked at.

## License

License: not decided yet.
