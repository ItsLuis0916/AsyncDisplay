package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.life.Effect;
import dev.luis.asyncDisplay.life.LifeSettings;
import dev.luis.asyncDisplay.life.Reaction;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ActionValuesTest {

    @Test
    void teleportTargetsWithAndWithoutRotation() {
        ActionValues.Spot spot = ActionValues.spot("world 0.5 64 -10.5");
        assertEquals("world", spot.world());
        assertEquals(-10.5D, spot.z());
        assertNull(spot.yaw());
        ActionValues.Spot turned = ActionValues.spot("  spawn 1 2 3 90 -10 ");
        assertEquals(90.0F, turned.yaw());
        assertEquals(-10.0F, turned.pitch());
        assertNull(ActionValues.spot("world 1 2"));
        assertNull(ActionValues.spot("world 1 two 3"));
        assertNull(ActionValues.spot("world 1 2 3 90"));
    }

    @Test
    void giftsWithAmountNameAndLore() {
        ActionValues.Gift gift = ActionValues.gift("diamond 3 <aqua>Shiny stone | <gray>From the NPC | ");
        assertEquals("diamond", gift.item());
        assertEquals(3, gift.amount());
        assertEquals("<aqua>Shiny stone", gift.name());
        assertEquals(List.of("<gray>From the NPC", ""), gift.lore());
        ActionValues.Gift plain = ActionValues.gift("minecraft:apple");
        assertEquals(1, plain.amount());
        assertEquals("", plain.name());
        assertEquals(List.of(), plain.lore());
        assertEquals("<b>Named", ActionValues.gift("stick <b>Named").name());
        assertNull(ActionValues.gift("diamond 0"));
        assertNull(ActionValues.gift("diamond 1.5"));
        assertNull(ActionValues.gift(" "));
    }

    @Test
    void newEffectsAreReadAndGetTheCommandCooldown() {
        LifeSettings settings = LifeSettings.read(new YamlConfiguration());
        for (String effect : List.of("SERVER", "TELEPORT", "GIVE")) {
            Reaction reaction = Reaction.read(Map.of("trigger", "CLICK", "effect", effect, "value", "x"), settings);
            assertEquals(Effect.valueOf(effect), reaction.effect());
            assertEquals(settings.commandCooldownMillis(), reaction.cooldownMillis());
        }
        assertEquals(ClickAction.SERVER, ClickCommand.parse("server: lobby").action());
        assertEquals("lobby", ClickCommand.parse("server: lobby").value());
        assertEquals(ClickAction.GIVE, ClickCommand.parse("give: diamond 2").action());
    }
}
