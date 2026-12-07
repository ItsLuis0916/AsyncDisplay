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

A text hologram can have `pages:` instead of one text. Page 1 is what everyone sees; a click on the hologram (left or right, within `life.click.range`) turns to the next page for that player only, and after the last page it starts again. `page-every-seconds` turns the pages by itself as well (0 = only on click). `{page}` and `{pages}` show the numbers. A text effect (`animation.text-effect` or `<fx:...>` at the start of a row) plays again each time a player turns to a page.

```yaml
pages:
  - [ "<gold>Rules", "<white>Be nice", "<gray>Page {page}/{pages}" ]
  - [ "<gold>Rules", "<white>No griefing", "<gray>Page {page}/{pages}" ]
page-every-seconds: 0
```

In the editor, **Pages** on a text hologram lists the pages: **Add**, **Move up**, **Move down** and **Remove** work as on other lists, and every page opens with a lines field and the **Lines** editor. The first **Add** on a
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
