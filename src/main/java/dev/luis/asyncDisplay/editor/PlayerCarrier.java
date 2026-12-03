package dev.luis.asyncDisplay.editor;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

record PlayerCarrier(Player player, ToolItems tools) implements InventoryVault.Carrier<ItemStack> {

    @Override
    public List<ItemStack> slots() {
        List<ItemStack> slots = new ArrayList<>();
        for (ItemStack item : player.getInventory().getContents()) {
            slots.add(item == null || item.isEmpty() ? null : item.clone());
        }
        return slots;
    }

    @Override
    public void slots(List<ItemStack> slots) {
        player.getInventory().setContents(slots.toArray(ItemStack[]::new));
    }

    @Override
    public List<ItemStack> takeLoose() {
        List<ItemStack> loose = new ArrayList<>();
        ItemStack cursor = player.getItemOnCursor();
        if (!cursor.isEmpty()) {
            loose.add(cursor.clone());
            player.setItemOnCursor(null);
        }
        Inventory top = player.getOpenInventory().getTopInventory();
        if (top instanceof CraftingInventory crafting && top.getType() == InventoryType.CRAFTING) {
            ItemStack[] matrix = crafting.getMatrix();
            for (ItemStack item : matrix) {
                if (item != null && !item.isEmpty()) loose.add(item.clone());
            }
            crafting.setMatrix(new ItemStack[matrix.length]);
        }
        player.closeInventory();
        return loose;
    }

    @Override
    public void give(ItemStack item) {
        player.getInventory().addItem(item.clone()).values()
                .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
    }

    @Override
    public boolean tool(ItemStack item) {
        return tools.is(item);
    }

    @Override
    public void persist() {
        player.saveData();
    }
}
