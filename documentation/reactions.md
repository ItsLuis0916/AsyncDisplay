# Reactions and templates

![Glow and pop on look](../assets/reactions-look.gif)

Any object can have a `reactions` list (up to `life.max-reactions-per-object`, default 32). Reactions run per player:
only the triggering player sees them.

```yaml
reactions:
  - { trigger: LOOK, effect: POP, scale: 1.2 }
  - { trigger: RIGHT_CLICK, effect: MESSAGE, value: "<green>Hello %player%" }
```

## In the editor

The **Reactions** page is sorted by when something happens: **When looked at**, **When someone comes near**, **When they
walk away**, **On click** and **Always** (`IDLE`). Each part lists its reactions by name (*Glow blue*, *Sound: bell*,
*Command: /shop*); a click opens exactly that reaction with its main setting on the same page. **+** next to a part adds
one: pick what happens (Glow, Sound, Title ...), the new reaction opens right away and is kept when you press **Save**
(Back without Save adds nothing). Its page has **When** (to move it to another part) and the fields of its kind; the
picker only offers kinds that fit the object. On an NPC, emotes set on the Emotes page show up in their part as
*Wave (Emotes)* and open that page. **Range and condition**, **Size and
motion** and **Timing** hold the rest. The tables below give the names used in the dialog next to the names in the file.

## Triggers

| Trigger | In the dialog | Fires when |
|---|---|---|
| `LOOK` | Looked at | A player starts looking at the object |
| `LOOK_AWAY` | Looked away | A player stops looking at it |
| `NEAR` | Comes near | A player comes within range |
| `LEAVE` | Walks away | A player leaves the range |
| `LEFT_CLICK` | Left click | A player left clicks it |
| `RIGHT_CLICK` | Right click | A player right clicks it |
| `CLICK` | Left or right click | A player left or right clicks it (one reaction, one cooldown for both; `ANY_CLICK` is read as `CLICK`) |
| `IDLE` | Always | Continuously, or every `every-millis` |

Looking and walking up are measured on the object's hitbox: `LOOK` fires within `life.look.range` (4.5) blocks of the
box, `NEAR` within `life.near.radius` (3.5, with `life.near.hysteresis` 1.0). `LOOK` uses the same hitbox as clicks and
stops at solid blocks, so a pop or sound only plays where a click would land.

## Effects

| Effect | In the dialog | Does | Main keys |
|---|---|---|---|
| `POP` | Pop | Scales the object up | `scale` |
| `GLOW` | Glow | Glow colour | `color`: a colour name (`aqua`, `red`, ...) or `#RRGGBB` |
| `TEXT` | New text | Replaces the text | `text` |
| `BOB` | Bob up and down | Floats up and down | `height`, `period-millis` |
| `SPIN` | Spin | Turns | `period-millis` |
| `PULSE` | Pulse | Grows and shrinks softly | `scale`, `period-millis` |
| `SWAY` | Sway | Tilts left and right | `angle`, `period-millis` |
| `FLOAT` | Float and tilt | Floats and tilts a little | `height`, `angle`, `period-millis` |
| `SHAKE` | Shake | A short wobble that dies down | `angle`, `period-millis`, `duration-millis` |
| `BOUNCE` | Bounce | Hops, lower each time | `height`, `period-millis`, `duration-millis` |
| `EMOTE` | Emote | NPC emote, or a chain `wave>bow` | `value` |
| `ANIMATION` | Animation | Plays a model clip once, then the model goes back to its start pose (or its loop) | `value` |
| `SOUND` | Sound | Sound for the player | `value`: `sound [volume] [pitch]` |
| `PARTICLE` | Particles | Particles around the object (particles without extra data, or dust) | `value`, `count`, `color` |
| `COMMAND` | Player command | The player runs a command | `value` |
| `CONSOLE` | Console command | The console runs a command | `value` |
| `MESSAGE` | Chat message | Chat message | `value`: one string (`<newline>` breaks lines) or a list, one row per entry |
| `DIALOG` | Dialog window | Opens a dialog | `value` |
| `SERVER` | Send to server | Sends the player to another server behind Velocity or BungeeCord (plugin message `Connect` on `actions.proxy-channel`; Velocity needs `bungee-plugin-message-channel = true`) | `value`: server name |
| `TELEPORT` | Teleport | Teleports the player (async, Folia safe) | `value`: `world x y z [yaw pitch]`, placeholders work |
| `GIVE` | Give item | Gives an item, what does not fit drops at the feet | `value`: `item [amount] [name] \| lore \| lore`, MiniMessage in name and lore, at most `actions.give-max-amount` |
| `ACTIONBAR` | Actionbar text | Text above the hotbar while the trigger holds (looking, near, always; a click shows it `life.hud.show-millis`). Replaces the standard click hint of this object, empty text = no hint | `value` |
| `TITLE` | Title + subtitle | Big title in the middle of the screen, once | `value`, `subtitle`; times under `life.hud.title` |
| `BOSSBAR` | Bossbar | Bar at the top while the trigger holds | `value`, `color`: `white`, `pink`, `blue`, `red`, `green`, `yellow`, `purple` |
| `POPUP` | Popup top right | A toast like a finished advancement, once | `value`; icon, frame and how long under `life.hud.popup` |
| `PAGE` | Turn the page | Turns a text hologram with [pages](text.md#unfold-when-looked-at) for this player only, with the board's transition | `value`: `next` (default), `previous`, `first` or a page number |

`ACTIONBAR`, `TITLE` and `BOSSBAR` have **Countdowns** on their page, the same as a hologram text: copy the
countdown's placeholder into the text and it keeps counting while it shows (action bar and bossbar update every
`life.hud.refresh-millis`).

