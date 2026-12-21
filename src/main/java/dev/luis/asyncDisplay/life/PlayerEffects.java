package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.render.Perf;
import dev.luis.asyncDisplay.interact.Actions;
import dev.luis.asyncDisplay.interact.ClickAction;
import dev.luis.asyncDisplay.interact.ClickCommand;
import dev.luis.asyncDisplay.sound.SoundCue;
import dev.luis.asyncDisplay.sound.Sounds;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.advancements.Advancement;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementDisplay;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementHolder;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementProgress;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementType;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAdvancements;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class PlayerEffects implements Effects {

    private static final String NAMESPACE = "minecraft:";
    private static final String HUD = "life.hud.";
    private static final String DONE = "done";

    private record BarKey(UUID player, String object) {
    }

    private final Map<BarKey, BossBar> bars = new ConcurrentHashMap<>();
    private final AtomicLong popups = new AtomicLong();
    private volatile boolean closed;

    private final Plugin plugin;
    private final Actions actions;

    public PlayerEffects(Plugin plugin, Actions actions) {
        this.plugin = plugin;
        this.actions = actions;
    }

    @Override
    public void play(Player player, Reaction reaction, Target target) {
        if (reaction.value().isBlank() && reaction.subtitle().isBlank() || target == null) return;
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
            case TITLE -> title(player, reaction);
            case POPUP -> popup(player, reaction);
            case POP, GLOW, TEXT, BOB, SPIN, EMOTE, ANIMATION, PULSE, SWAY, FLOAT, SHAKE, BOUNCE, ACTIONBAR,
                 BOSSBAR -> {
            }
        }
    }

    @Override
    public void actionbar(Player player, Reaction reaction) {
        if (reaction != null && reaction.value().isBlank()) return;
        player.getScheduler().run(plugin, task -> player.sendActionBar(reaction == null ? Component.empty()
                : text(player, reaction.value())), null);
    }

    @Override
    public void bossbar(Player player, String key, Reaction reaction) {
        BarKey id = new BarKey(player.getUniqueId(), key);
        if (reaction == null) {
            BossBar gone = bars.remove(id);
            if (gone != null) player.getScheduler().run(plugin, task -> player.hideBossBar(gone), null);
            return;
        }
        BossBar.Color color = barColor(reaction.color(), plugin.getConfig().getString(HUD + "bossbar-color", "white"));
        player.getScheduler().run(plugin, task -> {
            if (closed) return;
            Component name = text(player, reaction.value());
            BossBar bar = bars.computeIfAbsent(id, ignored -> BossBar.bossBar(name, 1.0F, color, BossBar.Overlay.PROGRESS));
            bar.name(name);
            bar.color(color);
            player.showBossBar(bar);
            if (closed) player.hideBossBar(bar);
        }, null);
    }

    public void shutdown() {
        closed = true;
        bars.forEach((id, bar) -> {
            Player player = plugin.getServer().getPlayer(id.player());
            if (player != null) player.hideBossBar(bar);
        });
        bars.clear();
    }

    static BossBar.Color barColor(String raw, String fallback) {
        BossBar.Color color = raw == null ? null : BossBar.Color.NAMES.value(raw.trim().toLowerCase(Locale.ROOT));
        if (color != null) return color;
        BossBar.Color standard = fallback == null ? null : BossBar.Color.NAMES.value(fallback.trim().toLowerCase(Locale.ROOT));
        return standard == null ? BossBar.Color.WHITE : standard;
    }

    private void title(Player player, Reaction reaction) {
        ConfigurationSection config = plugin.getConfig();
        player.showTitle(Title.title(text(player, reaction.value()), text(player, reaction.subtitle()),
                Title.Times.times(Duration.ofMillis(Math.max(0L, config.getLong(HUD + "title.fade-in-millis", 250L))),
                        Duration.ofMillis(Math.max(0L, config.getLong(HUD + "title.stay-millis", 2500L))),
                        Duration.ofMillis(Math.max(0L, config.getLong(HUD + "title.fade-out-millis", 500L))))));
    }

    private void popup(Player player, Reaction reaction) {
        ConfigurationSection config = plugin.getConfig();
        Material icon = Material.matchMaterial(config.getString(HUD + "popup.icon", "bell"));
        ResourceLocation id = new ResourceLocation(config.getString(HUD + "popup.namespace", "asyncdisplay"),
                config.getString(HUD + "popup.id-prefix", "popup_") + popups.incrementAndGet());
        AdvancementDisplay display = new AdvancementDisplay(text(player, reaction.value()), text(player, reaction.subtitle()),
                SpigotConversionUtil.fromBukkitItemStack(new org.bukkit.inventory.ItemStack(
                        icon == null || !icon.isItem() ? Material.BELL : icon)),
                frame(config.getString(HUD + "popup.frame", "")),
                ResourceLocation.minecraft(config.getString(HUD + "popup.background",
                        "textures/gui/advancements/backgrounds/stone.png")), true, true, 0.0F, 0.0F);
        Advancement advancement = new Advancement(null, display, List.of(DONE), List.of(List.of(DONE)), false);
        AdvancementProgress progress = new AdvancementProgress(
                Map.of(DONE, new AdvancementProgress.CriterionProgress(System.currentTimeMillis())));
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, new WrapperPlayServerUpdateAdvancements(false,
                List.of(new AdvancementHolder(id, advancement)), Set.of(), Map.of(id, progress), true));
        player.getScheduler().runDelayed(plugin, task -> PacketEvents.getAPI().getPlayerManager().sendPacket(player,
                new WrapperPlayServerUpdateAdvancements(false, List.of(), Set.of(id), Map.of(), false)), null,
                Math.max(1L, config.getLong(HUD + "popup.remove-ticks", 40L)));
    }

    private static AdvancementType frame(String raw) {
        for (AdvancementType type : AdvancementType.values()) {
            if (type.name().equalsIgnoreCase(raw.trim())) return type;
        }
        return AdvancementType.TASK;
    }

    private static Component text(Player player, String raw) {
        return raw == null || raw.isEmpty() ? Component.empty() : TextFormat.parse(Placeholders.apply(player, raw));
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
