# Menus in the world

A menu is a panel of buttons that stands in the world. Players look at a button to highlight it and click it to run
an action or to open another page. Every player has their own page: one player can browse the shop while the next one
still sees the start page. Pages turn with a short fold (the panel squashes to a line and opens again with the new
page), never with a fade.

```
/display create shopmenu menu
```

creates a small starter menu in front of you with two pages. `/display edit shopmenu` opens its dialog.

## How players use it

- **Look** at a button: it grows, glows and its text turns into the hover colour. A soft sound plays.
- **Click** it with either mouse button, also with an empty hand: the button runs its action.
- **Back**: every page after the first gets a Back button at the bottom. It goes one page back, like the back button of
  a browser. Up to 16 pages are remembered per player.
- A menu with **Opens when a player is within** set only unfolds for players that come that close, and folds away when
  they walk off. The next time it starts on the first page again.

## Buttons

A button shows one of three things:

| Shows | Looks like | Keys |
|---|---|---|
| `TEXT` | A text plate with a background | `label` |
| `ITEM` | An item like in the inventory, with its label below | `item`, `label` |
| `BLOCK` | A small turned block, with its label below | `block`, `label` |

What a click does (`action`, with `value`):

| Action | In the dialog | `value` |
|---|---|---|
| `NONE` | Nothing | - |
| `PAGE` | Open a page | Name of the page |
| `BACK` | Go back a page | - |
| `COMMAND` | Player command | Command without the slash, `%player%` works |
| `CONSOLE` | Console command | Command, runs with console rights |
| `MESSAGE` | Chat message | MiniMessage text |
| `SOUND` | Sound | `sound [volume] [pitch]` |
| `SERVER` | Send to server | Server name behind the proxy |
| `TELEPORT` | Teleport | `world x y z [yaw pitch]` |
| `GIVE` | Give item | `item [amount] [name] \| lore \| lore` |
| `DIALOG` | Dialog window | Dialog id, as for the `DIALOG` reaction |

