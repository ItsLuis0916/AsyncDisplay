# Text and MiniMessage

Hologram text, NPC names, frames, pages and chat messages of reactions are written as
[MiniMessage](https://docs.advntr.dev/minimessage/format.html).

```yaml
text:
  - "<#FFF59D>☀ <b>ASYNCDISPLAY</b> ☀"
  - "<gray><i>{{Server Hologram}}</i>"
  - "<white>"
  - "<white>Welcome <head:%player_name%> <#FCD600>%player_name%!"
  - "<#ffd401><u>Need help?</u>"
```

- One entry of the list is one row. An empty entry or `<white>` is an empty row.
- Colours: named (`<red>`), hex (`<#RRGGBB>`), gradients (`<gradient:#00B0FF:#B24BF3>`), rainbow (`<rainbow>`).
- Styles: `<b>`, `<i>`, `<u>`, `<st>`, `<obf>`; `<reset>` ends everything.
- `<click:open_url:https://example.net>text</click>` and the other click events work in chat messages of `MESSAGE`
  reactions (hologram rows are not clickable, use [pages](animations.md#clickable-pages-old-format) for that).
- Text that contains no `<...>` tag is read as legacy text with `&` codes and `&#RRGGBB`.
- A placeholder that returns `&` codes (a rank prefix with `&c&l` for example) is coloured next to MiniMessage tags
  too. An `&` you type into such a row yourself stays an `&`.
- As in a static hologram, a MiniMessage tag left open continues into the next row.
- Symbols and emoji render with the client font. Test a symbol in game before you build on it: some characters show
  as a box or a blob.

## Placeholders

- `%player%` is the name of the viewing player and works without PlaceholderAPI. In `command:` / `COMMAND` values it is
  the player who clicked.
- With PlaceholderAPI installed every `%placeholder%` is resolved **per viewer**, so every player sees their own value.
  Placeholders refresh every `render.placeholder-refresh-millis` (1000) and only for viewers within
  `render.placeholder-distance` blocks (48, times the scale; 0 = always).
- Placeholders that are the same for everyone can be listed in `render.shared-placeholders` (globs). They are resolved
  once per refresh instead of once per viewer. Only list placeholders that do not depend on the player. The default is
  `server_*`, `asyncleaderboard_*_name_*` and `asyncleaderboard_*_amount_*`.
- Text effects work on rows without placeholders, see [Animations](animations.md#text-effects).

## Heads and sprites

`<head:name>` and the other MiniMessage object tags are rendered by the client. Bedrock cannot draw them: they are
removed, or replaced by the symbol in `bedrock.object-symbol` (empty by default), see [Bedrock](bedrock.md).

## Player profiles on a list

Rows of a board (a leaderboard, for example) can open the profile of the player they name. Looking at such a row
makes it pop for that player: it grows a little around its own middle (in two ticks), turns into the hover colour, gets the arrows
around it and a soft sound plays. The highlight follows the crosshair every tick: the next row pops in the same moment the previous one is back to normal. A click flips the board away for that player only
and shows the player's profile in its place: on the left an NPC with that player's skin in full size, standing on the
ground below the board, and to its right the stat rows from `profile.lines` in larger left-aligned text with **Back**
underneath. NPC and card are centred together on the board; NPC and card stand at fixed spots beside each other, placed by the yaw of the board, and the card only turns on the spot to face the player; the card is never
taller than the list was (it shrinks towards the board size if it has to). `layout: stacked` puts the card above the NPC
instead. The list stays hidden for that player until they go back, from every
angle and also when the board changes its page or is sent again. Pages that turn by themselves wait for that player meanwhile. Everybody else keeps the normal list.

Mark the rows with `profile:` next to `text` (inside a page, or on a text hologram without pages). The key is the row
number in that page (first row = 1), the value is the player name, usually a placeholder:

```yaml
page-bar: true
pages:
  - text:
      - "&#8BF808$ &lTOP BALANCE"
      - "&f"
      - "&#8BF808① &f%asyncleaderboard_money_name_1% &8∙ &#8BF808%asyncleaderboard_money_amount_1%"
      - "&#8BF808② &f%asyncleaderboard_money_name_2% &8∙ &#8BF808%asyncleaderboard_money_amount_2%"
    profile:
      3: "%asyncleaderboard_money_name_1%"
      4: "%asyncleaderboard_money_name_2%"
```

```yaml
text: [ "<gold>Staff", "<white>Notch", "<white>jeb_" ]
profile:
  2: Notch
  3: jeb_
```

- The name is resolved for the player who looks. A row whose name is empty, one of `profile.unusable-names` (`-`,
  `none`, ...), not a valid player name or still a `%placeholder%` is not clickable and not highlighted.
- Rows work best with `style.alignment: CENTER` (the default). Rows that wrap onto two lines are not supported.
- The profile rows come from the `profile.lines` list in `config.yml`, the same for every board. `{name}` is the
  player's name. Every `%placeholder%` is resolved for the profile player as an offline player through PlaceholderAPI, so
  only placeholders that work for offline players show values. A placeholder that gives nothing shows
  `profile.empty` instead. Check one with `/papi parse <offline player> %placeholder%`. Without PlaceholderAPI every
  one of them shows `profile.empty`.
- The NPC takes the skin of that player (same lookup and cache as other NPCs), looks at the viewer and exists only for
  the viewer. It is a temporary object named `profile-<id>`, gone when the profile closes.
- List and profile turn into each other in one move, no fades: the clicked row flies up and becomes the title, the
  other rows fold into it one after another, the stat rows unfold under the title and the NPC grows out of the ground.
  **Back** plays the same move backwards. Once the profile is open the NPC plays one random emote from `npc.emotes`.
  `profile.morph` sets the timing in ticks.
- **Back** goes back to exactly the page the player came from. It also happens by itself after
  `profile.timeout-seconds` without looking at the board, or when the player walks further than
  `profile.leave-distance` away or leaves the world. While a profile is open the ◀ ▶ page buttons of the board are
  hidden for that player.
- Click with either mouse button, also with an empty hand. Bedrock players keep the plain list.

| Key (under `profile` in `config.yml`) | Default | Meaning |
|---|---|---|
| `enabled` | `true` | `false` turns all of it off |
| `reach` | `8.0` | How far away a row can be looked at and clicked |
| `morph.title-ticks` | `8` | Flight of the clicked row to the title |
| `morph.collapse-ticks`, `morph.collapse-stagger-ticks` | `5`, `0.5` | How long one list row folds away, and how much later each row further from the clicked one starts |
| `morph.unfold-start-ticks`, `morph.unfold-ticks`, `morph.unfold-stagger-ticks` | `6`, `5`, `1.0` | When the first stat row unfolds, how long one takes, gap between them |
| `morph.npc-start-ticks`, `morph.npc-ticks` | `6`, `8` | When the NPC starts to grow and for how long |
| `click-cooldown-millis` | `300` | Time between two clicks of one player |
| `timeout-seconds` | `30` | Back after this long without a look at the board, `0` = never |
| `leave-distance` | `12.0` | Back when the player is further away than this (blocks) |
| `lines` | name, balance, playtime, kills, deaths | Profile rows, MiniMessage or `&` codes, placeholders allowed |
| `empty` | `<dark_gray>-` | Shown instead of a placeholder that gives nothing |
| `unusable-names` | `-`, `---`, `none`, `null`, `n/a` | Names that make a row not clickable |
| `layout` | `side` | `side` = NPC left, card right; `stacked` = card above the NPC |
| `text-scale` | `1.3` | Size of the profile card compared with the board |
| `side-gap`, `bottom-gap` | `1.4`, `0.15` | Blocks between NPC and card (`side`), and between ground and card (`side`) |
| `hover.scale` | `1.15` | Size of the row under the crosshair and of the looked at Back button |
| `hover.color` | `#FFF874` | Colour of that row |
| `hover.bold` | `false` | Also turns that row bold |
| `hover.prefix`, `hover.suffix` | `▶ `, ` ◀` | Put around that row, `""` = none |
| `hover.sound`, `click.sound` | see config | `sound volume pitch`, `none` = silent |
| `back.text`, `back.hover-color` | `<gray>◀ Back`, `#FFF874` | Back button |
| `npc.scale`, `npc.look-radius`, `npc.gap` | `1.3`, `12.0`, `0.15` | The NPC in the profile, `gap` is the space to the card with `stacked` |
| `npc.grow` | `true` | The NPC grows in and shrinks away with the card |
| `npc.rig` | `true` | The NPC is built as a rig, so it grows smoothly and plays every emote. The body parts of a skin are built once (needs the MineSkin key); until then the NPC appears in one step |
| `npc.emotes` | `wave, cheer, bow, clap, flex, dab, laugh` | One of these once the profile is open, `name:weight` as in the idle pool, `[]` = none |
| `npc.fallback-skin` | `MHF_Steve` | Skin for a name without a Minecraft account |
| `npc.prefix` | `profile-` | Name prefix of the temporary NPCs |

## Rows that do not fit

`style.line-width` wraps a row at that many pixels. `style.alignment` is `CENTER`, `LEFT` or `RIGHT`. A row that is only
spaces is sent empty and without background on Bedrock.

## Pages

A text hologram can have `pages:` instead of one text. Page 1 is what everyone sees first. The pages turn on click, by
themselves, or both:

| Key | Default | Meaning |
|---|---|---|
| `page-click` | `true` | A click on the hologram (left or right, within `life.click.range`) turns to the next page for that player only. With a transition under `animation.transition` that player sees it on their own, see [Page bar](#page-bar). With a single page a click does nothing: no click box, no look hint |
| `page-every-seconds` | `0` | Turns the pages by itself (0 = never). With `page-click: false` all players see the same page and the transition under `animation.transition` plays (FLIP, SLIDE and the others, see [Animations](animations.md#transitions)) |
| `seconds` (on one page) | - | This page stays longer or shorter than `page-every-seconds` |
| `click-command` (on one page) | - | Command a click runs while this page shows (only with `page-click: false`) |
| `icon` (on one page) | `●` | One symbol for this page in the [page bar](#page-bar) |
| `title` (on one page) | first row without formatting | Name of the page in the hint on the ◀ ▶ buttons |
| `color` (on one page) | `#FFFFFF` | Hex colour of that symbol while the page shows |
| `page-bar` | on if a row has `{page-bar}` | `true` adds the bar as the last row of every page with ◀ ▶ buttons next to it, `false` removes it |
| `page-bar-symbols` | `5` | How many symbols the bar shows (1 to 15) |

After the last page it starts again. `{page}` and `{pages}` show the numbers. A text effect (`animation.text-effect` or
`<fx:...>` at the start of a row) plays again each time a page shows.

```yaml
pages:
  - [ "<gold>Rules", "<white>Be nice", "<gray>Page {page}/{pages}" ]
  - text: [ "<gold>Rules", "<white>No griefing", "<gray>Page {page}/{pages}" ]
    seconds: 8
page-every-seconds: 4
page-click: false
animation:
  transition:
    type: FLIP
```

### Page bar

`{page-bar}` in a row of a page (or `page-bar: true`, which adds the row at the end) draws one line that shows where
the player is: `⚡ 🗡 ☠ ❤ ◆` with five symbols (`page-bar-symbols`): two before the current page, the current page
in the middle in its `color`, two after, the rest gray. The ring wraps around, so page 1 is preceded by the last
page. With fewer pages than symbols the bar shows the pages that exist, the current one in the middle.

```yaml
page-bar: true
pages:
  - text: [ "<gold>PvP Points", "%asyncleaderboard_pvp_name_1%" ]
    icon: "⚡"
    color: "#ff9f1a"
    title: "PvP Points"
  - text: [ "<gold>Kills", "%asyncleaderboard_kills_name_1%" ]
    icon: "🗡"
    color: "#fc0000"
```

Half a row below the bar sit two buttons, `◀ | ▶`. They are their own displays, larger than the text, grow with
`style.scale` and turn with the board. They work like the buttons of a [menu](menus.md): looking at one makes it
grow and turn yellow with a soft sound, a left or right click (also with an empty hand) presses it in and turns that
player to the previous or next page. Clicks while a page is still turning are ignored (`cooldown-millis`). Only that
player sees the change. A click anywhere else on the board does nothing; without a bar `page-click` works as before.

While the player looks at the bar or the buttons the action bar shows `Use the ◀ ▶ arrows to switch pages`. Looking at
the rows above shows no hint, so the action bar never covers a row of the board.

The transition under `animation.transition` plays for that player only and looks the same as when all players see the
pages turn (see [Fold transitions](animations.md#fold-transitions)), in `animation.transition.duration-millis` with
its `easing`. Types with a side follow the button: ▶ moves the old page out to the left and brings the new one in from
the right, ◀ the other way (`PUSH`, `CUBE`, `SWING`; `SPIN_IN`, `TWIST`, `WHIRL`,
`DIAGONAL`, `SHUFFLE`, `DOMINO`, `CONVEYOR` and `FAN` are mirrored for ◀); `FLIP` turns the card away from the button and `ROLL` rolls up
for ▶ and down for ◀. `transition.direction` does not count here. `SLIDE` and fades play as `FLIP`. A click while a
page is still turning waits: the board closes, then opens with the page asked last. Bedrock players get no turn, the
page changes at once.

Symbols, default icon and colours, the default symbol count and the buttons (size, gap to the bar, colours, hover and
press scale, sounds, reach) are under `life.page-bar` in `config.yml`. Bedrock players see page numbers and `<` `>` in
the bar instead of the icons and buttons, because most icons are not in the Bedrock font; looking at `<` or `>` and
clicking turns the page there too, without the animation.

One board can change its buttons with a `page-bar-button` block, in the editor under Look ▷ Pages ▷ Buttons (only
while the page bar is on). Every key left out takes the value from `config.yml`, and a save rebuilds the buttons at once:

| Key | Editor | Meaning |
|---|---|---|
| `size` | Size | Button size against the text |
| `below` | Space under the bar | Rows between the bar and the buttons |
| `gap` | Space to the separator | Blocks between each button and the separator |
| `color`, `hover-color` | Colour, Hover colour | A name or `#RRGGBB`, `default` = from `config.yml` |
| `hover-scale` | Hover size | Growth while looked at |
| `separator`, `separator-color` | Separator, Separator colour | Sign between the two buttons |
| `cooldown-millis` | Wait between clicks | Least time between two clicks of one player |

The three colours, like the `color` of a page, take a colour name, `#RRGGBB`, `default` or nothing. Other words are
refused; a value already in the file stays until you change it.

```yaml
page-bar-button:
  size: 2.5
  hover-color: "#00FF00"
```

### Unfold when looked at

A `PAGE` [reaction](reactions.md#effects) turns the pages for the player who triggers it, with the transition under
`animation.transition` (the same as the ◀ ▶ buttons). That makes labels that open while a player looks at them, for
example above an NPC: page 1 is short, page 2 has the whole text.

```yaml
page-click: false
pages:
  - [ "<#FFDF25><b>Fisher Bob", "<green>free", "<gray>▼ LOOK here ▼" ]
  - [ "<#FFDF25><b>Fisher Bob", "<white>Sells fresh fish", "<white>and buys your catch", "<gray>Opens at sunrise" ]
reactions:
  - { trigger: LOOK, effect: PAGE, value: 2 }
  - { trigger: LOOK_AWAY, effect: PAGE, value: 1 }
animation:
  transition: { type: ROLL, duration-millis: 300 }
```

Looking away and back quickly does not flicker: a turn that already runs plays to the closed board and then opens the
page asked last. A text display grows upwards, so a label that follows an NPC (`attach`) unfolds up and never into
the NPC. With `page-click: false` a click does not turn the page; the label counts as looked at over the height of its
tallest page. In the editor, **Look ▷ Pages ▷ Unfold when looked at** adds the two reactions, a second page if there is
none, a `ROLL` transition if the board has none, and turns click turning off; **Turn the page** is in the effect list of the reactions.

Older objects with `animation.frames` are turned into `pages` with `page-click: false` once when they load, with the same
durations, click commands and transition; the old file is kept in `backups/migrate-<time>/`.

In the editor, **Look ▷ Pages** on a text hologram has **A click turns the page**, **Page bar**, **Icons in the page bar**,
**Turns by itself every** and a link to the **Transition**, and lists the pages: **Add**, **Move up**, **Move down** and **Remove** work as on other lists, and every page opens with a lines field, an **Icon in the page bar**, a **Colour** and the **Lines** editor. The first **Add** on a
hologram that has text keeps that text as page 1 and adds the new page as page 2, so nothing disappears.

## Conditions

A text line that starts with `[if: <condition>]` is only shown to players who pass the condition; for everyone else the line is left out (on boards with one display per row the row stays empty). Conditions are the same as for [reactions](reactions.md#conditions):

```yaml
text:
  - "<gold>Spawn"
  - "[if: perm:asyncdisplay.vip] <aqua>The VIP lounge is upstairs"
  - "[if: %vault_eco_balance% < 1000] <gray>Earn money in the mines"
```

Lines with a condition are resolved per player like placeholders, so they refresh with `render.placeholder-refresh-millis`, and each result is cached for `conditions.cache-millis`.

## Countdowns

An object can carry countdowns. In the editor: **Text** (or a page of **Pages**, or an Actionbar, Title or Bossbar
reaction), **Countdowns**. The page lists the countdowns of the object (*20:04 every day*, *Friday 20:00 every week*),
each with **Copy placeholder**, and **New countdown**. In the form, **How often** switches between **Once** (date like
`2026-12-24` and time), **Every day** (time) and **Every week** (day and time); then **Text when it ends** and, for
repeating ones, **Show it for** (minutes, 1 by default). **Save** does not change the text: the chat shows the
placeholder (like `%countdown_spawn_timer1%`), a click on it copies it, and you paste it into any text, in the text
editor, a name or a reaction. **Remove countdown** deletes it and takes its placeholder out of the text it was opened
from. After a fixed date the end text stays. A placeholder whose countdown no longer exists shows nothing. Hourly,
every few minutes, placeholder targets and other looks are set in the file (keys below) and keep working; their form
only changes the end text.

```yaml
countdowns:
  timer1:
    target: WEEKLY          # DATE, DAILY, WEEKLY, HOURLY, EVERY or PLACEHOLDER
    time: "20:00"           # DAILY and WEEKLY, server time zone
    days: { friday: true, saturday: true }
    format: SHORT           # LONG 2h 14m 5s, SHORT 2h 14m, CLOCK 2:14:05, OWN
    end: "<green>Live now!"
    end-seconds: 60         # repeating targets: show the end text this long, then the next date
```

| Key | Meaning |
|---|---|
| `target` | `DATE` one fixed date, `DAILY` every day at `time`, `WEEKLY` at `time` on the ticked `days`, `HOURLY` every full hour, `EVERY` every `every-minutes` minutes counted from midnight, `PLACEHOLDER` the time a placeholder gives |
| `date` | `DATE` only, `yyyy-MM-dd HH:mm` in the server time zone |
| `placeholder`, `unit` | `PLACEHOLDER` only. `unit` `AUTO` reads large numbers as Unix milliseconds or seconds and small ones as seconds left; `UNIX_SECONDS`, `UNIX_MILLIS`, `SECONDS_LEFT` force one |
| `format`, `own-format`, `zeros` | `OWN` uses `own-format` with `{d}` `{h}` `{m}` `{s}`; a unit that is left out is added to the next smaller one (`{h}:{m}` shows 26:03). `zeros` writes 05 instead of 5 |
| `end` | Text once the time is reached. A `DATE` keeps it, repeating targets show it for `end-seconds` |

Countdowns are resolved per player like placeholders: only for players within `render.placeholder-distance`, once per
`render.placeholder-refresh-millis` (one second by default), and a row is only sent again when its text changed. The
unit letters and the marker for an incomplete countdown are in `messages.yml` under `countdown`.
