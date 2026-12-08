# Animations and text effects

Text holograms animate under the `animation` key: a transition between pages, an optional progress bar, a sound and
text effects. The pages themselves are `pages:` with `page-click: false`, see [Pages](text.md#pages). `animation.frames`
below still plays, but is turned into `pages` when an object loads; the editor only shows **Pages**.

![FLIP transition](../assets/transitions-flip.gif)

```yaml
animation:
  enabled: true
  loop: true
  frame-duration-millis: 1300
  transition:
    type: FLIP
    duration-millis: 600
    easing: EASE_IN_OUT
  lines:
    per-line: false
  bar:
    mode: BAR
  frames:
    - ["<#FF6B6B><b>PAGE 1</b>", "<white>FLIP turns the board", "<gray>like a card"]
    - ["<#7AA7FF><b>PAGE 2</b>", "<white>ZOOM, ROLL, CUBE,", "<gray>SWING, PUSH and more"]
    - ["<#99FC00><b>PAGE 3</b>", "<white>transition.type", "<gray>transition.duration-millis"]
```

The `text` of the hologram is what shows without frames. Hologram frames play without a trigger
(`animation.trigger` only applies to models). `animation.enabled` counts as `true` when it is missing.

You get a hint when saved frames cannot play: `animation.enabled: false`, clickable pages switched on, an object that is
not a text hologram, or `animation.frames` not being a list.

Looping hologram frames run on the shared server clock: objects with the same frame durations and transition length
switch together, also after a reload. `/display play <name>` runs one transition early and then locks back on, while
`random-order: true` and `loop: false` keep their own timing.

## Frames (old format)

A frame is a list of rows, a single string, or a map:

```yaml
frames:
  - ["row one", "row two"]
  - "a single row"
  - text: ["row one", "row two"]
    duration-millis: 8000
    click-command: "warp spawn"
```

| Key (under `animation`) | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Play the frames |
| `loop` | `true` | Start again after the last frame |
| `random-order` | `false` | Pick the next frame at random |
| `frame-duration-millis` | `4000` | How long a frame stays (50 to 3 600 000), overridable per frame with `duration-millis` |
| `scale` | `1.0` | Scale of the animation display |
| `frames` | none | The frames |

## Transitions

`animation.transition.type`: `NONE` (default), `SLIDE`, `FLIP`, `ZOOM`, `ROLL`, `BLINDS`, `CUBE`, `SWING`, `DROP`, `PUSH`,
`BOUNCE_IN`, `SPIN_IN`.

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
| `SWING` | The board swings open on its left edge like a door and closes with the new page (`RIGHT`: right edge) |
| `DROP` | The old page tips forward and falls by `transition.distance`, the new one drops in from above |
| `PUSH` | The old page is squeezed out to one side, the new one grows in from the other |
| `BOUNCE_IN` | The page shrinks away, the new one pops up with an overshoot |
| `SPIN_IN` | The page spins half a turn while it shrinks, the new one spins in |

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

## Clickable pages

Set `animation.interactive.enabled: true` and describe pages with lines players can hover and click.

```yaml
animation:
  interactive:
    enabled: true
    pages:
      main:
        lines:
          - "<white>Choose a mode"
          - { text: "<green>▶ Play", click: "command:warp games", hover-text: "<yellow>▶ Play" }
          - { text: "<gray>Next page ▶", click: page-next }
      second:
        lines:
          - "<white>Second page"
          - { text: "<gray>◀ Back", click: page-prev }
```

Click values: `page-next`, `page-prev`, `page:<name>`, `command:<command>` and `message:<text>`.

| Key (under `animation.interactive`) | Default | Meaning |
|---|---|---|
| `enabled` | `false` | Switch pages on |
| `hover.scale` | `1.3` | Scale of a hovered line |
| `hover.duration-millis` | `120` | Time of the hover change |
| `hover.half-width`, `hover.half-height` | `0.9`, `0.5` | Size of the hover zone |
| `hover.max-distance` | `8.0` | Farthest distance a hover registers |
| `hover.only-clickable` | `true` | Only lines with a `click` react |
| `hover.sound.*` | off | `enabled`, `key`, `volume`, `pitch` of the hover sound |
| `switch.millis` | `150` | Time of a page switch |
| `switch.distance` | `0.8` | How far lines move while switching |
| `switch.easing`, `switch.out-easing`, `switch.in-easing` | `EASE_IN_OUT_CUBIC`, `EASE_IN_CUBIC`, `EASE_OUT_CUBIC` | Easings of the switch |
| `switch.out-direction`, `switch.in-direction` | `RIGHT`, `LEFT` | Where the old page leaves and the new one comes from |
| `switch.row-delay-millis` | `0` | Delay between rows while switching |
| `click.button` | `ANY` | `ANY`, `LEFT`, `RIGHT` |
| `click.cooldown-millis` | `300` | Cooldown of a click |
| `click.cancel-event` | `true` | Cancel the underlying interaction |
| `click.sound.*` | on | `enabled`, `key`, `volume`, `pitch` of the click sound |

Keys of a page line (a plain string is a line with only `text`):

| Key | Meaning |
|---|---|
| `text`, `hover-text` | Row text and the text while hovered |
| `line` | Row number the line sits on (defaults to the position after the previous line) |
| `click` | `page-next`, `page-prev`, `page:<x>`, `command:<command>`, `message:<text>` |
| `hoverable`, `static` | Force or forbid hover; keep a line fixed |
| `hover-group` | Lines with the same group hover together |
| `offset-x`, `offset-y`, `offset-z`, `scale`, `hover-scale` | Placement and size of a line |
| `half-width`, `hit-offset-y`, `hit-half-height` | Shape of the click zone |

## Text effects

`animation.text-effect` animates the letters of every row; a row that starts with `<fx:type[:number][:#colour:#colour]>`
gets its own effect (the number is the step in ms, the marquee width or the counter time). Row effects also work on
boards that show all rows in one display (`per-line: false`, fold transitions such as `FLIP`, merged rows) and on
hologram pages (`pages` and `animation.interactive` pages, from the moment a player turns to the page): only the
marked row animates, the other rows stay as they are.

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
animation:
  text-effect: { type: TYPEWRITER, step-millis: 45 }
  frames:
    - ["<b>TOP MONEY", "<fx:counter:1800><white>Steve <gray>▶ <green>12,500"]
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

Plain `text:` without frames and pages shows `animation.text-effect` and row effects as well: the text then counts as one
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
