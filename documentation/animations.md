# Animations and text effects

Text holograms animate their [pages](text.md#pages): with `page-click: false` and a timer every player sees the same page,
and the settings under the `animation` key decide how a page changes: a transition, an optional progress bar, a sound
and text effects.

![FLIP transition](../assets/transitions-flip.gif)

```yaml
pages:
  - ["<#FF6B6B><b>PAGE 1</b>", "<white>FLIP turns the board", "<gray>like a card"]
  - ["<#7AA7FF><b>PAGE 2</b>", "<white>ZOOM, ROLL, CUBE,", "<gray>SWING, PUSH and more"]
  - ["<#99FC00><b>PAGE 3</b>", "<white>transition.type", "<gray>transition.duration-millis"]
page-every-seconds: 1.3
page-click: false
animation:
  transition:
    type: FLIP
    duration-millis: 600
    easing: EASE_IN_OUT
  lines:
    per-line: false
  bar:
    mode: BAR
```

The `text` of the hologram is what shows without pages. `animation.enabled` counts as `true` when it is missing.

| Key (under `animation`) | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Turn the pages by themselves |
| `loop` | `true` | Start again after the last page |
| `random-order` | `false` | Pick the next page at random |
| `scale` | `1.0` | Scale of the animation display |

Pages that turn by themselves run on the shared server clock: objects with the same durations and transition length
switch together, also after a reload. `/display play <name>` runs one transition early and then locks back on, while
`random-order: true` and `loop: false` keep their own timing.

Older objects with `animation.frames` (and `frame-duration-millis`) become `pages` once when they load, see
[Pages](text.md#pages); frames that could not play (on NPCs, models, or next to existing pages) are dropped. The old file
is kept in `backups/migrate-<time>/`.

## Transitions

`animation.transition.type`: `NONE` (default), `SLIDE` or one of the [fold transitions](#fold-transitions).

The editor (**Look ▷ Pages ▷ Transition**) offers `NONE` and the [fold transitions](#fold-transitions) with type,
duration, direction and sound, the speed curve under **More**. `SLIDE`, `enter-*`, `distance` and the fade keys still
work in the file but are not in the editor any more.

| Key (under `animation.transition`) | Default | Meaning |
|---|---|---|
| `type` | `NONE` | See the list above and the table below |
| `direction` | `UP` | `UP`, `DOWN`, `LEFT`, `RIGHT`, `FORWARD`, `BACKWARD` (what it means depends on the type) |
| `duration-millis` | `400` | Length of the whole transition |
| `distance` | `0.6` | How far rows move (slide, drop) |
| `easing` | `EASE_IN_OUT` | `LINEAR`, `EASE_IN`, `EASE_OUT`, `EASE_IN_OUT`, `EASE_IN_CUBIC`, `EASE_OUT_CUBIC`, `EASE_IN_OUT_CUBIC`, `EASE_OUT_BACK`, `EASE_OUT_ELASTIC`, `EASE_OUT_BOUNCE` |
| `enter-direction`, `enter-distance` | unset, `-1` | Different direction or distance for the new page (negative distance = same as `distance`) |
| `fade` | `true` | Fade the text while it moves |
| `fade-full` | `true` | The old text fades out completely before the new text comes in (see below) |
| `fade-portion` | `1.0` | Share of the transition used for the fade (0 to 1) |
| `fade-millis`, `fade-easing` | `0`, `LINEAR` | Own fade time and easing |
| `sound` | unset | Sound for this transition, see [Sounds](sounds.md) |

With `fade: true` the old text slides out and fades out completely before the new text comes in (`fade-full: true`, the
default). Text opacity is a signed byte on the client, so the fade crosses 50 % with one snap and the exit phase is
250 ms longer; `fade-full: false` restores the old half fade.

### Fold transitions

`transition.type` can also fold the whole board with scale alone, without touching the text opacity, so glyphs and
their shadow stay solid and the client interpolates every step at its own frame rate:

| Type | Look |
|---|---|
| `FLIP` | The board squashes to a line in its middle and opens again with the new page, like a card turning over |
| `ZOOM` | The board shrinks to a point in its middle and grows back with the new page |
| `ROLL` | The page rolls up into its top edge and the new one unrolls from the bottom edge (`transition.direction: DOWN` turns it around) |
| `BLINDS` | Every row folds on its own, `lines.row-delay-millis` apart, the old page is gone before the first new row opens |
| `CUBE` | The page turns away around its vertical axis like the side of a cube, the new one turns in from the other side (`transition.direction: LEFT` mirrors it) |
| `SWING` | The board swings open on its left edge like a door and closes with the new page (`transition.direction: LEFT`: right edge) |
| `DROP` | The old page tips forward and falls by `transition.distance`, the new one drops in from above |
| `PUSH` | The old page is squeezed out to one side, the new one grows in from the other |
| `BOUNCE_IN` | The page shrinks away, the new one pops up with an overshoot |
| `SPIN_IN` | The page spins half a turn while it shrinks, the new one spins in |
| `STRETCH` | The page squeezes sideways to a line in its middle |
| `UNFOLD` | The page folds up into its top edge, the new one unfolds downwards |
| `TILT` | The page tips back onto its bottom edge, the new one stands up |
| `TWIST` | The page turns in place while it shrinks |
| `POP` | The page snaps away, the new one springs in |
| `FLAP` | The page turns over its middle line like a flap board |
| `CALENDAR` | The page flips back over its top edge |
| `LIFT` | The page floats up and shrinks, the new one rises from below |
| `SQUISH` | The page squashes flat and wide, the new one springs up |
| `WHIRL` | One full turn in place while the page shrinks |
| `WOBBLE` | The page shakes while it shrinks, the new one shakes in |
| `DIAGONAL` | The page turns over a slanted axis |
| `SCATTER` | Every row flies off its own way, the new rows fly into place |
| `SHUFFLE` | Rows slide out left and right in turn, the new ones slide back in |
| `CASCADE` | Rows fall away one by one, the new ones drop in from above |
| `SPREAD` | Rows drift apart and shrink, the new ones come together |
| `DOMINO` | Every row turns on its own like a card, one after another |
| `TICKER` | Every row flips over like a split-flap board |
| `RISE` | Rows float up one by one, the new ones rise from below |
| `CONVEYOR` | Rows run off to the side one by one, the new ones run in |
| `POPCORN` | Rows pop away one by one, the new ones pop up |
| `FAN` | Rows swing down from one edge like a fan, the new ones swing up |

Turning types end edge-on and shrink in the last quarter, so two pages are never visible at once.

`transition.duration-millis` is the whole fold, half to close and half to open, and `transition.easing` shapes the
opening; closing plays the same curve backwards (`EASE_OUT` gives a card that keeps turning through its edge,
`EASE_IN_OUT` a soft stop at both ends). The text changes only while the board is closed, the bar folds with the board
and its time only starts running once the new page stands. A fold keeps the board closed for 50 ms longer than half the
duration, so 600 ms folds switch on the same clock as a 400 ms slide with `fade-full`.

## Rows

| Key (under `animation.lines`) | Default | Meaning |
|---|---|---|
| `per-line` | `true` | One display per row. `false`: one display per frame, see [Frames and pages as one block](objects.md#frames-and-pages-as-one-block) |
| `keep-unchanged` | `false` | Rows whose text is the same in both frames stay in place |
| `row-spacing` | `0.28` | Distance between rows |
| `row-start-offset` | `0.0` | Moves the first row |
| `row-delay-millis` | `60` | Delay between the rows of a staggered transition |

With `per-line: true` each row slides on its own: rows start `lines.row-delay-millis` apart, counted only over rows that
move (rows that are blank or, with `keep-unchanged`, the same in every frame take no slot), and the whole old page is
gone before the first new row comes in.

## Progress bar

A bar under the text shows how long the current frame stays.

| Key (under `animation.bar`) | Default | Meaning |
|---|---|---|
| `mode` | `NONE` | `NONE`, `BAR` (a growing line) or `DOTS` (one dot per frame) |
| `row` | `-1` | Row the bar sits under. `-1`: under the last row that has text (trailing blank rows do not push it down), `0`: above the text |
| `offset-x`, `offset-y` | `0.0`, `-0.35` | Move the bar |
| `length`, `half-width` | `1.0`, `0.5` | Size of the bar |
| `thickness` | `1.0` | Height scale (4 reads well from 5 to 8 blocks) |
| `grow` | `BOTH` | `BOTH` grows from the middle to both edges, `RIGHT` and `LEFT` from one edge |
| `animate` | `true` | Grow over time |
| `follow-frame-color` | `true` | Use the colour of the frame text |
| `text-shadow` | `false` | Shadow on the bar |
| `background`, `foreground`, `backdrop` | grey / purple strike-through rows, `transparent` | Looks of the bar rows |
| `dot-count`, `dot-symbol`, `dot-separator`, `dot-shown-color`, `dot-pending-color` | `10`, `⏺`, space, `<#B716FA>`, `<dark_gray>` | Looks of the `DOTS` mode |

## Sound

`animation.sound` plays a quiet sound on every switch. `animation.transition.sound` and `animation.text-effect.sound`
override the sound of the transition and of the text effect, see [Sounds](sounds.md).

| Key (under `animation.sound`) | Default | Meaning |
|---|---|---|
| `enabled` | `false` | Play a sound on frame change |
| `key` | `minecraft:block.note_block.hat` | Sound id |
| `volume` | `0.35` | Volume |
| `pitch-min`, `pitch-max` | `1.6`, `2.0` | Pitch is picked in this range |
| `radius` | `16` | Players within this many blocks hear it |

## Clickable pages (old format)

`animation.interactive` (pages of rows players hover and click) is turned into a [3D menu](menus.md) once when the object
loads: the hologram becomes a menu in `LIST` layout at the same place with the same style, every row a button with its text,
hover text and click (`page:`, `page-next` and `page-prev` open the matching menu page, `message:`, `console:`, `command:`
and the others keep their action). Hover size, cooldown and sounds move to the menu settings. The old file is kept in
`backups/migrate-<time>/`. Switched off clickable pages (`enabled: false`) are dropped. New clickable boards are built as
menus, see [Menus](menus.md).

## Text effects

`animation.text-effect` animates the letters of every row; a row that starts with `<fx:type[:number][:#colour:#colour]>`
gets its own effect (the number is the step in ms, the marquee width or the counter time). Row effects also work on
boards that show all rows in one display (`per-line: false`, fold transitions such as `FLIP`, merged rows) and on
hologram pages (from the moment a page shows): only the
marked row animates, the other rows stay as they are. A placeholder such as `%player%` counts as one letter: it
appears whole, never cut in half, and the counter leaves its digits alone.

![Text effects](../assets/text-effects.gif)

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
text:
  - "<b>TOP MONEY"
  - "<fx:counter:1800><white>Steve <gray>▶ <green>12,500"
animation:
  text-effect: { type: TYPEWRITER, step-millis: 45 }
```

Per-row effects:

```yaml
text:
  - "<fx:typewriter:50><#FFDF25><b>Typewriter</b> letter by letter"
  - "<fx:scramble:45><#7AA7FF>Scramble decodes the row"
  - "<fx:rainbow><b>Rainbow colours</b>"
  - "<fx:wave:90><white>A wave of light runs by"
  - "<fx:gradient:#00B0FF:#B24BF3>Sliding gradient"
  - "<fx:counter:1800><#99FC00>Counter 12,500 coins"
```

Plain `text:` without pages shows `animation.text-effect` and row effects as well: the text then counts as one
frame that never changes. Effects start again with every frame, only change text when a step changes, and play only while a player is within
`text-effects.animate-distance` (32); farther away the row stands still. Effects work on rows without placeholders; a placeholder in another row of the
same board is fine.

Keys of `animation.text-effect` (all optional, defaults under `text-effects` in `config.yml`, see
[Config reference](config.md#text-effects)): `type`, `step-millis`, `update-millis`, `color-steps`, `width`, `gap`,
`duration-millis`, `color`, `second-color`, `charset`, `cursor`, `sound`.

What an effect costs is set per type: `step-millis` is the speed (one letter or one colour position per step),
`update-millis` how often a new text is sent (WAVE, RAINBOW and GRADIENT 200, so 5 updates a second at the same speed;
0 = every step), `color-steps` rounds the colours to that many levels so neighbouring letters share one colour and the
packet gets smaller (WAVE 12, RAINBOW 16, GRADIENT 8; 0 = off). A row is only sent when its text really changed, as one
flat list of coloured runs, and only to players looking towards it: rows outside `text-effects.view-cone-degrees` (75,
measured from the view direction, 0 = always send) are held back and sent the moment the player turns, rows closer than
`text-effects.view-always-within` (6) always go out. `/display debug perf` lists the updates per effect type and how many
were held back.
