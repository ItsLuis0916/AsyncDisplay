# Sounds

Every animation plays a quiet vanilla sound, only for players within `sounds.radius` (16) and never more than
`sounds.max-per-second` (8) per player with `sounds.min-gap-millis` (60) between two sounds, so a wall of boards cannot
spam. Reaction sounds (`effect: SOUND`) have their own budget, `sounds.reactions.max-per-second` (8) and
`sounds.reactions.min-gap-millis` (0), so typing text or emotes nearby never swallow a click or look sound. Fake players
get none. Sound values are `"<key> [volume] [pitch]"`; `none` switches one off.

```yaml
sounds:
  enabled: true        # false mutes everything
  category: NEUTRAL    # the sound category the client uses
  master-volume: 1.0
  radius: 16
```

## Where sounds come from

- **NPC emotes:** `sounds:` per clip in `rig/emotes.yml`, `- { at: 10, sound: "minecraft:block.anvil.use", volume: 0.15, pitch: 1.5 }`
  (tick inside the clip, loops repeat). `sounds.emotes: false` mutes all of them. See [NPC emotes and rig](emotes.md).
- **Transitions:** `sounds.transitions.types.<TYPE>` is the default per type (FLIP page turn, SLIDE toast, ZOOM spyglass,
  PUSH piston, ...), `animation.transition.sound` overrides or mutes it per object. `sounds.transitions.enabled: false`
  turns them all off.
- **Text effects:** `sounds.text-effects.<effect>.sound` and `.every` (TYPEWRITER every 2nd letter, COUNTER every 2nd step,
  SCRAMBLE once, BLINK off by default), `animation.text-effect.sound` per object.
- **Frame change:** `animation.sound`, see [Animations](animations.md#sound).
- **Reactions:** effect `SOUND`; the templates `pop-look`, `glow-look`, `pulse-look`, `shake-click`, `bounce-click` and
  `click-sound` bring one. See [Reactions](reactions.md).

```yaml
reactions:
  - { trigger: LOOK, effect: SOUND, value: "minecraft:block.note_block.bell 0.8 1.4", cooldown-millis: 1500 }
  - { trigger: CLICK, effect: SOUND, value: "minecraft:entity.experience_orb.pickup 0.8 1.2", cooldown-millis: 3000 }
```

In the editor, **Play** next to a sound field plays the sound for you before you save, see [Sound preview](editor.md#sound-preview). **Choose sound** picks one from a list by kind instead of typing it, see [Choose sound](editor.md#choose-sound).

All defaults are listed in the [Config reference](config.md#sounds).
