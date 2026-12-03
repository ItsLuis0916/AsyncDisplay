package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.AnimationState;
import dev.luis.asyncDisplay.animation.BarMode;
import dev.luis.asyncDisplay.animation.BoardRenderer;
import dev.luis.asyncDisplay.animation.Direction;
import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.TransitionType;
import dev.luis.asyncDisplay.hologram.HologramSpec;
import dev.luis.asyncDisplay.interact.BlockLayout;
import dev.luis.asyncDisplay.interact.HoloPage;
import dev.luis.asyncDisplay.interact.InteractSettings;
import dev.luis.asyncDisplay.interact.PageLine;
import dev.luis.asyncDisplay.model.ModelSpec;
import dev.luis.asyncDisplay.npc.NpcSpec;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoardLayoutTest {

    private static final double LINE = 0.25D;

    @AfterEach
    void symbol() {
        TextFormat.objectSymbol("");
    }

    private static PacketBoard board(boolean flat, String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        PacketBoard board = new PacketBoard(null, "top", new Location(null, 0.0D, 0.0D, 0.0D), flat, 0.28D);
        board.style(DisplayStyle.read(config, 48.0F));
        board.metrics(Map.of(), LINE);
        return board;
    }

    private static PacketDisplay row(PacketBoard board, int index) throws ReflectiveOperationException {
        Field field = PacketBoard.class.getDeclaredField("rows");
        field.setAccessible(true);
        return (PacketDisplay) ((List<?>) field.get(board)).get(index);
    }

    private static AnimationSettings frames(boolean perLine) {
        AnimationSettings settings = new AnimationSettings("top");
        settings.setPerLine(perLine);
        settings.bar().setMode(BarMode.NONE);
        settings.setTransition(TransitionType.SLIDE);
        settings.setTransitionDirection(Direction.LEFT);
        settings.setTransitionMillis(400L);
        settings.frames().add(new Frame(List.of("#1", "#2", "#3"), 1000L));
        settings.frames().add(new Frame(List.of("#4"), 1000L));
        return settings;
    }

    @Test
    void frameWithoutPerLineIsOneStyledDisplayThatSlidesAndFadesAsOne() throws Exception {
        AnimationSettings settings = frames(false);
        PacketBoard board = board(false,
                "style: {alignment: LEFT, background: '#80000000', billboard: FIXED, line-width: 300, opacity: 200}");
        BoardRenderer renderer = new BoardRenderer(() -> 1000L);
        AnimationState state = new AnimationState(settings, 0L);

        renderer.render(board, settings, state, 0L);
        PacketDisplay display = row(board, 0);
        assertEquals(1, board.rowCount());
        assertEquals("#1\n#2\n#3", PlainTextComponentSerializer.plainText().serialize(display.text()));
        assertEquals(-0.5F, display.translation().getY(), 1.0E-6F);
        assertTrue((display.textFlags() & PacketDisplay.FLAG_ALIGN_LEFT) != 0);
        assertEquals(0x80000000, display.backgroundArgb());
        assertEquals((byte) 200, display.textOpacityValue());

        for (long now = 0L; now <= 1150L; now += 50L) {
            state.advance(now);
            renderer.render(board, settings, state, now);
        }
        assertEquals(AnimationState.Phase.EXITING, state.phase());
        assertTrue(display.translation().getX() != 0.0F);
        assertTrue((display.textOpacityValue() & 0xFF) < 200);
    }

    @Test
    void barSitsUnderTheBlockOrAboveIt() throws Exception {
        for (int place : new int[]{-1, 0}) {
            AnimationSettings settings = frames(false);
            settings.bar().setMode(BarMode.DOTS);
            settings.bar().setRow(place);
            settings.bar().setOffsetY(0.0D);
            PacketBoard board = board(false, "style: {}");
            new BoardRenderer(() -> 1000L).render(board, settings, new AnimationState(settings, 0L), 0L);
            assertEquals(2, board.rowCount());
            float text = row(board, 0).translation().getY();
            float bar = row(board, 1).translation().getY();
            assertEquals(place == 0 ? -0.78F : -0.5F, text, 1.0E-6F);
            assertEquals(place == 0 ? 0.0F : -0.78F, bar, 1.0E-6F);
        }
    }

    @Test
    void perLineAndBedrockKeepOneDisplayPerRow() throws Exception {
        for (boolean flat : new boolean[]{false, true}) {
            AnimationSettings settings = frames(!flat);
            PacketBoard board = board(flat, "style: {}");
            new BoardRenderer(() -> 1000L).render(board, settings, new AnimationState(settings, 0L), 0L);
            assertEquals(3, board.rowCount());
        }
    }

    private static PageLine line(String text, String hover, int line, String click) {
        return new PageLine(text, hover, line, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, null, false, click, null);
    }

    @Test
    void clickZonesFollowTheRenderedRowsOfTheBlock() throws Exception {
        HoloPage page = new HoloPage("a", List.of(line("Title", null, 0, null),
                line("wide".repeat(20), null, 1, null), line("Next", "NEXT", 3, "page-next")));
        PacketBoard board = board(false, "style: {line-width: 300}");

        BlockLayout layout = BlockLayout.of(page, -1, board::visualRows);
        assertEquals("Title\n" + "wide".repeat(20) + "\n\nNext", layout.text());
        assertEquals(5, layout.rows());
        assertEquals(4, layout.top(3));
        assertTrue(BlockLayout.of(page, 2, board::visualRows).text().endsWith("NEXT"));

        InteractSettings interact = new InteractSettings();
        InteractSettings.Zone last = interact.blockZone(page.lines().get(2), layout, 0.0D, LINE);
        assertEquals(-0.875D, last.center(), 1.0E-9D);
        assertEquals(0.125D, last.halfHeight(), 1.0E-9D);
        InteractSettings.Zone wrapped = interact.blockZone(page.lines().get(1), layout, 0.0D, LINE);
        assertEquals(-0.25D, wrapped.center(), 1.0E-9D);
        assertEquals(0.25D, wrapped.halfHeight(), 1.0E-9D);
        assertEquals(1, BlockLayout.of(new HoloPage("empty", List.of()), -1, board::visualRows).rows());
    }

    @Test
    void bedrockDropsHeadsAndSpritesAndPutsTheConfiguredSymbolThere() {
        Component java = TextFormat.parse("<head:Notch> <white>Notch <sprite:items:item/diamond>5");
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
        assertEquals(" Notch 5", plain.serialize(TextFormat.bedrock(java)));
        assertFalse(holdsObject(TextFormat.bedrock(java)));

        TextFormat.objectSymbol("*");
        assertEquals("* Notch *5", plain.serialize(TextFormat.bedrock(java)));
    }

    @Test
    void blankWidthRowsHaveNoTextAndNoBackgroundOnBedrock() {
        assertEquals(Component.empty(), TextFormat.bedrock(TextFormat.parse("<white>      ")));
        assertEquals(Component.empty(), TextFormat.bedrock(TextFormat.parse("<sprite:items:item/diamond>  ")));

        PacketDisplay display = new PacketDisplay(new Location(null, 0.0D, 0.0D, 0.0D));
        display.backgroundArgb(0x80000000);
        display.textFlags(PacketDisplay.FLAG_DEFAULT_BACKGROUND);
        assertEquals(0x80000000, display.shownBackground(Component.empty()));
        display.bedrock(true);
        assertEquals(0, display.shownBackground(Component.empty()));
        assertEquals((byte) 0, display.shownFlags(Component.empty()));
        assertEquals(0x80000000, display.shownBackground(Component.text("a")));
    }

    private static boolean holdsObject(Component component) {
        return component instanceof ObjectComponent
                || component.children().stream().anyMatch(BoardLayoutTest::holdsObject);
    }

    @Test
    void everyObjectReadsBedrockVisibilityAndRows() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        assertTrue(HologramSpec.read("x", config, 48.0F).bedrockVisible());
        assertTrue(ModelSpec.read(config, 48.0F).bedrockVisible());
        assertTrue(NpcSpec.read(config, 48.0F, 2.0D, 500L).bedrockVisible());

        config.loadFromString("bedrock: {visible: false, text: [Bedrock]}");
        assertFalse(HologramSpec.read("x", config, 48.0F).bedrockVisible());
        assertTrue(ModelSpec.read(config, 48.0F).hiddenOnBedrock());
        assertFalse(NpcSpec.read(config, 48.0F, 2.0D, 500L).bedrockVisible());
        assertEquals(List.of("Bedrock"), NpcSpec.read(config, 48.0F, 2.0D, 500L).bedrockText());
    }
}
