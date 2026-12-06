package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.render.Perf;
import dev.luis.asyncDisplay.interact.Actions;
import dev.luis.asyncDisplay.interact.ClickAction;
import dev.luis.asyncDisplay.interact.ClickCommand;
import dev.luis.asyncDisplay.sound.SoundCue;
import dev.luis.asyncDisplay.sound.Sounds;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;

import java.util.Locale;

public final class PlayerEffects implements Effects {

    private static final String NAMESPACE = "minecraft:";

    private final Plugin plugin;
    private final Actions actions;

    public PlayerEffects(Plugin plugin, Actions actions) {
        this.plugin = plugin;
        this.actions = actions;
    }

    @Override
    public void play(Player player, Reaction reaction, Target target) {
        if (reaction.value().isBlank() || target == null) return;
        player.getScheduler().run(plugin, Perf.main(task -> run(player, reaction, target)), null);
    }

    private void run(Player player, Reaction reaction, Target target) {
        BoundingBox box = target.box();
        Location center = new Location(target.world(), box.getCenterX(), box.getCenterY(), box.getCenterZ());
        switch (reaction.effect()) {
            case SOUND -> sound(player, center, reaction.value());
            case PARTICLE -> particle(player, center, box, reaction);
            case COMMAND -> actions.run(player, new ClickCommand(ClickAction.COMMAND, reaction.value()));
            case CONSOLE -> actions.run(player, new ClickCommand(ClickAction.CONSOLE, reaction.value()));
            case MESSAGE -> actions.run(player, new ClickCommand(ClickAction.MESSAGE, reaction.value()));
            case DIALOG -> actions.run(player, new ClickCommand(ClickAction.DIALOG, reaction.value()));
            case SERVER -> actions.run(player, new ClickCommand(ClickAction.SERVER, reaction.value()));
            case TELEPORT -> actions.run(player, new ClickCommand(ClickAction.TELEPORT, reaction.value()));
            case GIVE -> actions.run(player, new ClickCommand(ClickAction.GIVE, reaction.value()));
            case POP, GLOW, TEXT, BOB, SPIN, EMOTE, ANIMATION, PULSE, SWAY, FLOAT, SHAKE, BOUNCE -> {
            }
        }
    }

    private static void sound(Player player, Location at, String value) {
        Sounds.get().react(player, at, SoundCue.parse(value));
    }

    private static void particle(Player player, Location center, BoundingBox box, Reaction reaction) {
        String name = reaction.value().trim().toLowerCase(Locale.ROOT);
        if (name.startsWith(NAMESPACE)) name = name.substring(NAMESPACE.length());
        Particle particle;
        try {
            particle = Particle.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return;
        }
        Object data = null;
        if (particle.getDataType() == Particle.DustOptions.class) {
            TextColor color = GlowColors.exact(reaction.color());
            data = new Particle.DustOptions(Color.fromRGB(color == null ? NamedTextColor.WHITE.value() : color.value()),
                    1.0F);
        } else if (particle.getDataType() != Void.class) {
            return;
        }
        player.spawnParticle(particle, center, reaction.count(), box.getWidthX() / 2.0D, box.getHeight() / 2.0D,
                box.getWidthZ() / 2.0D, 0.0D, data);
    }
}
