package dev.luis.asyncDisplay.sound;

import dev.luis.asyncDisplay.render.Perf;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

public final class Sounds {

    public enum Effect {
        TYPEWRITER,
        COUNTER,
        SCRAMBLE,
        BLINK
    }

    public record EffectSound(SoundCue cue, int every) {
    }

    private static volatile Sounds current = new Sounds(null);

    private final Plugin plugin;
    private Predicate<Player> audible = player -> true;
    private final SoundGate gate = new SoundGate(60L, 8);
    private final SoundGate reactionGate = new SoundGate(0L, 8);
    private boolean enabled = true;
    private boolean emotes = true;
    private boolean transitionsOn = true;
    private boolean effectsOn = true;
    private SoundCategory category = SoundCategory.NEUTRAL;
    private float master = 1.0F;
    private double radius = 16.0D;
    private final Map<String, SoundCue> transitions = new HashMap<>();
    private final Map<Effect, EffectSound> effects = new EnumMap<>(Effect.class);

    public Sounds(Plugin plugin) {
        this.plugin = plugin;
    }

    public static Sounds get() {
        return current;
    }

    public static Sounds install(Plugin plugin, FileConfiguration file, Predicate<Player> audible) {
        Sounds sounds = new Sounds(plugin);
        sounds.audible = audible;
        sounds.read(file.getConfigurationSection("sounds"));
        current = sounds;
        return sounds;
    }

    public static void direct(Plugin plugin, Player player, String raw, Location at) {
        SoundCue cue = SoundCue.parse(raw);
        if (cue == null) return;
        Location where = at.clone();
        player.getScheduler().run(plugin, task -> {
            if (player.isOnline()) player.playSound(where, cue.key(), cue.volume(), cue.pitch());
        }, null);
    }

    public static Sounds testing(ConfigurationSection section) {
        Sounds sounds = new Sounds(null);
        sounds.read(section);
        return sounds;
    }

    void read(ConfigurationSection section) {
        if (section == null) return;
        enabled = section.getBoolean("enabled", true);
        emotes = section.getBoolean("emotes", true);
        master = (float) Math.max(0.0D, Math.min(4.0D, section.getDouble("master-volume", 1.0D)));
        radius = Math.max(1.0D, section.getDouble("radius", 16.0D));
        gate.limits(section.getLong("min-gap-millis", 60L), section.getInt("max-per-second", 8));
        reactionGate.limits(section.getLong("reactions.min-gap-millis", 0L),
                section.getInt("reactions.max-per-second", 8));
        try {
            category = SoundCategory.valueOf(section.getString("category", "NEUTRAL").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            category = SoundCategory.NEUTRAL;
        }
        transitionsOn = section.getBoolean("transitions.enabled", true);
        ConfigurationSection types = section.getConfigurationSection("transitions.types");
        if (types != null) {
            for (String type : types.getKeys(false)) {
                SoundCue cue = SoundCue.parse(types.getString(type));
                if (cue != null) transitions.put(type.toUpperCase(Locale.ROOT), cue);
            }
        }
        effectsOn = section.getBoolean("text-effects.enabled", true);
        for (Effect effect : Effect.values()) {
            String path = "text-effects." + effect.name().toLowerCase(Locale.ROOT);
            SoundCue cue = SoundCue.parse(section.getString(path + ".sound", ""));
            if (cue != null) effects.put(effect, new EffectSound(cue, Math.max(1, section.getInt(path + ".every", 1))));
        }
    }

    public boolean enabled() {
        return enabled;
    }

    public SoundGate gate() {
        return gate;
    }

    public SoundGate reactionGate() {
        return reactionGate;
    }

    public boolean emotes() {
        return enabled && emotes;
    }

    public double radius() {
        return radius;
    }

    public SoundCue transition(String type, String override) {
        if (!enabled || !transitionsOn) return null;
        if (override != null && !override.isBlank()) return SoundCue.parse(override);
        return type == null ? null : transitions.get(type.toUpperCase(Locale.ROOT));
    }

    public EffectSound effect(Effect effect, String override) {
        if (!enabled || !effectsOn) return null;
        EffectSound base = effects.get(effect);
        if (override == null || override.isBlank()) return base;
        SoundCue cue = SoundCue.parse(override);
        return cue == null ? null : new EffectSound(cue, base == null ? 1 : base.every());
    }

    public boolean near(Location ear, Location at) {
        return ear != null && at != null && ear.getWorld() == at.getWorld() && ear.distanceSquared(at) <= radius * radius;
    }

    public void play(Player player, Location at, SoundCue cue) {
        play(player, at, cue, gate);
    }

    public void react(Player player, Location at, SoundCue cue) {
        play(player, at, cue, reactionGate);
    }

    private void play(Player player, Location at, SoundCue cue, SoundGate budget) {
        if (!enabled || cue == null || player == null || at == null || plugin == null || !audible.test(player)) return;
        UUID uuid = player.getUniqueId();
        if (!budget.allow(uuid, System.currentTimeMillis())) return;
        float volume = cue.volume() * master;
        if (volume <= 0.0F) return;
        player.getScheduler().run(plugin,
                Perf.main(task -> player.playSound(at, cue.key(), category, volume, cue.pitch())), null);
    }

    public void playNear(Player player, Location ear, Location at, SoundCue cue) {
        if (near(ear, at)) play(player, at, cue);
    }

    public void forget(UUID player) {
        gate.forget(player);
        reactionGate.forget(player);
    }
}
