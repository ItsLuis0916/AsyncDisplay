# Config reference

`plugins/AsyncDisplay/config.yml`. Updates add new keys and refresh values you never changed on load; your own values are kept, see [Updates](files.md#updates). Apply changes
with `/display reload`. Values shown are the defaults.

- [render](#render) · [store](#store) · [bedrock](#bedrock) · [images](#images) · [copy](#copy) · [commands](#commands) · [debug](#debug) · [models](#models) ·
  [text-effects](#text-effects) · [sounds](#sounds) · [seats](#seats) · [tour](#tour) · [life](#life) · [create](#create) ·
  [conditions](#conditions) · [actions](#actions) · [look-hint](#look-hint) · [interact](#interact) · [collision](#collision) ·
  [npc](#npc) · [limits](#limits) · [editor](#editor) ·
  [dialog](#dialog) · [menus](#menus) · [defaults](#defaults) · [profile](#profile) · [import](#import)

## render

How objects are sent to players. See [View distance and performance](performance.md).

| Key | Default | Meaning |
|---|---|---|
| `tick-period` | `1` | Ticks between render passes |
| `viewer-check-ticks` | `5` | Ticks between checks who is in range of what |
| `default-view-distance` | `128` | View distance of objects without `style.view-distance` |
| `move-interpolation-ticks` | `2` | Client interpolation of moves |
| `placeholder-refresh-millis` | `1000` | How often placeholders are resolved |
| `text-packet-cache` | `4096` | Finished text packets kept for reuse (per entity, text and client version), 0 = off |
| `placeholder-distance` | `48` | Placeholders refresh only for viewers this close (times the scale, 0 = always) |
| `placeholder-measure-chars` | `8` | Width in letters a placeholder counts as when a board works out its rows (height, click area, FLIP middle) |
| `shared-placeholders` | `server_*`, `asyncleaderboard_*_name_*`, `asyncleaderboard_*_amount_*` | Globs of placeholders that are the same for everyone |
| `row-height` | `0.27` | Height of one text row in blocks |
| `send-view-distance` | `0` | Chunk send radius per real player (0 = server setting, max 32) |
| `animate-distance` | `32` | Boards animate only within this distance |
| `entity-id-start` | `1610612736` | First entity id used for packet entities |
| `entity-budget` | `120` | Most hologram and NPC entities per player (0 = off) |
| `budget.always-within` | `8` | Objects this close always stay |
| `budget.behind-weight` | `0.35` | Score factor outside the view cone |
| `budget.hysteresis` | `0.3` | Bonus of an object that is already shown |
| `budget.changes-per-check` | `6` | Most objects taken away per range check |
| `text-lod-distance` | `40` | Beyond it a static hologram shows only its first lines (times the scale, 0 = off) |
| `text-lod.hysteresis` | `4` | Back to full text below `distance - hysteresis` |
| `text-lod.lines` | `2` | Lines kept in text level of detail |
| `text-lod.shadow-off` | `true` | Switch text shadow off in text level of detail |
| `pause-behind.enabled` | `true` | Pause motion for objects behind the player |
| `pause-behind.hysteresis-degrees` | `10` | Extra width of the cone before something pauses |
| `pause-behind.resume-ticks` | `3` | Interpolation ticks when the player looks back |
| `merge-lines.enabled` | `true` | Send animated holograms with still lines as one display |
| `merge-lines.spacing-tolerance` | `0.03` | Allowed difference to the client line height (0 = exact) |
| `fold-cache` | `true` | Build fold transition layouts once per page |
| `cull.enabled` | `true` | Give hologram rows, menu parts and rig parts a culling box, so the client skips them when they are off screen |
| `cull.factor`, `cull.margin` | `1.25`, `0.5` | How much larger than the object the culling box is (factor, then blocks added) |
| `shutdown-wait-millis` | `2000` | How long `/display reload` and a stop wait for a running render tick before going on; the old engine still cleans up when that tick ends |

## store

| Key | Default | Meaning |
|---|---|---|
| `watch-millis` | `1000` | How often file system events are looked at |
| `full-scan-millis` | `30000` | One full check of the object folders |
| `undo-limit` | `50` | Steps kept in `history.yml` |

## bedrock

See [Bedrock](bedrock.md).

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Use the Bedrock layout for Floodgate players |
| `line-spacing` | `0.28` | Row spacing of the flat layout |
| `object-symbol` | empty | Symbol in place of heads and sprites |

## images

See [Images and QR codes](images.md#settings-in-configyml).

| Key | Default | Meaning |
|---|---|---|
| `folder` | `images` | Folder for picture files |
| `max-blocks` | `8` | Largest width and height in blocks |
| `max-source-pixels` | `4096` | Largest width or height of a source picture |
| `max-download-kb` | `4096` | Largest file or download |
| `download-timeout-seconds` | `10` | Time limit of a download |
| `retry-seconds` | `30` | An image that could not load is tried again after this time, then after twice as long each time; `0` waits for the next save or reload |
| `retry-max-seconds` | `600` | Longest wait between two tries |
| `allow-urls` | `true` | Pictures from links |
| `map-id-start` | `1000000000` | First map id used for the packets |

## copy

What **Copy to...** and `/display copy` carry over, see [Copy to...](editor.md#copy-to).

| Key | Default | Meaning |
|---|---|---|
| `parts.reactions` | `[reactions]` | Keys copied with `reactions` |
| `parts.style` | `[style, glow]` | Keys copied with `style` |
| `parts.all` | `[reactions, style, glow]` | Keys copied with `all` |

## commands

| Key | Default | Meaning |
|---|---|---|
| `console-wait-millis` | `1500` | Longest time the console waits for a change to finish |
| `npc` | `true` | Register `/npc` (a restart applies it) |
| `hologram` | `true` | Register `/hologram` (a restart applies it) |

## debug

| Key | Default | Meaning |
|---|---|---|
| `perf-seconds` | `30` | Default length of `/display debug perf` |
| `perf-max-seconds` | `600` | Longest allowed length |
| `perf-recording-file` | `perf.jfr` | File of `jfr` recordings |
| `perf-recording-settings` | `profile` | JFR settings used for recordings |
| `cost.radius` | `48` | Default radius of `/display debug cost` |
| `cost.lines` | `10` | Objects listed; the total covers all of them |
| `cost.weights.*` | see [Finding FPS lag](performance.md#finding-fps-lag) | Weights of the cost formula |

## models

| Key | Default | Meaning |
|---|---|---|
| `max-parts-per-model` | `2000` | Largest model |
| `max-parts-per-player` | `1500` | Parts one player receives |
| `animate-distance` | `32.0` | Model animations are sent within this distance (0 = always) |
| `lod-levels` | `{distance: 16, min-volume: 0.002}`, `{28, 0.01}`, `{40, 0.03}` | Beyond `distance` parts smaller than `min-volume` are not sent |
| `lod-hysteresis` | `3` | Blocks past a step before parts are taken away again |
| `bedrock.*` | see [Bedrock](bedrock.md#models) | Bedrock view of models |
| `click.reach` | `6.0` | Click reach of models |
| `default-step-ticks` | `2` | Ticks per animation step |
| `api.url` | `https://www.block-display.com/server-api` | BDEngine export API |
| `api.timeout-seconds` | `20` | Download timeout |
| `api.max-bytes` | `8388608` | Largest download |
| `capture.radius` | `3.0` | Default radius of `/display capture` |
| `capture.max-radius` | `16.0` | Largest radius |
| `capture.cooldown-millis` | `2000` | Cooldown between captures |

## text-effects

Defaults of the [text effects](animations.md#text-effects). A row or an object overrides them.

| Key | Default | Meaning |
|---|---|---|
| `animate-distance` | `32` | Effects play only within this distance |
| `view-cone-degrees` | `75` | Rows outside the cone are held back (0 = always send) |
| `view-always-within` | `6` | Rows this close always go out |
| `typewriter.step-millis`, `.cursor`, `.color` | `45`, `▌`, `#FFDF25` | Speed, cursor symbol and cursor colour |
| `scramble.step-millis`, `.charset` | `40`, `#$%&*+=?@ABCDEFGHJKLMNPQRSTUVWXYZ0123456789` | Speed and random letters |
| `marquee.step-millis`, `.width`, `.gap` | `160`, `24`, `4` | Speed, visible letters and gap between repeats |
| `wave.step-millis`, `.update-millis`, `.color-steps`, `.width`, `.color`, `.second-color` | `100`, `200`, `12`, `12`, `#FFFFFF`, `#5A5A5A` | Wave looks and cost |
| `rainbow.step-millis`, `.update-millis`, `.color-steps` | `100`, `200`, `16` | Rainbow speed and cost |
| `gradient.step-millis`, `.update-millis`, `.color-steps`, `.duration-millis`, `.color`, `.second-color` | `100`, `200`, `8`, `3000`, `#00B0FF`, `#B24BF3` | Gradient |
| `counter.step-millis`, `.duration-millis` | `50`, `1600` | Counter speed and count time |
| `blink.step-millis`, `.second-color` | `500`, `#3A3A3A` | Blink speed and alternate colour |

## sounds

See [Sounds](sounds.md).

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `true` | All sounds on or off |
| `category` | `NEUTRAL` | Sound category |
| `master-volume` | `1.0` | Multiplier for all sounds |
| `radius` | `16` | Players within hear animation sounds |
| `min-gap-millis` | `60` | Minimum time between two sounds per player |
| `max-per-second` | `8` | Most animation sounds per second per player |
| `reactions.min-gap-millis` | `0` | Same for reaction sounds |
| `reactions.max-per-second` | `8` | Same for reaction sounds |
| `emotes` | `true` | Play emote sounds |
| `transitions.enabled` | `true` | Play transition sounds |
| `transitions.types.<TYPE>` | one per type, see `config.yml` | Sound per transition type (`SLIDE` and every [fold transition](animations.md#fold-transitions)) |
| `text-effects.enabled` | `true` | Play text effect sounds |
| `text-effects.typewriter.sound`, `.every` | `block.bamboo_wood_button.click_on 0.2 1.8`, `2` | Sound and every n-th step |
| `text-effects.counter.sound`, `.every` | `block.note_block.hat 0.15 1.6`, `2` | |
| `text-effects.scramble.sound`, `.every` | `block.sculk_sensor.clicking 0.25 1.6`, `1` | |
| `text-effects.blink.sound`, `.every` | empty, `2` | Off by default |

## seats

See [Seats](seats.md) for every key: `enabled`, `reach`, `hit-radius`, `require-empty-hand`, `mount-offset`,
`max-per-object`, `target-range`, `check-ticks`, `max-drift`, `bedrock`, `blocks.*`, `npc.*`.

## tour

The welcome tour keys: key hint, speeds, how far ahead objects load for the camera, title times, the
speech bubble, the guide's skin and the word sound. See
[Welcome tour](tour.md#configyml). The stations are in `tour.yml`.

## life

Reactions. See [Reactions](reactions.md).

| Key | Default | Meaning |
|---|---|---|
| `bedrock.pop`, `bedrock.pop-color` | `tint`, `#FFFF55` | What `POP` does on Bedrock |
| `look-ticks` | `2` | Ticks between `LOOK` checks |
| `near-ticks` | `5` | Ticks between `NEAR` checks |
| `cell-size` | `16` | Size of the lookup grid cells (at least 4) |
| `max-reactions-per-object` | `32` | Most reactions per object |
| `motion-step-ticks` | `3` | Least ticks between motion keyframes |
| `bob-segments`, `spin-segments` | `12`, `24` | Keyframes per period of `BOB` and `SPIN` |
| `motion.segments` | `16` | Keyframes per period of waves |
| `motion.pulse.scale`, `.period-millis` | `1.08`, `1800` | `PULSE` defaults |
| `motion.sway.angle`, `.period-millis` | `6`, `3600` | `SWAY` defaults |
| `motion.float.height`, `.angle`, `.period-millis` | `0.12`, `3`, `4400` | `FLOAT` defaults |
| `motion.shake.angle`, `.period-millis`, `.duration-millis` | `9`, `300`, `600` | `SHAKE` defaults |
| `motion.bounce.height`, `.period-millis`, `.duration-millis` | `0.25`, `450`, `1350` | `BOUNCE` defaults |
| `command-cooldown-millis` | `1000` | Least cooldown of `COMMAND`, `CONSOLE`, `SERVER`, `TELEPORT` and `GIVE` |
| `hud.show-millis` | `3000` | How long `ACTIONBAR` and `BOSSBAR` stay after a click or walking away |
| `hud.refresh-millis` | `2000` | Send the action bar text again after this time while it holds |
| `hud.bossbar-color` | `white` | Bossbar colour when the reaction has none |
| `hud.title.fade-in-millis`, `stay-millis`, `fade-out-millis` | `250`, `2500`, `500` | Times of `TITLE` |
| `hud.popup.icon`, `frame`, `background`, `remove-ticks` | `bell`, `TASK`, stone, `40` | Look of `POPUP` and when the toast entry is removed again |
| `click.range` | `12.0` | Default click range of reactions |
| `click.client-reach` | `6.0` | Client interaction range while looking at a clickable object (0 = off) |
| `click.client-reach-cone` | `30` | Degrees around the look within which a clickable object in click reach already lifts the range, so a click right after turning to it counts (0 = only the exact look) |
| `click.entity-guard-slack` | `0.0` | Extra blocks allowed before real entity interactions are cancelled. Only checked while, or within a second after, the client reach is raised |
| `page-bar.symbols`, `icon`, `color`, `idle-color` | `5`, `●`, `#FFFFFF`, `#808080` | Symbols of the [page bar](text.md#page-bar) |
| `page-bar.previous`, `next`, `bedrock.previous`, `bedrock.next` | `◀`, `▶`, `<`, `>` | Button symbols, on Bedrock inside the bar |
| `page-bar.button.size`, `gap`, `below` | `2.0`, `0.25`, `0.5` | Button size against the text, space between each button and the separator in blocks, and rows of space under the bar (all times `style.scale`) |
| `page-bar.button.color`, `hover-color` | `#C8C8C8`, `#FFF874` | Button colour, and while looked at |
| `page-bar.button.separator`, `separator-color` | `\|`, `#555555` | Sign between the two buttons |
| `page-bar.button.hover-scale`, `hover-millis` | `1.15`, `120` | Growth while looked at, like `menus.hover` |
| `page-bar.button.press-scale`, `press-millis`, `cooldown-millis` | `0.8`, `100`, `900` | Press-in on click and least time between two clicks (keep it above the transition) |
| `page-bar.button.hit-padding`, `reach` | `1.4`, `8.0` | Hit area around a button and how far it can be clicked |
| `page-bar.button.sounds.hover`, `sounds.click` | note block, button click | Sounds, `none` turns one off |
| per board | - | One board can override `size`, `gap`, `below`, `color`, `hover-color`, `hover-scale`, `separator`, `separator-color` and `cooldown-millis` in its own `page-bar-button` block ([text](text.md#page-bar)) |
| `glow-text.background-alpha` | `48` | Background alpha of glowing text (0 to 255) |
| `glow-text.tint-text` | `false` | Tint the text itself when glowing |
| `look.range` | `4.5` | `LOOK` range around the object's box |
| `look.hold-padding` | `0.15` | Extra tolerance while a look is held |
| `look.char-width`, `look.min-width`, `look.glyph-widths` | `0.15`, `0.5`, table | How wide a text row is taken for the look box |
| `near.radius`, `near.hysteresis` | `3.5`, `1.0` | `NEAR` radius and leave tolerance |
| `idle.radius`, `idle.every-millis` | `12.0`, `10000` | Defaults of `IDLE` reactions |
| `defaults.duration-millis` | `1000` | Default duration |
| `defaults.pop-scale` | `1.2` | Default `POP` scale |
| `defaults.bob-height`, `.bob-period-millis` | `0.15`, `4000` | `BOB` defaults |
| `defaults.spin-period-millis` | `12000` | `SPIN` default |
| `defaults.particle-count` | `10` | `PARTICLE` default |
| `defaults.transition-ticks` | `4` | Client interpolation of looks |
| `defaults.attribute-scale-ticks` | `8` | Steps of `POP` on NPCs without a rig |
| `defaults.glow-color` | `aqua` | Default `GLOW` colour |

## create

| Key | Default | Meaning |
|---|---|---|
| `distance` | `3.0` | How far in front of you a new object appears |
| `free-radius` | `0.8` | A spot counts as taken when another object is closer than this many blocks |
| `free-height` | `1.5` | ...and at most this far above or below |
| `free-step` | `1.2` | A taken spot moves sideways in steps of this many blocks, alternating left and right |
| `free-tries` | `8` | Steps per side before giving up and using the taken spot |
| `wall-gap` | `0.6` | A new object stops this many blocks in front of a closer wall, tree or fence |
| `ground-range` | `64` | Range for finding the ground |
| `ground-tolerance` | `0.1` | Tolerance when standing a model on the ground |

## conditions

| Key | Default | What it does |
|---|---|---|
| `cache-millis` | `1000` | How long one result of an `if:` condition is reused per player |
| `refresh-ticks` | `20` | How often the conditions of reactions are worked out again per player |

## actions

| Key | Default | What it does |
|---|---|---|
| `proxy-channel` | `BungeeCord` | Plugin message channel for `SERVER` (`BungeeCord` is `bungeecord:main`) |
| `proxy-connect` | `Connect` | Sub-channel written before the server name |
| `give-max-amount` | `2304` | Most items one `GIVE` hands out |

## look-hint

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Show the click hint in the action bar, see [Click hint](objects.md#click-hint) |
| `check-ticks` | `2` | How often a player's view is checked |
| `refresh-millis` | `2000` | Send the same hint again after this time, so it stays while the player keeps looking |

## interact

| Key | Default | Meaning |
|---|---|---|
| `dedupe-millis` | `100` | Ignore a repeated click packet within this time |
| `max-hitbox-width` | `6.0` | Widest click box of an object |
| `text-center` | `0.125` | Half the height of a text row for click and hover zones |

## collision

See [Collision](collision.md): `range` 16, `max-boxes` 24, `min-size` 0.25, `min-part-size` 0.3, `merge-slack` 0.1,
`stand-without-kick` true, `defaults.model` BOX, `defaults.npc` OFF, `defaults.hologram` OFF, `bedrock.enabled` true,
`bedrock.block` `minecraft:barrier`, `bedrock.min-overlap` 0.3, `bedrock.max-blocks` 64, `bedrock.refresh-millis` 2000.

## npc

| Key | Default | Meaning |
|---|---|---|
| `name-gap` | `0.2` | Space between the head and the name rows |
| `eye-height` | `0.9` | Eye height factor used to aim looks |
| `sit-offset` | `0.0` | Height offset of sitting NPCs |
| `hitbox-padding` | `0.1` | Extra size of the click box |
| `look-every-ticks` | `2` | Ticks between head turns |
| `look.max-head-yaw` | `60` | Most the head turns away from the body (degrees) |
| `look.body-turn-per-tick` | `10` | Degrees per tick in `BODY` look mode |
| `path-speed` | `2.0` | Default walk speed |
| `skin.mineskin-skin-url` | `https://api.mineskin.org/v2/skins/` | Where `mineskin:<uuid>` skins are read |
| `skin.cache-hours` | `24` | How long a skin lookup is kept |
| `skin.retry-minutes` | `10` | Wait before a failed lookup is tried again |
| `skin.timeout-seconds` | `30` | Lookup timeout |
| `skin.texture-host` | `textures.minecraft.net` | Allowed texture host |
| `skin.profile-url`, `skin.profile-fallback-url`, `skin.session-url` | Mojang API addresses | Where names are resolved |
| `skin.mineskin-url` | `https://api.mineskin.org/v2/generate` | MineSkin API for `url:` skins |
| `rig.mineskin-key-file` | `mineskin.key` | File with the MineSkin key (relative to the plugin folder) |
| `rig.mineskin-url` | `https://api.mineskin.org/v2/generate` | MineSkin API |
| `rig.user-agent` | `AsyncDisplay` | User agent of rig uploads |
| `rig.visibility` | `unlisted` | Visibility of uploaded skins |
| `rig.upload-name` | `asyncdisplay-rig` | Name of uploaded skins |
| `rig.min-delay-millis` | `1000` | Least wait between two uploads |
| `rig.limited-delay-millis` | `60000` | Wait after a rate limit answer |
| `rig.retry-minutes` | `10` | Wait before a failed upload is tried again |
| `rig.timeout-seconds` | `30` | Upload timeout |
| `rig.cache-folder` | `skins/rig` | Where rig parts are cached |
| `rig.profile-name` | `AsyncDisplay` | Profile name of the rig heads |
| `rig.step-ticks` | `2` | Ticks between rig pose updates |
| `rig.lod-distance`, `rig.lod-hysteresis` | `16`, `3` | Rig turns into a plain player beyond this distance |
| `rig.view-range` | `4.0` | View range of rig parts, in client entity distance units |
| `rig.cull-half-width`, `rig.cull-height` | `1.2`, `2.4` | Culling box of rig parts, in blocks at scale 1 (see `render.cull`) |
| `rig.change-epsilon` | `0.001` | Pose changes below this are not sent |
| `rig.max-head-pitch` | `80` | Most the head tilts up or down |
| `rig.scale-base` | `0.9375` | Base scale of the rig |
| `rig.name-gap` | `0.125` | Name gap of rig NPCs |
| `rig.idle` | `breathe` | Base loop |
| `rig.sitting` | `sitting` | Clip for sitting |
| `rig.blend-ticks`, `rig.lead-ticks` | `6`, `2` | Blend time and look-ahead of poses |
| `rig.walk.stride` | `1.4` | Blocks per walk cycle |
| `rig.walk.leg-angle`, `.arm-angle`, `.knee-angle` | `35`, `25`, `20` | Swing angles while walking |
| `rig.head.size`, `.center-y`, `.yaw` | `0.5`, `-0.25`, `180` | Placement of the head part |
| `rig.equipment.<slot>` | helmet, headwear, chestplate, main-hand, off-hand | `display`, `offset` (pixels), `rotation`, `scale` of items on a rig NPC |
| `hidden-in-peaceful` | list of hostile mobs | Entity types that stay invisible on Peaceful |
| `pose-height.*` | sneaking 0.83, sleeping 0.15, swimming 0.35, sitting 0.7 | Height factor of poses |
| `sizes.*` | default 0.8 x 1.8, player 0.6 x 1.8, and more | Hitbox sizes per entity type |
| `emotes.arm-entities` | player, zombie, skeleton, ... | Entities that can `wave` and `swing` |
| `emotes.<name>.*` | see below | Timing of the fallback motions |
| `dialogs.<id>` | `welcome` | Dialogs for the `DIALOG` effect and menu buttons |

Fallback timing (`duration-ticks`, `interval-ticks`, `angle`): `wave` 40/7, `swing` 8/8, `sit` 100, `look-around`
60 with angle 60, `nod` 24/8 with angle 22, `sneak` 32/8, `shake` 27/9 with angle 30, `none` 40.

A dialog:

```yaml
npc:
  dialogs:
    welcome:
      title: "<#00B0FF>Welcome"
      body:
        - "<white>Hello %player%"
```

## limits

Ranges `/display set` accepts. Edit them to tighten or widen what can be set.

| Key | Default |
|---|---|
| `collision.padding` | `[-0.5, 2]` |
| `seats.*.offset.*`, `seats.*.yaw` | `[-5, 5]`, `[-180, 360]` |
| `hitbox.width`, `hitbox.height` | `[0.05, 32]` |
| `look.radius` | `[0.5, 128]` |
| `path.speed` | `[0.05, 40]` |
| `image.width`, `image.height` | `[1, 16]` |
| `emote.idle-seconds` | `[1, 3600]` |
| `reactions.*.range` | `[0, 128]` |
| `reactions.*.scale` | `[0.05, 10]` |
| `reactions.*.height` | `[0, 16]` |
| `reactions.*.angle` | `[0, 180]` |
| `reactions.*.count` | `[1, 500]` |
| `reactions.*.delay-millis`, `.duration-millis` | `[0, 600000]` |
| `reactions.*.cooldown-millis`, `.every-millis` | `[0, 3600000]` |
| `reactions.*.period-millis` | `[200, 600000]` |
| `style.scale` | `[0.01, 64]` |
| `style.view-distance` | `[1, 512]` |
| `style.line-width` | `[1, 100000]` |
| `style.opacity` | `[0, 255]` |
| `style.shadow-radius`, `style.shadow-strength` | `[0, 64]`, `[0, 16]` |
| `animation.scale` | `[0.01, 64]` |
| `animation.transition.duration-millis`, `.fade-millis` | `[0, 600000]` |
| `animation.transition.fade-portion` | `[0, 1]` |
| `animation.lines.row-delay-millis` | `[0, 600000]` |
| `animation.bar.row` | `[-1, 1000]` |
| `animation.bar.length`, `.thickness` | `[0.01, 64]` |
| `animation.bar.half-width` | `[0, 64]` |
| `animation.bar.dot-count` | `[1, 200]` |
| `animation.sound.volume` | `[0, 10]` |
| `animation.sound.pitch-min`, `.pitch-max` | `[0, 2]` |
| `animation.sound.radius` | `[0, 512]` |

## editor

See [Editor](editor.md).

| Key | Default | Meaning |
|---|---|---|
| `tools.<tool>.material`, `.model` | move `BREEZE_ROD`, rotate `CLOCK`, scale `SLIME_BALL`, create `NETHER_STAR`, edit `NAME_TAG`, delete `SHEARS`, undo `RECOVERY_COMPASS`, grid `AMETHYST_SHARD`, exit `RED_DYE`; model empty | Item of each tool and an optional item model |
| `highlight.color`, `highlight.every-ticks` | `aqua`, `3` | Glow of the aimed or held object |
| `labels.enabled` | `true` | Name above objects in editor mode |
| `labels.format`, `.range`, `.scale`, `.offset`, `.background` | `<gray>{name}`, `32`, `0.45`, `0.15`, `#80000000` | Look of the labels |
| `create.range` | `8.0` | Range for placing a new object on a surface |
| `create.surface-offset` | `0.3` | Distance from the surface |
| `landing-grace-millis` | `10000` | Time after leaving the mode in which landing is not fall damage |
| `grab-range` | `24` | Range for grabbing |
| `hit-radius` | `0.7` | Size of the aim zone of an object |
| `distance.min`, `.max`, `.step` | `1.0`, `32.0`, `0.5` | Hold distance and scroll step |
| `rotate-step` | `7.5` | Scroll step of the Rotate tool (degrees) |
| `snap.enabled` | `false` | Grid snapping default |
| `snap.move-step`, `snap.rotate-step` | `0.5`, `15.0` | Default steps with the grid |
| `snap.move-steps`, `snap.rotate-steps` | `[1.0, 0.5, 0.25]`, `[15.0, 45.0]` | Choices in the editor settings |
| `scale.min`, `.max`, `.step` | `0.1`, `16.0`, `0.1` | Size tool limits |
| `actionbar-ticks` | `10` | How often the action bar is refreshed |

## dialog

| Key | Default | Meaning |
|---|---|---|
| `versions.max` | `10` | Most entries in the **Versions** list |
| `versions.time-format` | `dd.MM. HH:mm` | Time format of the **Versions** list |
| `versions.changes-length` | `34` | Letters of the changed parts shown on a **Versions** entry, the rest is cut |
| `back-length` | `22` | Letters of the page name on the **Back** button, the rest is cut |
| `emotes.columns`, `emotes.button-width` | `3`, `100` | Layout of the emote picker |
| `sounds.columns`, `.button-width`, `.group-columns`, `.group-width` | `2`, `150`, `2`, `200` | Layout of the sound picker (sound buttons, kind buttons) |
| `attach.targets` | `12` | NPCs and models offered on **Follows**, nearest first |
| `attach.gap` | `0.25` | Blocks between the head and a new or newly attached label |
| `attach.head-fallback` | `1.8` | Head height (times the size) when the NPC is not loaded |
| `attach.above-min`, `attach.above-max`, `attach.above-step` | `-100`, `300`, `5` | Range of the **Height above the head** slider, in cm |
| `menu-attach.ahead`, `menu-attach.height` | `1.3`, `1.2` | Start values in blocks of **In front of an NPC** on a [menu](menus.md#in-front-of-an-npc) |
| `menu-attach.ahead-range`, `.height-range` | `[0, 400, 10]`, `[-100, 400, 10]` | Slider ranges there: min, max, step (cm) |
| `close-delay-ticks` | `4` | Delay before a dialog is reopened or closed |
| `effect-preview-ticks` | `80` | Play effect hides the menu this long so the text effect can be seen, then reopens it |
| `input-width`, `button-width` | `300`, `150` | Widths in the dialogs |
| `columns` | `2` | Button columns |
| `multiline-height` | `100` | Height of multi-line fields |
| `text-max-length` | `8000` | Longest text input |
| `browse.home-width`, `.tool-width`, `.button-width` | `200`, `150`, `200` | Widths of the object list |
| `browse.columns`, `.per-page` | `2`, `12` | Layout of the object list |
| `browse.name-length`, `.world-length` | `22`, `10` | Shortened lengths of names and worlds |
| `browse.world-only` | `false` | Only list objects of your world |
| `list.nearby-radius` | `48` | Radius of the nearby filter |
| `list.default-sort` | `distance` | Default sorting |
| `list.chat-per-page` | `10` | Rows per page of `/display list` |
| `callback-minutes` | `30` | How long a dialog answer is accepted |
| `edit-radius` | `8` | `/display edit` without a name opens the object you look at, else the nearest one within this many blocks |
| `max-inputs` | `12` | Limit the shipped dialog pages are built for, changing it has no effect |

## menus

The look every [menu](menus.md) has unless its own file sets the key under `menu`: `layout`, `columns`, `spacing`,
`row-spacing`, `list-width`, `list-row-height`, `icon-size`, `label-size`, `text-size`, `title-size`, `show-within`,
`reach`, `button-background`, `click-cooldown-millis`, `switch-millis`, `hover.*`, `back.*` and `sounds.*`. The
defaults and their meaning are listed in [Layout and look](menus.md#layout-and-look).

## defaults

What a new object starts with. `defaults.text`, `defaults.item`, `defaults.block`, `defaults.image`, `defaults.model`,
`defaults.npc` and `defaults.menu` each hold the keys of an object file. `defaults.menu` is the starter menu with two pages.

```yaml
defaults:
  npc:
    entity: "minecraft:player"
    skin: "viewer"
    name:
      - "<#00B0FF><b>New NPC"
    pose: STANDING
    style:
      billboard: CENTER
      scale: 1.0
      view-distance: 128
      background: transparent
      shadow: true
    look:
      enabled: true
      radius: 6.0
      mode: HEAD
```

| Section | Default content |
|---|---|
| `text` | Two rows (`New hologram`, `/display edit`), `billboard: CENTER`, `scale: 1.0`, `view-distance: 128`, `background: transparent`, `shadow: true` |
| `item` | `item: minecraft:diamond`, `item-transform: NONE`, `billboard: VERTICAL` |
| `block` | `block: minecraft:stone`, `billboard: FIXED` |
| `image` | `image.source: QR`, `image.qr: AsyncDisplay`, `width: 1`, `height: 1`, `dither: true`, `billboard: FIXED`, `view-distance: 64` |
| `model` | `scale: 1.0`, `view-distance: 128`, `animation.trigger: NONE`, `bedrock.mode: SIMPLIFIED` |

## profile

Player profiles that open from a board row, see [Player profiles on a list](text.md#player-profiles-on-a-list) for what each key does.

## import

See [Importing](importing.md).

| Key | Default | Meaning |
|---|---|---|
| `folders.npcs` | `FancyNpcs` | Plugin folder of FancyNpcs |
| `folders.holograms` | `FancyHolograms` | Plugin folder of FancyHolograms |
| `folders.animations` | `AsyncHoloAnim` | Plugin folder of AsyncHoloAnim |
| `suffix` | `-fancy` | Added to a name that is already taken |
| `look-radius` | `5.0` | `look.radius` of imported NPCs |
| `linked-offset-y` | `2.3` | Height of a hologram linked to an imported NPC when no usable saved position exists |
| `background-alpha` | `c8` | Alpha of converted backgrounds (hex) |
| `skin-url` | `https://skin.import/` | Skin address used for imported NPC skins |
| `chat-lines` | `15` | Lines of the import report in chat |
