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
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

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
            case COMMAND -> player.getScheduler().run(plugin, task -> player.performCommand(value), null);
            case CONSOLE -> Bukkit.getGlobalRegionScheduler().run(plugin,
                    task -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), value));
            case MESSAGE -> player.sendMessage(TextFormat.parse(Placeholders.apply(player, value)));
            case SOUND -> sound(player, value);
            case DIALOG -> dialog(player, value);
            case PAGE_NEXT, PAGE_PREV, PAGE -> {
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
