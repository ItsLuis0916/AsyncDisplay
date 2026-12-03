package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.util.TextFormat;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.function.Supplier;

public final class ToolItems {

    private final Supplier<Settings> settings;
    private final Supplier<Messages> texts;
    private final NamespacedKey key;

    public ToolItems(JavaPlugin plugin, Supplier<Settings> settings, Supplier<Messages> texts) {
        this.settings = settings;
        this.texts = texts;
        this.key = new NamespacedKey(plugin, "tool");
    }

    public ItemStack create(EditorTool tool) {
        ItemStack item = new ItemStack(settings.get().toolMaterial(tool));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(texts.get().text("tools." + tool.id() + ".name"));
        meta.lore(texts.get().yaml().getStringList("tools." + tool.id() + ".lore").stream()
                .map(TextFormat::parse)
                .toList());
        NamespacedKey model = settings.get().toolModel(tool);
        if (model != null) meta.setItemModel(model);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, tool.id());
        item.setItemMeta(meta);
        return item;
    }

    public EditorTool tool(ItemStack item) {
        if (item == null || item.isEmpty()) return null;
        String id = item.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        return id == null ? null : EditorTool.parse(id);
    }

    public boolean is(ItemStack item) {
        return tool(item) != null;
    }

    public void scrub(Player player) {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (is(contents[i])) inventory.setItem(i, null);
        }
        if (is(player.getItemOnCursor())) player.setItemOnCursor(null);
    }
}
