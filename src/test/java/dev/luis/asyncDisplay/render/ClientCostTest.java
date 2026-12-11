package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.object.ObjectType;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientCostTest {

    private final Object holder = new Object();
    private final UUID viewer = UUID.randomUUID();

    @AfterEach
    void forget() {
        ClientCost.clear();
        ClientCost.types(name -> null);
    }

    @Test
    void costAddsWeightedEntitiesGlyphsAndUpdates() {
        ClientCost.Weights weights = new ClientCost.Weights(
                Map.of(ClientCost.Kind.TEXT, 1.0D, ClientCost.Kind.ITEM, 3.0D), 0.5D, 2.0D);
        ClientCost.Tally tally = new ClientCost.Tally("a", new int[]{2, 1, 4, 0, 0, 0}, 10, 1.5D, 1, true);
        assertEquals(2.0D + 3.0D + 5.0D + 3.0D, weights.cost(tally), 1.0E-9D);
    }

    @Test
    void tallyCountsWhatIsSentWithShadowDoubled() {
        ClientCost.own(holder, 11, "board", false);
        ClientCost.own(holder, 12, "board~b", false);
        ClientCost.own(holder, 13, "board", true);
        assertTrue(ClientCost.spawned(viewer, 11, ClientCost.Kind.TEXT));
        assertTrue(ClientCost.spawned(viewer, 12, ClientCost.Kind.TEXT));
        assertTrue(ClientCost.spawned(viewer, 13, ClientCost.Kind.ITEM));
        assertTrue(ClientCost.text(viewer, 11, Component.text("ab c")));
        ClientCost.field(viewer, 11, 27, PacketDisplay.FLAG_SHADOW);
        assertTrue(ClientCost.text(viewer, 12, Component.text("xy")));
        ClientCost.Tally tally = ClientCost.tally(viewer).get(0);
        assertEquals("board", tally.name());
        assertEquals(2, tally.count(ClientCost.Kind.TEXT));
        assertEquals(1, tally.count(ClientCost.Kind.RIG));
        assertEquals(0, tally.count(ClientCost.Kind.ITEM));
        assertEquals(8, tally.glyphs());
        ClientCost.destroyed(viewer, 11, 12, 13);
        assertTrue(ClientCost.tally(viewer).isEmpty());
    }

    @Test
    void glyphsSkipBlanksAndCountChildren() {
        assertEquals(4, ClientCost.glyphs(Component.text("a b").append(Component.text(" cd\n"))));
    }

    @Test
    void rateAveragesTheLastFullSeconds() {
        ClientCost.Rate rate = new ClientCost.Rate();
        for (int second = 100; second < 105; second++) {
            rate.hit(second);
            rate.hit(second);
        }
        rate.hit(105);
        assertEquals(2.0D, rate.perSecond(105), 1.0E-9D);
        assertEquals(0.0D, rate.perSecond(200), 1.0E-9D);
    }

    @Test
    void hideFilterMatchesNameDisplayKindAndObjectType() {
        assertFalse(ClientCost.blocks(Set.of(), "a", ClientCost.Kind.TEXT, ObjectType.NPC));
        assertTrue(ClientCost.blocks(Set.of("all"), "a", ClientCost.Kind.ENTITY, null));
        assertTrue(ClientCost.blocks(Set.of("a"), "a", ClientCost.Kind.BLOCK, ObjectType.MODEL));
        assertFalse(ClientCost.blocks(Set.of("a"), "b", ClientCost.Kind.BLOCK, ObjectType.MODEL));
        assertTrue(ClientCost.blocks(Set.of("type:text"), "a", ClientCost.Kind.TEXT, ObjectType.NPC));
        assertFalse(ClientCost.blocks(Set.of("type:item"), "a", ClientCost.Kind.RIG, ObjectType.NPC));
        assertTrue(ClientCost.blocks(Set.of("type:npc"), "a", ClientCost.Kind.RIG, ObjectType.NPC));
        assertTrue(ClientCost.blocks(Set.of("type:menu"), "a", ClientCost.Kind.TEXT, ObjectType.MENU));
        assertTrue(ClientCost.blocks(Set.of("type:model"), "a", ClientCost.Kind.BLOCK, ObjectType.MODEL));
        assertFalse(ClientCost.blocks(Set.of("effects"), "a", ClientCost.Kind.TEXT, ObjectType.HOLOGRAM));
    }

    @Test
    void hiddenEntitiesAreDroppedForThatViewerOnly() {
        UUID other = UUID.randomUUID();
        ClientCost.own(holder, 21, "keeper", false);
        ClientCost.types(name -> ObjectType.NPC);
        ClientCost.hide(viewer, Set.of("type:npc"));
        assertFalse(ClientCost.spawned(viewer, 21, ClientCost.Kind.ENTITY));
        assertFalse(ClientCost.wants(viewer, 21));
        assertFalse(ClientCost.text(viewer, 21, Component.text("hi")));
        assertTrue(ClientCost.tally(viewer).isEmpty());
        assertTrue(ClientCost.spawned(other, 21, ClientCost.Kind.ENTITY));
        assertTrue(ClientCost.wants(other, 21));
        ClientCost.destroyed(viewer, 21);
        assertTrue(ClientCost.wants(viewer, 21));
    }

    @Test
    void quitAndReloadEndHiding() {
        ClientCost.hide(viewer, Set.of("effects"));
        assertTrue(ClientCost.effectsHidden(viewer));
        ClientCost.forgetShown(viewer);
        assertTrue(ClientCost.effectsHidden(viewer));
        ClientCost.quit(viewer);
        assertFalse(ClientCost.effectsHidden(viewer));
        ClientCost.hide(viewer, Set.of("all"));
        ClientCost.clear();
        assertTrue(ClientCost.hidden(viewer).isEmpty());
    }
}
