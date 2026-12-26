package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.hologram.HologramSpec;
import dev.luis.asyncDisplay.life.Overlay;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PopTest {

    private static final float EPS = 1.0E-5F;

    private static Player player(UUID uuid) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }

    private static PacketBoard board(boolean flat) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("style: {billboard: FIXED, scale: 1.5, background: transparent}");
        PacketBoard board = new PacketBoard(null, "pop", new Location(null, 0.0D, 64.0D, 0.0D), flat, 0.28D);
        board.style(DisplayStyle.read(config, 48.0F));
        board.metrics(Map.of(), 0.25D);
        return board;
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object owner, String name) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(owner);
    }

    private static double rowY(PacketBoard board, int index) throws ReflectiveOperationException {
        List<PacketDisplay> rows = field(board, "rows");
        Location at = field(rows.get(index), "location");
        return at.getY();
    }

    private static Overlay pop(float scale, int ticks) {
        return new Overlay(scale, 0.0F, 0.0F, null, null, ticks);
    }

    @Test
    void popGrowsTheBoardAroundItsMiddleSoEveryEdgeMoves() {
        Overlay pop = pop(1.08F, 4);
        float pivot = -2.0F;
        assertEquals(pivot, pop.place(0.0F, pivot, 0.0F, pivot)[1], EPS, "the middle stays");
        assertTrue(pop.place(0.0F, 0.375F, 0.0F, pivot)[1] > 0.375F, "the top edge moves up");
        assertTrue(pop.place(0.0F, -4.125F, 0.0F, pivot)[1] < -4.125F, "the bottom edge moves down");
        float[] upper = pop.place(0.0F, -0.375F, 0.0F, pivot);
        float[] lower = pop.place(0.0F, -0.75F, 0.0F, pivot);
        assertEquals(0.375F * 1.08F, upper[1] - lower[1], EPS, "row spacing grows with the letters");
        float[] side = pop.place(0.5F, -1.0F, 0.25F, 0.0F);
        assertEquals(0.54F, side[0], EPS);
        assertEquals(-1.08F, side[1], EPS);
        assertEquals(0.27F, side[2], EPS);
        assertEquals(pop.place(0.5F, -1.0F, 0.25F, 0.0F)[1], pop.place(0.5F, -1.0F, 0.25F)[1], EPS);
    }

    @Test
    void growAndShrinkBothKeepTheirInterpolationWindowForLaterTextUpdates() throws Exception {
        PacketBoard board = board(false);
        UUID uuid = UUID.randomUUID();
        Player player = player(uuid);
        Set<UUID> viewers = field(board, "viewers");
        viewers.add(uuid);
        List<Object> sent = new ArrayList<>();

        board.show(player, pop(1.08F, 4), (viewer, packet) -> sent.add(packet));
        int grow = board.settlingTicks(uuid);
        assertTrue(grow >= 1 && grow <= 4, "grow window " + grow);

        board.show(player, pop(1.0F, 4), (viewer, packet) -> sent.add(packet));
        int shrink = board.settlingTicks(uuid);
        assertTrue(shrink >= 1 && shrink <= 4, "shrink window " + shrink);

        board.show(player, pop(1.08F, 0), (viewer, packet) -> sent.add(packet));
        assertEquals(0, board.settlingTicks(uuid), "an instant change leaves nothing to resume");
        assertTrue(sent.isEmpty(), "no rows, no packets");
    }

    @Test
    void aBedrockLabelTakesTheTintWhileTheNpcItFollowsPops() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        try (java.io.Reader reader = new java.io.InputStreamReader(
                PopTest.class.getResourceAsStream("/config.yml"), java.nio.charset.StandardCharsets.UTF_8)) {
            config.load(reader);
        }
        PacketBoard label = board(true);
        config.set("life.bedrock.pop", "tint");
        label.bedrockPop(BedrockPop.read(config));
        UUID uuid = UUID.randomUUID();
        Player player = player(uuid);
        Set<UUID> viewers = field(label, "viewers");
        viewers.add(uuid);
        Set<UUID> carried = field(label, "carried");
        List<Object> sent = new ArrayList<>();

        label.follow(player, 0.2D, 1.1F, 4, (viewer, packet) -> sent.add(packet));
        assertTrue(carried.contains(uuid), "the pop of the NPC tints its Bedrock label");
        label.follow(player, 0.0D, 1.0F, 4, (viewer, packet) -> sent.add(packet));
        assertFalse(carried.contains(uuid), "the tint ends with the pop");

        PacketBoard java = board(false);
        java.follow(player, 0.2D, 1.1F, 4, (viewer, packet) -> sent.add(packet));
        assertTrue(((Set<UUID>) field(java, "carried")).isEmpty(), "Java labels grow instead");
    }

    @Test
    void bedrockGrowsInStepsBecauseItCannotInterpolate() {
        assertEquals(4, PacketBoard.steps(1.0F, 1.25F, 4).length);
        assertEquals(1.0625F, PacketBoard.steps(1.0F, 1.25F, 4)[0], 1.0E-6F);
        assertEquals(1.25F, PacketBoard.steps(1.0F, 1.25F, 4)[3]);
        assertArrayEquals(new float[]{1.0F}, PacketBoard.steps(1.25F, 1.0F, 0));
        assertTrue(BedrockPop.read(new YamlConfiguration()).scales());
        assertFalse(BedrockPop.read(new YamlConfiguration()).styles());
    }

    @Test
    void theLiftMovesEveryRowOfJavaAndBedrockBoards() throws Exception {
        PacketBoard java = board(false);
        java.ensureRows(2);
        assertEquals(64.0D, rowY(java, 0), EPS);
        java.base(4.125D);
        assertEquals(68.125D, rowY(java, 0), EPS);
        assertEquals(68.125D, rowY(java, 1), EPS);
        java.ensureRows(3);
        assertEquals(68.125D, rowY(java, 2), EPS, "rows added later sit on the lifted base");

        PacketBoard bedrock = board(true);
        bedrock.ensureRows(2);
        double before = rowY(bedrock, 1);
        bedrock.base(1.0D);
        assertEquals(before + 1.0D, rowY(bedrock, 1), EPS);
    }

    @Test
    void animatedTextIsLiftedByItsDepthAndStaticContentKeepsItsAnchor() throws Exception {
        YamlConfiguration animated = new YamlConfiguration();
        animated.loadFromString(dev.luis.asyncDisplay.store.OldKeys.migrate("""
                content: TEXT
                text: [a, b]
                animation:
                  enabled: true
                  frames:
                  - [a, b, c]
                """));
        HologramSpec framed = HologramSpec.read("a", animated, 48.0F);
        assertTrue(framed.animated());
        assertEquals(0.75D, HologramEngine.anchor(framed, new HologramEngine.Bounds(-0.75D, 0.375D)), EPS);

        YamlConfiguration still = new YamlConfiguration();
        still.loadFromString("content: TEXT\ntext: [a, b]\n");
        assertEquals(0.0D, HologramEngine.anchor(HologramSpec.read("s", still, 48.0F),
                new HologramEngine.Bounds(0.0D, 0.75D)), EPS);
    }

    @Test
    void oneBlockBoardSitsWhereTheSameBoardOfRowsSits() throws Exception {
        String rows = "text: [a]\nanimation:\n  enabled: true\n  transition: {type: FLIP}\n  lines: {per-line: %s}\n"
                + "  frames:\n  - [a, b, c, d, e, f, g, h, i, j]\n";
        HologramSpec rowsSpec = spec(rows.formatted("true").replace("FLIP", "SLIDE"));
        HologramSpec blockSpec = spec(rows.formatted("false"));
        assertTrue(blockSpec.singleDisplay());
        assertEquals(HologramEngine.anchor(rowsSpec, new HologramEngine.Bounds(-9 * 0.28D, 0.25D)),
                HologramEngine.anchor(blockSpec, new HologramEngine.Bounds(-9 * 0.25D, 0.25D)), EPS);
    }

    private static HologramSpec spec(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(dev.luis.asyncDisplay.store.OldKeys.migrate("content: TEXT\n" + yaml));
        return HologramSpec.read("a", config, 48.0F);
    }
}
