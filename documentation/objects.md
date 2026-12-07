# Objects

Every object is one file in `objects/<name>.yml`. The file name is the object name. The common keys are:

| Key | Meaning |
|---|---|
| `id` | Unique id (UUID), written by the plugin |
| `type` | `HOLOGRAM`, `NPC`, `MODEL` or `MENU` (see [Menus in the world](menus.md)) |
| `position.world`, `.x`, `.y`, `.z`, `.yaw`, `.pitch` | Where it stands |
| `style.*` | Look, see below |
| `reactions` | See [Reactions and templates](reactions.md) |
| `attach.*` | Carry another object, see [Attach and link](#attach-and-link) |
| `group` | Group in the object list (`a-z`, `0-9`, `_`, `-`, up to 32 characters). Missing = no group, see [Groups](editor.md#object-list-groups-and-favourites) |
| `collision.*` | See [Collision](collision.md) |
| `seats`, `seat` | See [Seats](seats.md) |
| `bedrock.*` | See [Bedrock](bedrock.md) |
| `hint.enabled`, `hint.text` | Click hint above the hotbar, see [Click hint](#click-hint) |

## Hologram

Content is `text`, `item`, `block` or `image`: `/display create <name> [text|item|block|image]`. Images and QR codes
have their own page: [Images and QR codes](images.md).

![Hologram styles](../assets/hologram-styles.jpg)

| Key | Meaning |
|---|---|
| `content` | `TEXT`, `ITEM`, `BLOCK` or `IMAGE` |
| `text` | List of rows ([MiniMessage](text.md)) |
| `item`, `item-transform` | Shown item (in the dialog `diamond sword` or `DIAMOND_SWORD` work too, a wrong name lists the three closest) and its display transform: `NONE`, `GROUND`, `FIXED`, `GUI`, `HEAD`, `THIRDPERSON_RIGHTHAND`, `THIRDPERSON_LEFTHAND`, `FIRSTPERSON_RIGHTHAND`, `FIRSTPERSON_LEFTHAND` |
| `block` | Block state |
| `style.scale`, `style.view-distance` | Size and visibility range (view distance 1 to 512, see [View distance](performance.md)) |
| `style.billboard` | `CENTER`, `FIXED`, `VERTICAL`, `HORIZONTAL` |
| `style.background` | `transparent`, `default`, `#RRGGBB` or `#AARRGGBB` |
| `style.alignment`, `style.line-width`, `style.opacity`, `style.shadow`, `style.see-through` | Text appearance. `alignment` is `CENTER`, `LEFT` or `RIGHT` |
| `style.shadow-radius`, `style.shadow-strength` | Shadow of item and block displays |
| `style.double-sided` | `true`: a text hologram with `billboard` `FIXED` or `HORIZONTAL` is also readable from behind. A second display turned by 180 degrees shares every packet (text, placeholders, frames, pages, reactions, moves), clicks from behind hit the same page lines. Text displays are one-sided, so nothing shows through from the front. Bedrock players see one display that turns to them |
| `pages`, `page-every-seconds` | Pages that a click turns for one player, see [Pages](text.md#pages) |
| `animation.*` | Frames, transitions, progress bar, sound, hover and clickable pages, see [Animations](animations.md) |
| `animation.lines.per-line` | `true` (default): one display per row. `false`: one display per frame or page, see below |
| `bedrock.visible`, `bedrock.text` | Hide from Bedrock players, or replacement rows for them, see [Bedrock](bedrock.md) |

If PlaceholderAPI is installed, placeholders are resolved per viewer. `%player%` works without it.

Defaults for new holograms are under `defaults.text`, `defaults.item`, `defaults.block` and `defaults.image` in
`config.yml`.

### Frames and pages as one block

With `animation.lines.per-line: false` every frame or page is a single text display, so `style.alignment`,
`style.background`, `style.line-width`, `style.opacity`, `style.shadow` and `style.billboard` work like on a static
hologram (columns, leaderboards).

- The first row stays where it would be with `per-line: true`. A row is twice `interact.text-center` high (0.25),
  `row-spacing` and `row-delay-millis` do not move text rows.
- Slide, fade and page switches move and fade the whole display. The progress bar sits below the block, with
  `bar.row: 0` above it.
- Click and hover zones are one row each, counted from `line` and the rows wrapped by `line-width`. `offset-x`,
  `half-width`, `hit-offset-y` and `hit-half-height` shape the zone only. `offset-y`, `offset-z`, `scale`,
  `hover-scale` and `static` of a page line do not apply. `hover-text` replaces its row. Lines with the same `line`
  are joined.
- As in a static hologram, a MiniMessage tag left open continues into the next row.
- Bedrock players always get one display per row.

## NPC

`/display create <name> npc [entity]`. The default entity is a player.

| Key | Meaning |
|---|---|
| `entity` | Entity type (`minecraft:player`, `minecraft:villager`, ...) |
| `skin` | Player name, `viewer` (the skin of whoever looks) or `none`. In the editor, **Preview skin** looks the typed name up before saving and shows its head, or says that the skin does not exist |
| `name` | Rows above the head |
| `pose` | `STANDING`, `SNEAKING`, `SLEEPING`, `SWIMMING`, `SITTING` |
| `glow.enabled`, `glow.color` | Glow outline, one of the 16 chat colours |
| `look.enabled`, `look.radius`, `look.mode` | Turn towards players (`HEAD` or `BODY`), radius 0.5 to 128 |
| `equipment.main-hand`, `.off-hand`, `.helmet`, `.chestplate`, `.leggings`, `.boots` | Items. A rig NPC shows hands, helmet and chestplate as item displays (placement under `npc.rig.equipment`), no leggings or boots |
| `actions.left`, `actions.right`, `actions.cooldown-millis` | Click actions, see below |
| `path.points`, `path.speed`, `path.mode` | Walk path, waypoints as `x y z pause-ms`, mode `LOOP` or `BOUNCE` |
| `emote.idle`, `emote.idle-seconds` | Emote played every few seconds, or `NONE` |
| `emote.idle-pool.emotes`, `emote.idle-pool.gap-seconds` | Calm emotes picked at random by weight, see [Emotes](emotes.md#idle-pool) |
| `rig.enabled`, `rig.idle`, `rig.model` | Rig NPC (item displays with elbows and knees), its base loop and `AUTO`/`WIDE`/`SLIM` |
| `hitbox.width`, `hitbox.height` | Click box (0 = automatic) |
| `seat` | Sit on another object's seat, see [Seats](seats.md) |

Defaults for new NPCs are under `defaults.npc` in `config.yml`, entity sizes under `npc.sizes`.

A small NPC file, the style used for the spawn NPCs of the test server:

```yaml
type: NPC
entity: minecraft:player
skin: Knight
name:
  - "<#FF6B6B><b>"
pose: STANDING
look: { enabled: true, radius: 30.0, mode: HEAD }
position: { world: world, x: 26.5, y: -59.0, z: 6.5, yaw: 90.0, pitch: 0.0 }
rig: { enabled: true, idle: breathe }
emote: { idle: NONE, idle-seconds: 120 }
reactions:
  - { trigger: LOOK, effect: GLOW, color: "#FF6B6B", range: 6 }
  - { trigger: LOOK, effect: POP, scale: 1.1, range: 6 }
  - { trigger: NEAR, effect: EMOTE, value: wave }
  - { trigger: CLICK, effect: COMMAND, value: kit, cooldown-millis: 3000, range: 6 }
```

### Click actions

`actions.left` and `actions.right` are lists of lines of the form `command:`, `console:`, `message:`, `sound:`, `dialog:`,
`server:`, `teleport:` or `give:` followed by the value (`server: lobby` sends the player to another server, `teleport: world 0 64 0`
teleports, `give: diamond 3 <aqua>Shiny | <gray>From the NPC` hands out an item, see [Effects](reactions.md#effects)). `%player%` is replaced with the player name. `console:` runs with console rights.
`dialog:` takes an id from `npc.dialogs` in `config.yml` or the key of a registered dialog.
A line without a prefix is a player command (`shop`). A leading `/` is dropped, here and in `COMMAND` and `CONSOLE`
reactions, so `/shop` works too.

```yaml
actions:
  cooldown-millis: 1000
  right:
    - "command:warp shop"
    - "sound:minecraft:entity.experience_orb.pickup 0.8 1.2"
  left:
    - "message:<white>Hello %player%"
```

For anything more than a single click action, [reactions](reactions.md) are more flexible (range, cooldown, several
effects at once). `wave` and `swing` need an entity with arms (`npc.emotes.arm-entities`). Hostile entity types stay
invisible while the world is on Peaceful (`npc.hidden-in-peaceful`).

### Click hint

While a player looks at a clickable object and is close enough to click it, a short text shows above the hotbar
(the action bar). It goes away as soon as they look somewhere else. The ray and the reach are the same as for the click
itself: the player's own reach (widened by `life.click.client-reach`), or the range of a left click reaction if that
is larger, and never through blocks. Clickable means click actions, click reactions or clickable pages.

```yaml
hint:
  enabled: true
  text: "<white>Right click: open the shop"
```

`text` takes MiniMessage and placeholders. Without a text the standard from `messages.yml` (`look-hint.standard`) is
shown. `enabled: false` turns it off for this object, `look-hint.enabled` in `config.yml` for all objects. A hologram that
follows a clickable NPC or model uses the hint of that NPC or model unless it has its own `hint`. In the editor: Click
actions or Reactions, then Click hint. The text is only sent again when it changes or every `look-hint.refresh-millis`,
so the action bar does not flicker.

## Model

A model is a set of display parts read from a file in `models/`. See [Importing](importing.md).

![A model](../assets/model.jpg)

| Key | Meaning |
|---|---|
| `model` | File name in `models/` without `.json` |
| `style.scale`, `style.view-distance` | Size and visibility range |
| `animation.trigger` | `NONE`, `LOOP`, `CLICK`, `NEAR` |
| `animation.click-button` | `ANY`, `LEFT`, `RIGHT` |
| `animation.near-radius` | Radius for `NEAR` |
| `animation.repeat` | Repeat for click and near triggers |
| `animation.clip`, `animation.sound` | Clip name (empty = first) and sound track |
| `bedrock.mode`, `bedrock.text` | See [Bedrock](bedrock.md) |

Hologram frames play without a trigger (`animation.trigger` only applies to models).

## Attach and link

NPCs and models can carry another object: set `attach.to` to their name, and optionally `attach.offset.x`, `.y`, `.z`.
An attached hologram keeps its place when the carrier pops or bobs: it moves and grows with it in the same packet
bundle.

```yaml
# hologram_guide.yml
attach:
  to: npc_guide
  offset:
    y: 2.05
```

An attached hologram is linked to its carrier (`attach.link: true`, the default): both react as one. Looking at,
walking up to or clicking either one starts the reactions of both, and pop, glow and bob run on the same tick with the
same curve. The label's own reactions join the group: a `TEXT` reaction still changes the object it belongs to, an
`EMOTE` plays on the carrier. Set `attach.link: false` to let the hologram react on its own. Editing stays per object.

A linked label is part of the carrier's hitbox: its interaction box reaches down to the top of the carrier, and a left
or right click on it runs the carrier's `actions` (NPC) or click animation (model), the same as a click on the
carrier. `attach` is read from YAML and JSON object files alike. On Bedrock, where labels cannot grow, a label takes
the pop tint (`bedrock.pop`) while its carrier pops, so a look stays visible even when the NPC has no name.

Deleting a carrier keeps what hangs on it: the attached objects stay exactly where they were shown and no longer follow
anything. Delete and detach are one step, so `/display undo` brings the carrier back with its labels attached. An
object can not follow itself or something that already follows it; such a save is rejected.

### In the editor

No typing needed:

- **NPC or model page:** without a label it shows **New hologram above** (makes `hologram_<name>` above the head) and
  **Choose hologram** (free holograms in this world, nearest first). With a label it shows **Edit <label>** and
  **Detach <label>**; a detached label stays where it is.
- **Hologram page ▷ Follows:** pick the NPC or model from a list (nearest first) or *Nothing*, and set
  **Height above the head** with a slider (counted from the NPC name when it has one, so the label never covers it). Side offsets and the exact height are under **Advanced: side and exact height**.
- Pages say what they change: *Counts for npc_guide too* (position, reactions, click actions, walk path) or *Only this
  hologram* (text, style, animation, Bedrock, collision). The main page lists both groups.
- Shared settings are edited in one place: an attached hologram without own reactions shows **Reactions at <npc>**
  instead of its own Reactions page.

## Setting values by command

`/display set <name> <key> [value]` changes one key. Leaving out the value removes the key. Values are checked, and
ranges can be tightened under `limits` in `config.yml`.

```
/display set welcome style.scale 1.5
/display set welcome style.billboard FIXED
/display set welcome animation.frames.0.text <white>First
/display set welcome animation.frames.1.text <white>Second
```

A number in a key is a list position, counted from 0. The next free position adds an entry, a gap is rejected. A whole
list can also be written as `[first, second]`; `pages.0` on a hologram without pages starts the page list. From the console and RCON, `/display` waits for the change to finish
before it returns, so the answer is part of the command output (at most `commands.console-wait-millis`).

The keys and their types are listed in `schema.yml` inside the jar: numbers, integers, booleans, text, items, blocks,
colours, emotes and the allowed values of every option (for example `style.billboard`, `collision.mode` or the
easings).
