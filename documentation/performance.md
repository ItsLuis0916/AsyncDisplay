# View distance and performance

## View distance

`style.view-distance` defaults to 128 blocks (`render.default-view-distance`, `defaults.*.style.view-distance`) and goes
up to 512 (the client's largest render distance, 32 chunks) for objects that need it. The send radius follows each
object's `style.view-distance`.

A display entity is drawn up to `view-range x 64 x Entity Distance`; the plugin sends `view-distance / 32`, so 512 holds
even at 50 % entity distance (`npc.rig.view-range` 4.0 gives 128 blocks even at 50 %). Player NPCs render up to 640
blocks on the client. The real limit is the chunks the client has loaded: nothing is drawn outside them.
`render.send-view-distance` (0 = server setting, max 32) raises the chunk send radius per real player (measured on the
test server: view-distance 8 = objects up to ~100 blocks, send-view-distance 16 = up to ~230 blocks).

Animation only runs where a player can tell what happens: `render.animate-distance` and `models.animate-distance` (32),
text effects (`text-effects.animate-distance`, 32) and rig emotes (`npc.rig.lod-distance`, 16 by default). Beyond that
boards hold their page, idle motions and NPC looks pause and a rig NPC is a plain player entity.

## Packets only

Objects are client-side and cost no server entities. The render tick runs asynchronously every `render.tick-period`
ticks (default 1). Viewer range is checked every `render.viewer-check-ticks` ticks (5); placeholders refresh every
`render.placeholder-refresh-millis` (1000). Holograms, NPCs and models of one render tick go out as one packet bundle per
player, so linked objects start their client interpolation on the same client tick. Nothing renders for nobody: an
object whose range holds no viewer only advances its animation clock and is checked again on the next range tick.
Config values are read once per load, not per tick.

## Entity budget

One player gets at most `render.entity-budget` (120, 0 = off) hologram and NPC entities (a hologram row counts once,
twice when double-sided; a rig NPC counts 1 + 11 parts + gear, its name rows and hitbox are added). When more are in
range, the least visible are left out first: score = size / distance, times `render.budget.behind-weight` (0.35)
outside the view cone. Everything within `render.budget.always-within` (8) blocks always stays. A shown object keeps a
bonus of `render.budget.hysteresis` (30 %), so two objects on the border never swap back and forth, and at most
`render.budget.changes-per-check` (6) shown objects are taken away per range check, so a crowded place thins out over a
second instead of at once. Labels attached to an NPC or hologram follow their carrier. Models have their own part budget
(`models.max-parts-per-player`). Bedrock players are not limited.

## Off screen

The client skips a display entity outside its view only when the entity has a culling box; without one (width or height
0, the vanilla default) it draws it every frame, even behind the player. Hologram rows, menu parts and rig NPC parts get a
box from the object's own size, times `render.cull.factor` (1.25) plus `render.cull.margin` (0.5 blocks), wide enough for
the object turned to any side. The client's box starts at the entity and only grows upwards, so rows whose content reaches
more than half a block below their entity (animated boards with several rows, page buttons, large items) keep drawing
every frame as before. Rig parts use `npc.rig.cull-half-width` (1.2) and `npc.rig.cull-height` (2.4) blocks times the NPC
scale. `render.cull.enabled: false` turns it off.

Measured at a spawn copy with 43 objects (leaderboard, 4 NPCs with labels, 12 spinning item icons, a menu, a welcome board,
crates and zone signs), one client without performance mods: all objects together cost 0.63 ms per frame (0.98 against
0.35 ms with the objects removed). With culling the same view costs 0.60 instead of 0.85 ms per frame and the client draws
21 instead of 49 entities; on screen nothing changes. Most of the remaining cost is text: the client lays out every glyph
of every visible text display each frame, so it grows with the number of visible characters, not with packets (packet
handling and text rebuilds were under 0.3 % of the client's render thread).

## Level of detail

- **Models:** beyond the distances in `models.lod-levels` (16, 28 and 40 blocks), small parts are not sent. Parts are
  only taken away again once the viewer is `models.lod-hysteresis` (3) blocks past a step, so standing on a border never
  flickers. `models.max-parts-per-player` (default 1500) caps the parts one player receives, `models.max-parts-per-model`
  (default 2000) the size of a model. Model animations are only sent to players within `models.animate-distance` blocks
  (32, 0 = always). A player who comes closer gets the current pose first, then the animation continues.
- **Rig NPCs:** beyond `npc.rig.lod-distance` (16) a rig NPC is shown as one plain player entity with the full skin and
  no rig animation; it turns back into the rig once the viewer is closer than `lod-distance - lod-hysteresis` (13), so
  walking along the border never flickers. The swap happens inside one packet bundle, the label follows both forms. The
  player's own client render distance still applies.
- **Text:** beyond `render.text-lod-distance` (40 blocks, times the scale, 0 = off) a static hologram shows only its
  first `render.text-lod.lines` (2) lines; the rest become empty lines of the same height, so the title does not move.
  Text shadow is switched off there (`render.text-lod.shadow-off`). Back to full text below
  `distance - render.text-lod.hysteresis` (36).
- **Merged lines:** an animated hologram whose lines never move on their own (no staggered transition, no BLINDS, no
  `keep-unchanged`, no pages, transparent background, centered, no line that wraps) is sent as one text display instead
  of one per line, like `lines.per-line: false`. Text effects still run per line: each line is animated on its own and
  the lines are joined, so typewriter, wave or rainbow look the same as on separate rows. The client draws a block with
  its own line height (0.25), so this only happens while `lines.row-spacing` (animation section) is within
  `render.merge-lines.spacing-tolerance` (0.03) of it; set the tolerance to 0 for pixel-identical spacing or
  `render.merge-lines.enabled: false` to switch it off.

## Behind the player

Transitions, row moves, model animations, rig poses, NPC head turns and reaction motion are not sent for objects outside
the view cone (`text-effects.view-cone-degrees`, 75; everything within `text-effects.view-always-within`, 6 blocks,
counts as seen). The cone is `render.pause-behind.hysteresis-degrees` (10) wider before something that is shown pauses.
When the player looks back, the current pose is sent with `render.pause-behind.resume-ticks` (3) ticks of
interpolation, so it glides into place instead of jumping. Sounds keep playing. `render.pause-behind.enabled: false`
turns it off.

Fold transitions (FLIP, ROLL, CUBE, ...) build their layout once per page instead of every tick (`render.fold-cache`).

## Placeholders

Placeholders refresh only for viewers within `render.placeholder-distance` blocks (default 48, times the scale, 0 =
always); farther viewers keep the last value until they come closer. Placeholders listed in
`render.shared-placeholders` (globs, default `server_*`, `asyncleaderboard_*_name_*`, `asyncleaderboard_*_amount_*`) are
the same for everyone and are resolved once per refresh instead of once per viewer. Only list placeholders that do not
depend on the player.

## Reactions

Reaction checks have their own intervals (`life.look-ticks`, `life.near-ticks`). Reactions fire up close: `LOOK` within
`life.look.range` (4.5) of the object's box, `NEAR` within `life.near.radius` (3.5).

## Files

Object, model and template files are watched with the operating system's file events: the folders are only read when
something changed, plus one full check every `store.full-scan-millis` (30 s). `store.watch-millis` (1 s) is how often
the events are looked at.

## Finding FPS lag

`/display debug cost [radius]` lists the objects around you by what they cost **your** client, most expensive first
(10 lines and a total). It counts what is sent to you right now, not what the object file contains:

```
DISPLAY ▷ Client cost for Steve within 48 blocks:
1. top_balance 63.1 ▷ T12 I0 B0 C1 R0 E0, 900 glyphs, 12.0/s, fx 3
Total 131.2 ▷ 4 objects, 41 entities, 1480 glyphs, 14.6/s
```

`T` text displays, `I` item displays, `B` block displays, `C` click boxes, `R` rig parts, `E` other entities (NPC bodies,
image frames, collision). Glyphs are visible characters, counted twice with text shadow. `/s` is the metadata and text
updates sent to you per second over the last 5 seconds, `fx` (only when there are any) the rows with a running text effect, `reaction` marks an
active reaction. Click a line to teleport to the object.

The cost is a plain weighted sum, the weights are in `config.yml` under `debug.cost.weights`:

```
cost = text*1.0 + item*3.0 + block*1.0 + interaction*0.1 + rig*3.0 + entity*5.0 + glyphs*0.05 + updates/s*0.5
```

It is an estimate to rank objects, not milliseconds. To measure the effect, open F3, note the frame rate and hide a part:

| Command | Hides for you |
|---|---|
| `/display debug hide <name>` | One object |
| `/display debug hide all` | Everything of the plugin |
| `/display debug hide type:text` | All text displays, name tags and menu labels included |
| `/display debug hide type:item` | All item displays (rig parts belong to `type:npc`) |
| `/display debug hide type:npc`, `type:menu`, `type:model` | Everything of that object type |
| `/display debug hide effects` | Text effects, reaction movement and glow, reaction particles and emotes |

Example with one client and 39 objects (66 entities, 2372 glyphs) in range, average frame time: 0.79 ms with everything
shown, 0.29 ms with `all` hidden, 0.47 ms without `type:text` and 0.69 ms without `type:item`. Hiding `effects` made no
measurable difference there, the scene had only a few moving reactions. Text was the largest part.

Hiding affects only you, changes no file and ends when you log out or on `/display reload`. Every change sends your
objects again, so wait a moment before you read the frame rate. With `effects` a text keeps the frame it had when it was
sent. Particles, sounds and barrier blocks of other plugins or the world are not affected.

## Measuring

`/display debug` shows object, viewer and entity counts, packets and tick times for holograms, models, NPCs and
reactions. Packet counts are those of the last tick that sent any; NPC packets include their names. The reaction count
covers the packets that apply a new look (also counted for their object), not sounds, particles or commands.

`/display debug perf [seconds] [jfr]` measures for a while: main and render thread time and allocations per tick, packets
and bytes per player, placeholder calls and, for text effects, the updates per type. `jfr` also writes a Java Flight
Recording to `debug.perf-recording-file` (`perf.jfr` in the plugin folder). The default time is `debug.perf-seconds`
(30), the longest `debug.perf-max-seconds` (600).

### Measurements

Test server with Leaf 26.2 on 6 cores, a spawn with about 26 objects (NPCs with look and near reactions, labels, a welcome
board) and a stress area with 580 more (500 animated holograms with placeholders, 50 models, 30 rig NPCs). 100 simulated
viewers, 20 s per scenario:

| Scenario | Main thread per tick | Render thread per tick (async) |
|---|---|---|
| 100 viewers join at once | 2.5 ms | 3.3 ms |
| 100 viewers at the spawn | 0.67 ms | 2.3 ms |
| 100 viewers in the stress area | 1.6 ms | 7.3 ms |
| Viewers far away | 0.5 ms | 1.1 ms |

Simulated viewers do not receive packets, so they do not show the text packet cache. With one real client 62 to 93 text
packets were reused and 0 to 2 encoded per 10 s.

Client frame rate of one real client (no performance mods, render distance 12) compared with empty land:

| Place | FPS | Entities drawn |
|---|---|---|
| Spawn | 417-639 | 54 |
| Stress area, 580 objects in view | 617-682 | 120 (entity budget) |
| Empty land | 1514-2271 | 0 |

Looking at and aiming at objects runs on the player's thread every tick. Panel hit tests skip panels out of reach before
any math and no longer allocate vectors; left and right aim are checked in one pass. With one real player and 12 simulated
ones: main thread 208 -> 129 µs/tick, main thread allocation 65 -> 15 KB/tick.

Text lines are encoded once per entity, text and client version and the finished packet is reused for every viewer and
every repeat (`render.text-packet-cache`, entries, 0 = off; `/display debug perf` shows reused / encoded). With one real
viewer at a spawn with animated boards: main thread 126.7 -> 96.5 µs/tick, main thread allocation 44.3 -> 37.4 KB/tick,
all 136 text packets of the 40 s window reused; the render thread allocation stayed in the noise (27.0 / 30.6 KB/tick).
More viewers of the same line save more.
