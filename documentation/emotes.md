# NPC emotes and rig

![Dance emote](../assets/emote-dance.gif)

A **rig NPC** is a player NPC built from item displays: head, body, arms, legs and separate forearms and shins, so
arms bend at the elbow and legs at the knee. Rigs are what make smooth emotes possible. NPCs without a rig only play
the simple fallback motions.

```yaml
type: NPC
entity: minecraft:player
skin: Notch
rig:
  enabled: true
  idle: breathe
  model: AUTO
```

| Key | Meaning |
|---|---|
| `rig.enabled` | Build the NPC from item displays |
| `rig.idle` | The base loop while nothing else plays (`breathe` by default, `npc.rig.idle`) |
| `rig.model` | `AUTO`, `WIDE` or `SLIM` arms |
| `emote.idle`, `emote.idle-seconds` | An emote played every few seconds, or `NONE` |
| `emote.idle-pool.*` | Calm emotes picked at random, see [Idle pool](#idle-pool) |

## MineSkin key

A rig is cut from the skin, which needs a [MineSkin](https://mineskin.org) API key. The key is read only from its own
file, never from `config.yml`: `npc.rig.mineskin-key-file` (default `mineskin.key` in the plugin folder, a relative path
is resolved there, an absolute path is used as is). Put the key alone into that file and keep it private
(`chmod 600`). An old `npc.rig.mineskin-key` in `config.yml` is moved into that file on the next start or
`/display reload` and removed from `config.yml`; an existing key file is kept and wins.

The first time a skin is used it is uploaded and cut into its parts. Until the upload is done (and when MineSkin is
rate limited or down) the NPC shows as a plain player NPC and turns into the rig when the parts are ready; the parts
are cached in `skins/rig/`. See [FAQ](faq.md#my-npc-does-not-move-its-arms).

## Playing emotes

- By reaction: `{ trigger: NEAR, effect: EMOTE, value: wave }`, or a chain `value: "wave>bow-deep"`.
- By command: `/display emote <npc> <emote> [player]`, also a chain `/display emote guide wave>bow-deep`.
- By idle: `emote.idle: wave` with `emote.idle-seconds: 30`, or the idle pool.
- By click action or template: the built-in templates `wave-near`, `glance-near`, `nod-click` and `greet-chain`.

Rig NPCs play the clips in `rig/emotes.yml`.

| Emote | Ticks | Loops | Without a rig |
|---|---|---|---|
| `breathe` | 80 | yes | nothing |
| `wave` | 44 | | wave |
| `swing` | 10 | | swing |
| `nod` | 24 | | nod |
| `point` | 50 | | swing |
| `clap` | 48 | | swing |
| `cheer` | 48 | | swing |
| `bow` | 50 | | nod |
| `look-around` | 60 | | look-around |
| `sit` | 100 | | sit |
| `sitting` | 40 | yes | sit |
| `hammer` | 38 | | swing |
| `gavel` | 34 | | swing |
| `present` | 56 | | wave |
| `weigh` | 60 | | swing |
| `scout` | 80 | | look-around |
| `shake` | 26 | | shake |
| `sneak` | 30 | | sneak |
| `glance` | 40 | | nothing (turns the head to the player) |
| `jump` | 30 | | sneak |
| `cheer-jump` | 44 | | wave |
| `laugh` | 52 | | nod |
| `think` | 90 | | look-around |
| `facepalm` | 54 | | nod |
| `shrug` | 40 | | shake |
| `kneel` | 110 | | sneak |
| `wave-both` | 46 | | wave |
| `point-at` | 56 | | swing (turns the body to the player) |
| `flex` | 56 | | swing |
| `stretch` | 70 | | swing |
| `yawn` | 64 | | nod |
| `arms-crossed` | 100 | yes | nothing |
| `lean` | 120 | yes | nothing |
| `sweep` | 72 | | swing |
| `sit-down` | 120 | | sit |
| `seated` | 80 | yes | sit |
| `stand-up` | 24 | | nothing |
| `celebrate` | 64 | | wave |
| `bow-deep` | 70 | | nod |
| `dance` | 80 | | sneak |
| `floss` | 20 | yes | swing |
| `dab` | 40 | yes | swing |
| `running-man` | 20 | yes | sneak |
| `griddy` | 60 | yes | sneak |
| `shuffle` | 40 | yes | sneak |

Ticks are server ticks (20 per second). "Without a rig" is the `fallback` of the clip, played by NPCs that have no rig
yet or are farther away than `npc.rig.lod-distance`. `wave` and `swing` need an entity
with arms (`npc.emotes.arm-entities`); `none` plays nothing.

Forearms and shins are own bones (`right-forearm`, `left-forearm`, `right-shin`, `left-shin`), so arms bend at the
elbow and legs at the knee.

In the editor every page that picks an emote has a **Choose emote** button with all emotes by kind and a preview, see
[Emote picker](editor.md#emote-picker).

## Chains, blending, facing

- **Chains:** `/display emote <npc> wave>bow-deep` or a reaction `{ effect: EMOTE, value: "wave>bow" }` (a list works
  too) plays the emotes one after another.
- **Blend:** every switch (emote to emote, emote to idle, idle to idle) blends the poses over `npc.rig.blend-ticks` (6)
  instead of jumping. Poses are sampled `npc.rig.lead-ticks` (2) ahead so the client reaches each keyframe on time.
- **Facing:** a clip with `face: head` (`glance`) turns the head to the player for its length, `face: body`
  (`point-at`) turns the whole body, even without `look.enabled`.
- **Walking** bends the knees by `npc.rig.walk.knee-angle` (20); stride, leg and arm angle are under `npc.rig.walk`.

## Idle pool

Instead of always `breathe`, pick calm emotes by weight. A looping clip (`arms-crossed`, `lean`, `seated`) becomes the
new base loop, a one-shot clip plays once.

```yaml
emote:
  idle-pool:
    gap-seconds: [6, 14]
    emotes:
      - { emote: arms-crossed, weight: 3 }
      - { emote: lean, weight: 2 }
      - "look-around:1"
```

## Writing your own emotes

`rig/emotes.yml` in the plugin folder is copied from the jar the first time. On load the plugin reads the built-in
clips and then your file; **a clip in your file replaces a built-in one with the same name, and new names are added**.
So you can leave the file as it is, keep only your own clips in it, or edit a copy of a built-in clip. A clip name is
lower case; `_` and `-` are the same.

File format:

```yaml
default-ease: EASE_IN_OUT      # easing for keys without their own `ease`
default-fallback: swing        # fallback for clips without one

emotes:
  my-salute:
    length: 40                 # ticks
    loop: false                # true: repeats
    fallback: swing            # without a rig: wave, swing, sit, look-around, nod, sneak, shake or none
    face: head                 # optional: head or body, turns towards the player
    sounds:
      - { at: 8, sound: "minecraft:item.armor.equip_iron", volume: 0.3, pitch: 1.2 }
    bones:
      right-arm:
        - { at: 0, rotate: [ 0, 0, 0 ] }
        - { at: 8, rotate: [ -110, 20, 0 ], ease: EASE_OUT_BACK }
        - { at: 32, rotate: [ -110, 20, 0 ] }
        - { at: 40, rotate: [ 0, 0, 0 ] }
      head:
        - { at: 0, rotate: [ 0, 0, 0 ] }
        - { at: 8, rotate: [ -4, 0, 0 ] }
        - { at: 40, rotate: [ 0, 0, 0 ] }
```

- **Bones:** `root`, `body`, `head`, `right-arm`, `left-arm`, `right-leg`, `left-leg`, `right-forearm`, `left-forearm`,
  `right-shin` and `left-shin`. `body` and the legs hang from `root`; head and arms from `body`; forearms from the arms;
  shins from the legs, so a rotation moves everything below it.
- **Keys:** `at` is the tick. `rotate: [x, y, z]` is in degrees; an arm with `[-90, 0, 0]` points forward, with
  `[0, 0, -150]` it points up and to the side. Keys are interpolated with the key's `ease`
  (`LINEAR`, `EASE_IN`, `EASE_OUT`, `EASE_IN_OUT`, `EASE_IN_CUBIC`, `EASE_OUT_CUBIC`, `EASE_IN_OUT_CUBIC`,
  `EASE_OUT_BACK`, `EASE_OUT_ELASTIC`, `EASE_OUT_BOUNCE`) or `default-ease`.
- **Moving the whole body:** the `root` bone takes `move: [x, y, z]` keys instead of `rotate`, in pixels (16 pixels =
  1 block). `move: [0, -10, 0]` lowers the NPC by 10 pixels, which is how `sit` works; `jump` raises it.
- **Sounds:** `sounds` lists `{ at, sound, volume, pitch }` entries; `at` is a tick inside the clip and loops repeat
  them. Players only hear them while `sounds.emotes` is `true`, see [Sounds](sounds.md).
- **Length:** `length` is the clip length in ticks (at least 1). Looping clips repeat after it.
- Keep the first and last key at the pose of the idle loop so the clip blends in and out cleanly (usually all zeros).

After editing, run `/display reload` (restart the server if the new clip is not found). Use the clip like any other: `/display emote <npc> my-salute`.
Use the clip name in `emote.idle`, in reactions, in chains and in the idle pool. Invalid keys are ignored.

## Without a rig

Every clip has a `fallback`: `wave`, `swing`, `sit`, `look-around`, `nod` (head nods), `sneak` (crouches) or `shake`
(shakes the head). Timing per fallback is under `npc.emotes.<name>` in `config.yml`. Equipment of a rig NPC (hands,
helmet, chestplate) is placed with `npc.rig.equipment`, see [Config](config.md#npc).
