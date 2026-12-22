package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.object.DisplayObject;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LookHintTest {

    private static final Map<String, Target> TARGETS = Map.of(
            "near", new Target(null, new BoundingBox(-0.5D, 0.0D, 2.0D, 0.5D, 2.0D, 3.0D), 64.0F),
            "far", new Target(null, new BoundingBox(-0.5D, 0.0D, 9.0D, 0.5D, 2.0D, 10.0D), 64.0F),
            "side", new Target(null, new BoundingBox(4.0D, 0.0D, 2.0D, 5.0D, 2.0D, 3.0D), 64.0F));

    private static LookHint.Spot aim(List<LookHint.Spot> spots, float yaw, double playerReach, double sight) {
        return LookHint.aimed(spots, TARGETS::get, null, 0.0D, 1.6D, 0.0D, yaw, 0.0F, playerReach, sight);
    }

    @Test
    void picksTheNearestClickableOnTheRay() {
        LookHint.Spot near = new LookHint.Spot("near", "", 0.0D);
        LookHint.Spot far = new LookHint.Spot("far", "", 12.0D);
        assertSame(near, aim(List.of(far, near), 0.0F, 6.0D, Double.MAX_VALUE));
    }

    @Test
    void respectsReachAndBlocks() {
        LookHint.Spot far = new LookHint.Spot("far", "", 0.0D);
        assertNull(aim(List.of(far), 0.0F, 6.0D, Double.MAX_VALUE));
        LookHint.Spot swing = new LookHint.Spot("far", "", 12.0D);
        assertSame(swing, aim(List.of(swing), 0.0F, 6.0D, Double.MAX_VALUE));
        assertNull(aim(List.of(swing), 0.0F, 6.0D, 5.0D));
    }

    @Test
    void lookingAwayHidesTheHint() {
        LookHint.Spot near = new LookHint.Spot("near", "", 0.0D);
        LookHint.Spot side = new LookHint.Spot("side", "", 0.0D);
        assertNull(aim(List.of(near, side), 180.0F, 6.0D, Double.MAX_VALUE));
        assertNull(aim(List.of(new LookHint.Spot("gone", "", 0.0D)), 0.0F, 6.0D, Double.MAX_VALUE));
    }

    @Test
    void sendsOnlyOnChangeOrRefresh() {
        assertTrue(LookHint.resend(null, "a", 0L, 2000L));
        LookHint.Shown shown = new LookHint.Shown("a", 1000L);
        assertFalse(LookHint.resend(shown, "a", 2500L, 2000L));
        assertTrue(LookHint.resend(shown, "b", 1100L, 2000L));
        assertTrue(LookHint.resend(shown, "a", 3000L, 2000L));
        assertFalse(LookHint.resend(shown, "a", 99999L, 0L));
    }

    @Test
    void readsPerObjectSettings() throws Exception {
        DisplayObject plain = DisplayObject.parse("a", "type: NPC\n");
        assertSame(LookHint.Spec.STANDARD, LookHint.Spec.read(plain));
        DisplayObject own = DisplayObject.parse("b",
                "type: NPC\nreactions:\n- trigger: LOOK\n  effect: actionbar\n  value: shop\n");
        assertSame(LookHint.Spec.OWN, LookHint.Spec.read(own));
        assertFalse(LookHint.Spec.read(own).enabled());
        DisplayObject other = DisplayObject.parse("c", "type: NPC\nreactions:\n- trigger: LOOK\n  effect: GLOW\n");
        assertSame(LookHint.Spec.STANDARD, LookHint.Spec.read(other));
    }

    @Test
    void attachedHologramUsesItsCarrierUnlessItHasItsOwn() {
        LookHint.Spec carrier = new LookHint.Spec(true, true, "npc");
        LookHint.Spec own = new LookHint.Spec(true, false, "");
        assertSame(carrier, LookHint.Spec.pick(LookHint.Spec.STANDARD, carrier));
        assertSame(own, LookHint.Spec.pick(own, carrier));
        assertSame(LookHint.Spec.STANDARD, LookHint.Spec.pick(LookHint.Spec.STANDARD, null));
        assertSame(carrier, LookHint.Spec.pick(null, carrier));
    }

    @Test
    void aBoardWithOnePageDoesNotOfferTheNextOne() throws Exception {
        DisplayObject single = DisplayObject.parse("board", "type: HOLOGRAM\nposition: {world: w, x: 0, y: 0, z: 0}\n"
                + "pages:\n  - [ \"a\" ]\n");
        assertEquals(LookHint.kind(List.of()), LookHint.kind(List.of(single)));
    }

    private static DisplayObject board(String extra) throws Exception {
        return DisplayObject.parse("board", "type: HOLOGRAM\nposition: {world: w, x: 0, y: 0, z: 0}\n" + extra
                + "pages:\n  - [ \"a\" ]\n  - [ \"b\" ]\n");
    }

    @Test
    void aBoardWithAPageBarGetsItsOwnHint() throws Exception {
        assertEquals("page", LookHint.kind(List.of(board(""))));
        assertEquals("page", LookHint.kind(List.of(board("page-bar: false\n"))));
        assertEquals("page-bar", LookHint.kind(List.of(board("page-bar: true\n"))));
        DisplayObject marked = DisplayObject.parse("board", "type: HOLOGRAM\nposition: {world: w, x: 0, y: 0, z: 0}\n"
                + "pages:\n  - [ \"a\", \"{page-bar}\" ]\n  - [ \"b\", \"{page-bar}\" ]\n");
        assertEquals("page-bar", LookHint.kind(List.of(marked)));
        org.bukkit.configuration.file.YamlConfiguration messages = new org.bukkit.configuration.file.YamlConfiguration();
        messages.loadFromString(new String(LookHintTest.class.getResourceAsStream("/messages.yml").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8));
        String text = messages.getString("look-hint.page-bar");
        assertEquals("<white>Use the <#FFF874>◀ ▶<white> arrows to switch pages", text);
        String library = new String(LookHintTest.class.getResourceAsStream("/gui/symbols.yml").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(library.contains("symbol: \"◀\"") && library.contains("symbol: \"▶\""));
    }
}
