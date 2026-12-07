# FAQ and troubleshooting

## My NPC does not move its arms

Smooth emotes need a rig, and a rig needs a MineSkin API key.

1. Create a key at [mineskin.org](https://mineskin.org) and put it **alone** into `plugins/AsyncDisplay/mineskin.key`
   (`npc.rig.mineskin-key-file`). The key is never read from `config.yml`.
2. Run `/display reload`.
3. Set `rig.enabled: true` on the NPC (`/display set <npc> rig.enabled true`).

The rig is **not there at once**. The first time a skin is used it is uploaded to MineSkin and cut into parts; until
that is done the NPC is a plain player NPC and then switches to the rig by itself. Uploads are spaced
`npc.rig.min-delay-millis` (1000) apart and the parts are cached in `skins/rig/`, so a skin is only uploaded once. If
MineSkin is rate limited or unreachable you get `Rig skin upload failed ...` in game and the NPC stays a plain NPC; it
retries after `npc.rig.limited-delay-millis` (60 s) or `npc.rig.retry-minutes` (10). Setting many new skins at once
runs into the rate limit, so set them one after another.

Beyond `npc.rig.lod-distance` (16 blocks) every rig NPC is a plain player entity on purpose, see
[Performance](performance.md#level-of-detail).

## The skin of an NPC does not show

- `skin` is a **player name** (`Notch`), `viewer` (everyone sees their own skin) or `none`.
- The name must exist. Names are looked up through Mojang; `npc.skin.cache-hours` (24) caches the result and
  `npc.skin.retry-minutes` (10) is the wait after a failed lookup. Look for `Mojang is rate limiting` in game.
- A skin that was changed recently can take up to `npc.skin.cache-hours` to update.

## Clicking from far away does nothing

`LEFT_CLICK`, `RIGHT_CLICK` and `CLICK` reactions work from `range` blocks (`life.click.range`, default 12) with a
clear line of sight. A solid block in between stops the click. The client only reports a right click in the air while an
item is in the hand; with an empty hand `life.click.client-reach` (6.0) lifts the interaction range, but only while the
player looks at a clickable object or is turning to one (`life.click.client-reach-cone`, 30 degrees). Set the reaction's own `range` high enough, and remember `range: 6` on a reaction
means 6 blocks, not the object's distance. See [Clicks from a distance](reactions.md#clicks-from-a-distance).

## A command in a reaction does nothing

- Write the command **without** the slash: `value: shop`, not `/shop`.
- `COMMAND` runs as the player, so the player needs the permission. `CONSOLE` runs as the console.
- `COMMAND` and `CONSOLE` have at least `life.command-cooldown-millis` (1000) of cooldown.

## An object is invisible

- The viewer must be within `style.view-distance` and the chunk must be loaded for them (see
  [View distance](performance.md#view-distance)).
- A player who has more than `render.entity-budget` (120) objects in range gets the least visible ones left out
  ([Entity budget](performance.md#entity-budget)).
- `bedrock.visible: false` hides it from Bedrock players. Hostile NPC entity types are invisible while the world is on
  Peaceful (`npc.hidden-in-peaceful`).
- A hologram whose billboard is `FIXED` is a flat sign: stand in front of it, or set `style.double-sided: true`.
- A broken file is reported on load and left untouched: check the console after `/display reload`.
- Objects are per world: check `position.world`.

## `/display` says I have no permission

Give `asyncdisplay.admin`, see [Permissions](permissions.md). Operators have it by default.

## A button or setting from the changelog is missing in the dialog

A list you changed in `gui/hologram.yml` (for example the `fields` of a page) stays yours as a whole, so new buttons of
that page do not reach it. Compare it with `.shipped/gui/hologram.yml`, or delete the list and run `/display reload` to
get the current one. Lists and texts you never changed follow the update by themselves, see [Updates](files.md#updates).

## `/npc` or `/hologram` opens another plugin

FancyNpcs and FancyHolograms keep a label they registered first. Use `/asyncdisplay:npc` and `/asyncdisplay:hologram`, or
remove the old plugins after the [import](importing.md#fancynpcs-fancyholograms-asyncholoanim). `commands.npc` and
`commands.hologram` switch the shortcuts off.

## Everything shows twice after the import

Remove the old plugins (FancyNpcs, FancyHolograms, AsyncHoloAnim) after `/display import fancy`.

## A colour does not work in YAML

A value that starts with `#` must be quoted, otherwise YAML reads it as a comment: `color: "#00BFFC"`,
`style.background: "#80000000"`. Inside text rows `<#00BFFC>` is fine. Use quotes around whole rows that contain `: `.

## `/display set` refuses my value

Values are checked against `schema.yml` and `limits` in `config.yml`. A number in a key is a list position and a gap is
rejected: use the next free position. Leaving out the value removes the key.

## Text effects do not run on a row

Effects work on rows without placeholders, play only within `text-effects.animate-distance` (32 blocks) and start again
with every frame. A row outside the view cone (75 degrees) is held back until the player turns.

## Placeholders show `%name%`

PlaceholderAPI must be installed and the expansion loaded. Only `%player%` works without it. See
[Text and MiniMessage](text.md#placeholders).

## I lost my inventory in editor mode

You did not: it is written to `editor/<uuid>.yml` before it is cleared and restored when you leave the mode, log out, die
or the plugin stops, and after a crash on your next join. The file is deleted only after the restore.

## Performance

`/display debug` and `/display debug perf 30` show where time goes, see [Performance](performance.md#measuring).
