package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;
import org.bukkit.World;
import org.bukkit.Material;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class Actions {

    private static final String PLAYER_TOKEN = "%player%";

    private final Plugin plugin;
    private final Supplier<Settings> settings;

    public Actions(Plugin plugin, Supplier<Settings> settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    public void run(Player player, ClickCommand command) {
        String value = command.value() == null ? "" : command.value().replace(PLAYER_TOKEN, player.getName());
        switch (command.action()) {
            case COMMAND -> player.getScheduler().run(plugin, task -> player.performCommand(unslashed(value)), null);
            case CONSOLE -> Bukkit.getGlobalRegionScheduler().run(plugin,
                    task -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), unslashed(value)));
            case MESSAGE -> player.sendMessage(TextFormat.parse(Placeholders.apply(player, value)));
            case SOUND -> sound(player, value);
            case DIALOG -> dialog(player, value);
            case SERVER -> player.getScheduler().run(plugin, task -> server(player, value.trim()), null);
            case TELEPORT -> teleport(player, value);
            case GIVE -> player.getScheduler().run(plugin, task -> give(player, value), null);
            case PAGE_NEXT, PAGE_PREV, PAGE -> {
            }
        }
    }

    static String unslashed(String command) {
        String trimmed = command.trim();
        int start = 0;
        while (start < trimmed.length() && trimmed.charAt(start) == '/') start++;
        return trimmed.substring(start);
    }

    private void server(Player player, String server) {
        if (server.isEmpty()) return;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF(settings.get().file().getString("actions.proxy-connect", "Connect"));
            out.writeUTF(server);
        } catch (IOException exception) {
            return;
        }
        player.sendPluginMessage(plugin, proxyChannel(settings.get()), bytes.toByteArray());
    }

    public static String proxyChannel(Settings settings) {
        return settings.file().getString("actions.proxy-channel", "BungeeCord");
    }

    private void teleport(Player player, String value) {
        ActionValues.Spot spot = ActionValues.spot(Placeholders.apply(player, value));
        if (spot == null) return;
        World world = Bukkit.getWorld(spot.world());
        if (world == null) return;
        Location at = new Location(world, spot.x(), spot.y(), spot.z(),
                spot.yaw() == null ? player.getYaw() : spot.yaw(), spot.pitch() == null ? player.getPitch() : spot.pitch());
        player.teleportAsync(at);
    }

    private void give(Player player, String value) {
        ActionValues.Gift gift = ActionValues.gift(value);
        if (gift == null) return;
        Material material = Material.matchMaterial(gift.item());
        if (material == null || !material.isItem() || material.isAir()) return;
        int left = Math.min(gift.amount(), Math.max(1, settings.get().file().getInt("actions.give-max-amount", 2304)));
        ItemStack template = new ItemStack(material);
        if (!gift.name().isEmpty() || !gift.lore().isEmpty()) {
            template.editMeta(meta -> {
                if (!gift.name().isEmpty()) meta.displayName(TextFormat.parse(Placeholders.apply(player, gift.name())));
                if (!gift.lore().isEmpty()) {
                    meta.lore(gift.lore().stream().map(line -> TextFormat.parse(Placeholders.apply(player, line))).toList());
                }
            });
        }
        while (left > 0) {
            ItemStack stack = template.clone();
            stack.setAmount(Math.min(left, material.getMaxStackSize()));
            left -= stack.getAmount();
            for (ItemStack rest : player.getInventory().addItem(stack).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rest);
            }
        }
    }

    private static void sound(Player player, String value) {
        String[] parts = value.trim().split("\\s+");
        if (parts[0].isEmpty()) return;
        player.playSound(player.getLocation(), parts[0], number(parts, 1), number(parts, 2));
    }

    private static float number(String[] parts, int index) {
        if (index >= parts.length) return 1.0F;
        try {
            return Float.parseFloat(parts[index]);
        } catch (NumberFormatException exception) {
            return 1.0F;
        }
    }

    private void dialog(Player player, String id) {
        ConfigurationSection own = settings.get().file().getConfigurationSection("npc.dialogs." + id);
        if (own == null) {
            NamespacedKey key = NamespacedKey.fromString(id);
            if (key == null) return;
            Dialog registered = RegistryAccess.registryAccess().getRegistry(RegistryKey.DIALOG).get(key);
            if (registered != null) player.showDialog(registered);
            return;
        }
        List<DialogBody> body = new ArrayList<>();
        for (String line : own.getStringList("body")) {
            body.add(DialogBody.plainMessage(TextFormat.parse(Placeholders.apply(player, line))));
        }
        String title = Placeholders.apply(player, own.getString("title", id));
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(TextFormat.parse(title)).body(body).build())
                .type(DialogType.notice())));
    }
}
