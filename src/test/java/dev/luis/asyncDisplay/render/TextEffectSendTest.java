package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.AnimationState;
import dev.luis.asyncDisplay.animation.BarMode;
import dev.luis.asyncDisplay.animation.BoardRenderer;
import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.animation.TransitionType;
import dev.luis.asyncDisplay.life.Overlay;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextEffectSendTest {

    private static final long TICK = 50L;
    private static final String LINE = "<#FFDF25><b>TOP <white>Season leaderboard of the week";

    private World world;
    private Location origin;

    @BeforeEach
    void setUp() {
        TextEffect.configure(shipped());
        world = world();
        origin = new Location(world, 0.0D, 64.0D, 0.0D);
    }

    @AfterEach
    void restore() {
        TextEffect.configure(shipped());
        if (Perf.on()) Perf.stop(1L);
    }

    private static YamlConfiguration shipped() {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                TextEffectSendTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
    }

    private static Player player(UUID uuid) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }

    private static World world() {
        return (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }

    private Viewer viewer(Player player, double z, float yaw) {
        return new Viewer(player, new Location(world, 0.0D, 64.0D, z, yaw, 0.0F), false);
    }

    private static Map<UUID, Viewer> online(Viewer viewer) {
        Map<UUID, Viewer> online = new HashMap<>();
        online.put(viewer.player().getUniqueId(), viewer);
        return online;
    }

    private static AnimationSettings settings(TextEffect.Type type, String... lines) {
        AnimationSettings settings = new AnimationSettings("fx");
        settings.setTransition(TransitionType.NONE);
        settings.setTextEffect(TextEffect.defaults(type));
        settings.bar().setMode(BarMode.NONE);
        settings.frames().add(new Frame(List.of(lines), 60_000L));
        return settings;
    }

    private PacketBoard board() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("style: {billboard: FIXED, scale: 1.0, background: transparent}");
        PacketBoard board = new PacketBoard(null, "fx", origin, false, 0.25D);
        board.style(DisplayStyle.read(config, 48.0F));
        board.metrics(Map.of(), 0.25D);
        return board;
    }

    private static final class Drive {
        private final PacketBoard board;
        private final AnimationSettings settings;
        private final BoardRenderer renderer = new BoardRenderer(() -> 1000L);
        private final AnimationState state;
        private Map<UUID, Viewer> online;
        private long now;

        private Drive(PacketBoard board, AnimationSettings settings, Map<UUID, Viewer> online) throws Exception {
            this.board = board;
            this.settings = settings;
            this.online = online;
            this.state = new AnimationState(settings, 0L);
            state.advance(0L);
            renderer.render(board, settings, state, 0L);
            Field field = PacketBoard.class.getDeclaredField("viewers");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.Set<UUID> viewers = (java.util.Set<UUID>) field.get(board);
            viewers.addAll(online.keySet());
            Field overlays = PacketBoard.class.getDeclaredField("overlays");
            overlays.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<UUID, Overlay> held = (Map<UUID, Overlay>) overlays.get(board);
            for (UUID uuid : online.keySet()) held.put(uuid, new Overlay(1.0F, 0.0F, 0.0F, null, List.of(""), 0));
        }

        private void run(long until) {
            for (; now < until; now += TICK) {
                board.sync(online, false);
                state.advance(now);
                renderer.render(board, settings, state, now);
                board.flushStale(TextEffect.viewCos(), TextEffect.viewNear());
            }
        }
    }

    private Perf.Report measure(Drive drive, long from, long until) {
        drive.run(from);
        Perf.start();
        drive.run(until);
        return Perf.stop((until - from) / TICK);
    }

    private static double updates(Perf.Report report, TextEffect.Type type) {
        return report.effectUpdatesPerSecond()[type.ordinal()];
    }

    @Test
    void colourEffectsSendAtTheirOwnUpdateRateNotEveryStep() throws Exception {
        for (TextEffect.Type type : List.of(TextEffect.Type.WAVE, TextEffect.Type.RAINBOW, TextEffect.Type.GRADIENT)) {
            TextEffect effect = TextEffect.defaults(type);
            assertEquals(200L, effect.interval(), type.name());
            Viewer facing = viewer(player(UUID.randomUUID()), -10.0D, 0.0F);
            Drive drive = new Drive(board(), settings(type, LINE, LINE), online(facing));
            Perf.Report report = measure(drive, 1_000L, 5_000L);
            double perRowPerSecond = updates(report, type) * report.seconds() / 2.0D / 4.0D;
            assertTrue(perRowPerSecond >= 4.0D && perRowPerSecond <= 5.5D, type + " " + perRowPerSecond);
            assertEquals(updates(report, type), report.effectSentPerSecond(), 0.01D, type.name());
        }
    }

    @Test
    void fasterStepsStillMoveAtTheSameSpeedJustInBiggerJumps() {
        TextEffect wave = TextEffect.defaults(TextEffect.Type.WAVE);
        TextEffect everyStep = new TextEffect(wave.type(), wave.stepMillis(), wave.width(), wave.first(), wave.second(),
                wave.durationMillis(), wave.charset(), wave.cursor(), wave.gap(), 0L, wave.colorSteps());
        String body = "Season leaderboard";
        for (long at = 0L; at < 4_000L; at += wave.interval()) {
            assertEquals(everyStep.apply(body, at), wave.apply(body, at), "at " + at);
        }
    }

    @Test
    void settledAndUnchangedRowsSendNothing() throws Exception {
        Viewer facing = viewer(player(UUID.randomUUID()), -10.0D, 0.0F);
        Drive drive = new Drive(board(), settings(TextEffect.Type.TYPEWRITER, "<white>Hello", "<gray>there"),
                online(facing));
        Perf.Report report = measure(drive, 1_000L, 4_000L);
        assertEquals(0.0D, updates(report, TextEffect.Type.TYPEWRITER));
        assertEquals(0.0D, report.effectSentPerSecond());
        assertEquals(0.0D, report.effectCulledPerSecond());
    }

    @Test
    void rowsOutOfViewWaitAndCatchUpWhenTheViewerTurns() throws Exception {
        Player player = player(UUID.randomUUID());
        PacketBoard board = board();
        Drive drive = new Drive(board, settings(TextEffect.Type.TYPEWRITER, "<white>Hello there", "<gray>second"),
                online(viewer(player, -10.0D, 180.0F)));
        Perf.Report away = measure(drive, 0L, 2_000L);
        assertEquals(0.0D, away.effectSentPerSecond());
        assertTrue(away.effectCulledPerSecond() > 0.0D);
        BitSet waiting = stale(board).get(player.getUniqueId());
        assertEquals(2, waiting.cardinality());

        drive.run(drive.now + TICK);
        assertEquals(2, stale(board).get(player.getUniqueId()).cardinality());
        drive.online = online(viewer(player, -10.0D, 0.0F));
        drive.run(drive.now + TICK);
        assertTrue(stale(board).get(player.getUniqueId()).isEmpty());
    }

    @Test
    void nearbyRowsAlwaysCountAsSeenAndTheConeCanBeTurnedOff() throws Exception {
        PacketBoard board = board();
        Player player = player(UUID.randomUUID());
        double cos = TextEffect.viewCos();
        double near = TextEffect.viewNear();
        assertTrue(board.facing(viewer(player, -10.0D, 0.0F), cos, near));
        assertTrue(board.facing(viewer(player, -10.0D, 60.0F), cos, near));
        assertFalse(board.facing(viewer(player, -10.0D, 90.0F), cos, near));
        assertFalse(board.facing(viewer(player, -10.0D, 180.0F), cos, near));
        assertTrue(board.facing(viewer(player, -3.0D, 180.0F), cos, near));
        YamlConfiguration config = new YamlConfiguration();
        config.set("text-effects.view-cone-degrees", 0);
        TextEffect.configure(config);
        assertTrue(board.facing(viewer(player, -10.0D, 180.0F), TextEffect.viewCos(), TextEffect.viewNear()));
    }

    @Test
    void effectRowsAreSentFlatWithEqualNeighboursMerged() {
        TextEffect wave = TextEffect.defaults(TextEffect.Type.WAVE);
        String out = wave.apply(TextFormat.mini(LINE), 600L);
        Component nested = TextFormat.parse(out);
        Component flat = TextFormat.parseFlat(out);
        assertEquals(plain(nested), plain(flat));
        for (Component child : flat.children()) assertTrue(child.children().isEmpty());
        assertTrue(flat.children().size() < plain(flat).length());
        assertEquals(colours(nested), colours(flat));
    }

    @Test
    void hexColoursMatchTheOldFormatting() {
        TextEffect gradient = TextEffect.defaults(TextEffect.Type.GRADIENT);
        String out = gradient.apply("Leaderboard", 700L);
        for (String tag : out.split("<")) {
            if (tag.isEmpty()) continue;
            String hex = tag.substring(0, tag.indexOf('>'));
            assertEquals(String.format(Locale.ROOT, "#%06X", Integer.parseInt(hex.substring(1), 16)), hex);
        }
    }

    private List<String> typedRows(TransitionType type, boolean merged) throws Exception {
        return typedRows(type, merged, "<gray>plain row");
    }

    private static Player named(UUID uuid) {
        EntityScheduler scheduler = (EntityScheduler) Proxy.newProxyInstance(EntityScheduler.class.getClassLoader(),
                new Class<?>[]{EntityScheduler.class}, (proxy, method, args) -> {
                    if (method.getName().equals("run")) {
                        @SuppressWarnings("unchecked")
                        java.util.function.Consumer<ScheduledTask> task =
                                (java.util.function.Consumer<ScheduledTask>) args[1];
                        task.accept(null);
                    }
                    return null;
                });
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "getName" -> "plain";
                    case "getScheduler" -> scheduler;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }

    @SuppressWarnings("unchecked")
    private List<String> typedRows(TransitionType type, boolean merged, String last) throws Exception {
        AnimationSettings settings = new AnimationSettings("fx");
        settings.setTransition(type);
        settings.setPerLine(false);
        settings.setMerged(merged);
        settings.bar().setMode(BarMode.NONE);
        settings.frames().add(new Frame(List.of("<#FFDF25><b>FLIP FX</b>", "<fx:typewriter:60><white>typed row",
                last), 60_000L));
        PacketBoard board = board();
        UUID uuid = UUID.randomUUID();
        Drive drive = new Drive(board, settings, online(viewer(named(uuid), -5.0D, 0.0F)));
        Field rowsField = PacketBoard.class.getDeclaredField("rows");
        rowsField.setAccessible(true);
        Field sentField = PacketBoard.class.getDeclaredField("sentText");
        sentField.setAccessible(true);
        List<String> seen = new ArrayList<>();
        for (long until = TICK; until <= 1_500L; until += TICK) {
            drive.run(until);
            Map<Integer, String> sent = ((Map<UUID, Map<Integer, String>>) sentField.get(board)).get(uuid);
            String own = sent == null ? null : sent.get(0);
            seen.add(own != null ? plain(TextFormat.parse(own))
                    : plain(((List<PacketDisplay>) rowsField.get(board)).getFirst().text()));
        }
        return seen;
    }

    private static void typesOnlyTheMarkedRow(List<String> seen) {
        for (String text : seen) {
            assertFalse(text.contains("<fx:"), text);
            String[] rows = text.split("\n", -1);
            assertEquals(3, rows.length, text);
            assertEquals("FLIP FX", rows[0]);
            assertEquals("plain row", rows[2]);
        }
        assertTrue(seen.stream().map(text -> text.split("\n")[1])
                .anyMatch(row -> row.startsWith("typ") && !row.startsWith("typed row")), seen.toString());
        assertTrue(seen.getLast().split("\n")[1].startsWith("typed row"), seen.getLast());
    }

    @Test
    void flipBoardTypesOnlyItsInlineRow() throws Exception {
        typesOnlyTheMarkedRow(typedRows(TransitionType.FLIP, false));
    }

    @Test
    void blockTypesOnlyItsInlineRow() throws Exception {
        typesOnlyTheMarkedRow(typedRows(TransitionType.NONE, false));
    }

    @Test
    void mergedBlockTypesOnlyItsInlineRow() throws Exception {
        typesOnlyTheMarkedRow(typedRows(TransitionType.NONE, true));
    }

    @Test
    void placeholderRowsKeepTheEffectOfTheirNeighbour() throws Exception {
        typesOnlyTheMarkedRow(typedRows(TransitionType.NONE, true, "<gray>%player% row"));
        typesOnlyTheMarkedRow(typedRows(TransitionType.FLIP, false, "<gray>%player% row"));
    }

    @SuppressWarnings("unchecked")
    private List<String> flipTyped(boolean perLine) throws Exception {
        AnimationSettings settings = new AnimationSettings("fx");
        settings.setTransition(TransitionType.FLIP);
        settings.setTransitionMillis(400L);
        settings.setPerLine(perLine);
        settings.setTextEffect(TextEffect.defaults(TextEffect.Type.TYPEWRITER));
        settings.bar().setMode(BarMode.NONE);
        settings.frames().add(new Frame(List.of("<white>first page", "<gray>second row"), 60_000L));
        PacketBoard board = board();
        UUID uuid = UUID.randomUUID();
        Drive drive = new Drive(board, settings, online(viewer(named(uuid), -5.0D, 0.0F)));
        Field rowsField = PacketBoard.class.getDeclaredField("rows");
        rowsField.setAccessible(true);
        Field sentField = PacketBoard.class.getDeclaredField("sentText");
        sentField.setAccessible(true);
        List<String> seen = new ArrayList<>();
        for (long until = TICK; until <= 1_500L; until += TICK) {
            drive.run(until);
            Map<Integer, String> sent = ((Map<UUID, Map<Integer, String>>) sentField.get(board)).get(uuid);
            List<PacketDisplay> rows = (List<PacketDisplay>) rowsField.get(board);
            StringBuilder out = new StringBuilder();
            for (int row = 0; row < rows.size(); row++) {
                String own = sent == null ? null : sent.get(row);
                if (row > 0) out.append('|');
                out.append(own != null ? plain(TextFormat.parse(own)) : plain(rows.get(row).text()));
            }
            seen.add(out.toString());
        }
        return seen;
    }

    @Test
    void textEffectsTypeOnFlipBoards() throws Exception {
        for (boolean perLine : new boolean[]{false, true}) {
            List<String> seen = flipTyped(perLine);
            assertTrue(seen.stream().anyMatch(text -> !text.contains("first page")), perLine + " " + seen);
            assertTrue(seen.getLast().contains("first page") && seen.getLast().contains("second row"),
                    perLine + " " + seen.getLast());
        }
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    private static List<TextColor> colours(Component component) {
        List<TextColor> out = new ArrayList<>();
        walk(component, Style.empty(), out);
        return out;
    }

    private static void walk(Component node, Style inherited, List<TextColor> out) {
        Style style = node.style().merge(inherited, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (node instanceof TextComponent text) {
            for (int i = 0; i < text.content().codePointCount(0, text.content().length()); i++) out.add(style.color());
        }
        for (Component child : node.children()) walk(child, style, out);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, BitSet> stale(PacketBoard board) throws ReflectiveOperationException {
        Field field = PacketBoard.class.getDeclaredField("stale");
        field.setAccessible(true);
        return (Map<UUID, BitSet>) field.get(board);
    }
}