The actions work exactly like the [reaction effects](reactions.md#effects).

More keys of a button:

| Key | Meaning |
|---|---|
| `if` | Only players who pass this condition see the button, for example `perm:shop.vip` or `%vault_eco_balance% >= 100`. The other buttons close the gap. Same conditions as for [reactions](reactions.md#conditions) |
| `hover-label` | Text while the button is looked at. Empty: the same text in the hover colour |
| `also` | More actions in one click, one line each, written as `type: value` (`sound: entity.player.levelup 1 1.5`, `console: give %player% bread`) |

## A menu file

```yaml
type: MENU
position: { world: world, x: 10.5, y: -58.0, z: 4.5, yaw: 180.0, pitch: 0.0 }
style:
  billboard: FIXED
  scale: 1.0
  view-distance: 48
menu:
  layout: GRID
  columns: 3
  start: main
  show-within: 6
  pages:
    main:
      title: "<#FFDF25><b>☰ MENU"
      buttons:
        - { kind: ITEM, item: compass, label: "<white>Spawn", action: COMMAND, value: spawn }
        - { kind: BLOCK, block: chest, label: "<white>Shop ▶", action: PAGE, value: shop }
        - { kind: TEXT, label: "<white>Rules", action: MESSAGE, value: "<gray>Be nice to everyone." }
        - { kind: ITEM, item: nether_star, label: "<aqua>VIP", action: PAGE, value: vip, if: "perm:shop.vip" }
    shop:
      title: "<#99FC00><b>© SHOP"
      buttons:
        - { kind: ITEM, item: diamond, label: "<aqua>Gems", action: CONSOLE, value: "give %player% diamond 1" }
        - kind: ITEM
          item: golden_apple
          label: "<gold>Food"
          action: GIVE
          value: "golden_apple 2"
          also: [ "sound: entity.player.levelup 0.6 1.4" ]
    vip:
      title: "<aqua><b>★ VIP"
      buttons:
        - { kind: TEXT, label: "<white>VIP lounge", action: TELEPORT, value: "world 0 70 0" }
```

Page names use `a-z`, `0-9`, `_` and `-`. `start` is the page everyone sees first (missing or unknown: the first page
in the file).

## Layout and look

| Key (under `menu`) | Default | Meaning |
|---|---|---|
| `layout` | `GRID` | `GRID`: icons in rows with the label below. `LIST`: one row per button, icon on the left |
| `columns` | `3` | Buttons per row in a grid (1 to 9). A last row with fewer buttons is centred |
| `spacing`, `row-spacing` | `0.7` | Width and height of a grid cell in blocks |
| `list-width`, `list-row-height` | `1.8`, `0.32` | Width and row height of a list |
| `icon-size` | `0.42` | Item size in blocks (blocks are drawn a bit smaller so they look the same size) |
| `label-size`, `text-size`, `title-size` | `0.55`, `0.8`, `1.0` | Text size of labels, text buttons and the title |
| `button-background` | `#40000000` | Background of text buttons (`transparent`, `default`, `#RRGGBB` or `#AARRGGBB`) |
| `show-within` | `0` | Unfold only for players this many blocks away, `0` = always within `style.view-distance` |
| `reach` | `8` | How far away a button can be looked at and clicked |
| `switch-millis` | `300` | Time of the fold when a page turns or the menu opens and closes. `0` = instant |
| `click-cooldown-millis` | `300` | Time between two clicks of one player |
| `hover.scale` | `1.15` | Size of a looked at button |
| `hover.glow` | `#FFDF25` | Glow colour of a looked at icon and background colour of a looked at text button. `none` = off |
| `hover.color` | `#FFDF25` | Text colour of a looked at button. `none` = off |
| `hover.millis` | `120` | Time of the hover change |
| `back.auto`, `back.text` | `true`, `<gray>◀ Back` | Back button on every page after the first, and its text |
| `sounds.hover`, `sounds.click`, `sounds.page` | see config | `sound volume pitch` for looking at a button, a click and a page turn. `none` = silent; an invalid sound key plays nothing |

The two hover colours take a colour name or `#RRGGBB`, `none`, `off` or nothing; `hover.color` also a colour tag like
`<gold>`. Other words are refused.

Every key that is missing in the menu file comes from the `menus` section of `config.yml`, so the server can set its
own default look for all menus. `style.scale` grows the whole menu, `style.billboard` is `FIXED` (faces one way, turns
with the Rotate tool), `VERTICAL` (turns sideways to every player) or `CENTER`. `style.background` is the background of
the title.

A button lights up where the player sees it, also when they look at the menu from the side.

## In front of an NPC

A menu can stand in front of an NPC or model and walk with it. On the menu page click **In front of an NPC**:

1. Stand on the side where players come from.
2. Pick the NPC (nearest first), set **Distance in front** and **Height above the feet**, then **Save**.

The menu moves to that side of the NPC and turns to face you. With **Style ▷ Opens when a player is
within** at 5, the menu unfolds in front of the shop NPC as soon as a player walks up and folds away when they leave.
**Advanced: exact offset** changes the offset in centimetres. In the file this is the normal `attach` section:

```yaml
attach:
  to: npc_shop
  offset: { x: 0.0, y: 1.2, z: 1.3 }
```

## In the editor

`/display edit <menu>` opens the menu page:

- **Pages and buttons**: the first page, and the list of pages. **Add** makes a new page with one button, a page opens
  with its title and the list of its buttons. **Add**, **Move up**, **Move down** and **Remove** work on buttons as on
  every other list, the order is left to right, then the next row.
- A **button** page: pick what it shows and what a click does, **Save**, then the fields for that choice appear
  (text, item or block, the page to open, the command and so on). **More** has the condition, the hover text and the
  extra actions.
- **Layout**, **Sizes**, **Hover**, **Style**, **Colours and Back button** and **Sounds** hold the keys from the table
  above, as sliders and choices.

Every change is one undo step (`/display undo`) and goes into the version history like on other objects.

## Good to know

- Only the player who clicks sees the page change; everybody else keeps their own page.
- The page of a player starts again on the first page when the menu was closed for them (walked away, changed world).
- If a page is removed while players look at it, they land on the first page.
- Placeholders in titles and labels are resolved per player and refreshed every `render.placeholder-refresh-millis`.
- Menus have no [reactions](reactions.md); their buttons are the interaction.
- Old clickable hologram pages (`animation.interactive`) become a menu like this when they load, see
  [Animations](animations.md#clickable-pages-old-format).
- An invisible click box covers the menu, so clicks work with an empty hand too. It is as wide as the widest page,
  up to `interact.max-hitbox-width`.
- Bedrock is not confirmed yet. Older Geyser versions do not draw the menu at all, newer ones draw text displays. Give
  Bedrock players another way in, for example an NPC with a command.