`BOB` is called **Bob up and down** in the dialog and `FLOAT` **Float and tilt**.

Further keys: `if` (see below), `range` (0 = the standard range of the trigger, the dialog names it in blocks), `delay-millis`, `duration-millis`, `cooldown-millis`, `cancel-on-end` (drop a
delayed reaction if the condition ends first), and for `IDLE` `every-millis` and `when` (`ALWAYS`, or `ALONE` to pause
while a player is in range). `COMMAND`, `CONSOLE`, `SERVER`, `TELEPORT` and `GIVE` always have at least `life.command-cooldown-millis` of cooldown.
The dialog shows the `-millis` values in seconds (**Waits before it starts**, **Lasts, 0 = automatic**, **Pause before it can happen again**, **Repeats every, 0 = nonstop**)
and writes them back in milliseconds. Defaults are under `life` in `config.yml`, accepted ranges under `limits.reactions` (see [Config](config.md#limits)).

`COMMAND` and `CONSOLE` values work with or without the leading slash, `kit` and `/kit` run the same command. `%player%`
is replaced with the name of the player who triggered it.

## Clicks from a distance

`LEFT_CLICK`, `RIGHT_CLICK` and `CLICK` work from further away than vanilla reach: a swing or use in the air checks the
line of sight against the object up to `range` blocks (default `life.click.range`, 12), and a solid block in between
stops it. The arm swing from dropping an item or from hitting a real mob, player or other entity is no click,
and neither is using an item on one. A click that already hit the object counts once, and every reaction of that click runs
(for example `MESSAGE` and `SOUND` together), each with its own `range` and `cooldown-millis`. The client only reports a
right click in the air while an item is in the hand, so far right clicks with an empty hand only work within the client reach below.

Menu buttons, page arrows and profile boards are covered by whatever stands in front of them: behind a solid block,
or behind a mob or player you can see, they do not light up, and the click goes to the block or the mob. Somebody
standing behind them changes nothing.

`life.click.client-reach` (6.0, 0 = off) raises the player's entity interaction range on the Java client only, and only
while the player looks at a clickable NPC, model or hologram within its click `range` and that reach (same ray as
`LOOK`, solid blocks stop it), or while the look points within `life.click.client-reach-cone` (30 degrees, 0 = off) of
one that is within that reach. The second part
makes the first click after turning to an object count: the look reaches the server a moment after the turn, and a
click before that would otherwise be lost. Once neither holds, the client gets back exactly the server's value
(modifiers such as creative included), so mobs and players are targeted at normal range. Packets go out only on a change. The
client then hits the hitbox with both buttons, also with an empty hand. The server keeps the vanilla value: while the
range is raised, and for a second after, attacks and interactions with real entities further away than that value plus
`life.click.entity-guard-slack` are cancelled. Bedrock players are left out. A click on a hitbox still has to be within the reaction's `range`.

## Messages

A `MESSAGE` can be written like hologram text, one row per entry; an empty entry is an empty row (sent as a space, some
clients drop truly empty chat rows). Old single strings with `<newline>` keep working. In the reaction dialog the message
is a multi-line field (one row per line), and rows can be set on their own:

```yaml
reactions:
  - trigger: LEFT_CLICK
    effect: MESSAGE
    value:
      - "<#FFF59D>☀ <b>WELCOME</b> ☀"
      - ""
      - "<white>Hello <#FCD600>%player%<white>!"
      - "<#99FC00>$ <b>STORE</b> <gray>▶ <#99FC00><u><click:open_url:https://example.net/store>example.net/store</click></u>"
```

```
/display set welcome reactions.0.value.2 <white>Have fun, <#FCD600>%player%<white>!
/display set welcome reactions.0.value.3
```

The second line removes row 4.

## One reaction for both buttons

`CLICK` saves writing the same reaction twice; it runs next to `LEFT_CLICK` or `RIGHT_CLICK` reactions on the same
object, each reaction once per click. Fancy NPC imports turn `ANY_CLICK` actions into `CLICK` reactions.

```yaml
reactions:
  - { trigger: CLICK, effect: MESSAGE, value: ["<#00BFFC><b>DISCORD</b>", "<white>discord.example.net"], cooldown-millis: 3000 }
  - { trigger: LOOK, effect: GLOW, color: "#00BFFC" }
```

## Glow, pop and motion

A hex `color` is exact on model parts, holograms and rig NPCs (display glow colour). NPCs without a rig (also past
`npc.rig.lod-distance`) glow in a team colour, so they get the nearest of the 16 chat colours. Bedrock has no glow
outline, Bedrock players see none. A `GLOW` reaction lights the NPC or model only; labels linked to it grow with it but
never get a coloured background.

`POP` on a player or mob NPC without a rig changes the scale attribute, which the client does not interpolate. It grows
in small eased steps over `life.defaults.attribute-scale-ticks` (default 8); rigged NPCs, models and holograms
interpolate on the client over `life.defaults.transition-ticks`.

`PULSE`, `SWAY` and `FLOAT` are continuous like `BOB` (use `trigger: IDLE` with `when: ALWAYS`, or `LOOK`); `SHAKE` and
`BOUNCE` play once per trigger, for example on a click or `IDLE` with `every-millis`. They work on holograms, models and
rig NPCs (a rig tilts as a whole). Defaults under `life.motion` in `config.yml`; waves send one keyframe per
`life.motion.segments` of their period, shakes and bounces one per tick, all a step ahead.

`BOB` and `SPIN` send one keyframe per `life.bob-segments` (default 12) or `life.spin-segments` (default 24) of their
period, never more often than `life.motion-step-ticks`; the client interpolates in between.

## Linked objects

A hologram attached to an NPC or model reacts together with its carrier, see [Attach and link](objects.md#attach-and-link).

On an NPC, emotes on look, near and click are set on the **Emotes** page and do not show up here a second time.
**Look** says that its glow is always on while a `LOOK` + `GLOW`
reaction only glows while someone looks.

## Templates

A template is a named set of reactions. Applying a template adds its reactions to the existing ones.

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

Use **Add from template** and **Save as template** in the reactions dialog, or the `/display template` commands. Your
own templates are saved in `templates/`; only those can be deleted with the command. Saving never overwrites a broken
template file. The built-in ones live in `templates.yml` and are merged on update:

```yaml
templates:
  glow-look:
    label: "Glow on look"
    reactions:
      - { trigger: LOOK, effect: GLOW, color: aqua }
      - { trigger: LOOK, effect: SOUND, value: "minecraft:block.amethyst_block.chime 0.35 1.4", cooldown-millis: 1500 }
```

## Conditions

Every reaction can have `if:`. It only runs for players who pass it:

```yaml
reactions:
  - { trigger: CLICK, effect: MESSAGE, value: "<gold>Welcome back, VIP", if: "perm:asyncdisplay.vip" }
  - { trigger: CLICK, effect: MESSAGE, value: "<gray>Get VIP in the store", if: "!perm:asyncdisplay.vip" }
  - { trigger: LOOK, effect: GLOW, color: gold, if: "%vault_eco_balance% >= 1000" }
```

- `perm:<permission>` and `!perm:<permission>`.
- A placeholder comparison: `>=`, `<=`, `>`, `<` (numbers, thousands commas are ignored), `==`, `!=` (text, any case) and `contains`. `!` in front negates any condition.
- Results are cached per player for `conditions.cache-millis` and refreshed every `conditions.refresh-ticks` on the player's own thread, so a reaction never calls PlaceholderAPI in the reaction tick. A condition that was just added counts as not passed until the first refresh.

Hologram text lines take the same conditions at the start of the line, see [Text](text.md#conditions).
