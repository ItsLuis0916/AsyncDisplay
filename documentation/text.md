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
  reactions (hologram rows are not clickable, use [pages](animations.md#clickable-pages) for that).
- Text that contains no `<...>` tag is read as legacy text with `&` codes and `&#RRGGBB`.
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

## Rows that do not fit

`style.line-width` wraps a row at that many pixels. `style.alignment` is `CENTER`, `LEFT` or `RIGHT`. A row that is only
spaces is sent empty and without background on Bedrock.

## Pages

A text hologram can have `pages:` instead of one text. Page 1 is what everyone sees first. The pages turn on click, by
themselves, or both:

| Key | Default | Meaning |
|---|---|---|
| `page-click` | `true` | A click on the hologram (left or right, within `life.click.range`) turns to the next page for that player only. No transition |
| `page-every-seconds` | `0` | Turns the pages by itself (0 = never). With `page-click: false` all players see the same page and the transition under `animation.transition` plays (FLIP, SLIDE and the others, see [Animations](animations.md#transitions)) |
| `seconds` (on one page) | - | This page stays longer or shorter than `page-every-seconds` |
| `click-command` (on one page) | - | Command a click runs while this page shows (only with `page-click: false`) |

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

Older objects with `animation.frames` are turned into `pages` with `page-click: false` once when they load, with the same
durations, click commands and transition; the old file is kept in `backups/migrate-<time>/`.

In the editor, **Look ▷ Pages** on a text hologram has **A click turns the page**, **Turns by itself every** and a link to
the **Transition**, and lists the pages: **Add**, **Move up**, **Move down** and **Remove** work as on other lists, and every page opens with a lines field and the **Lines** editor. The first **Add** on a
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

A text hologram can carry countdowns. In the editor: **Text** (or a page of **Pages**), **Insert countdown**. Fill in
only **Until when** and the text after it, and pick the line:

- `2026-12-24 18:00` counts down to that date,
- `18:00` to the next 18:00 every day,
- `friday 18:00` (or `fri`, `sa`, several days like `fri, sat 20:00`) to that time every week.

The countdown lands right in that line (or a new line at the end) as a token like `%countdown_spawn_timer1%` (object
name, then the countdown's key); the same token works in any other text. **Show the text after it for** (minutes, 1 by default) is how long a repeating countdown shows the end text
before it counts to the next time; after a fixed date the end text stays. A countdown token whose countdown no longer
exists shows nothing. To change or remove a countdown, open **Insert countdown** on the same text again: the countdowns
already in it are listed on top (*Change: friday 20:00*). There you change **Until when** and the text after it, or
**Remove countdown** takes it out of the text and deletes its settings. Hourly, every few minutes, placeholder targets and other looks are set in the
file (keys below); existing countdowns keep working as they are.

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
