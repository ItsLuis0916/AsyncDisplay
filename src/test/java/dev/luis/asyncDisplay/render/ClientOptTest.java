package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.AnimationState;
import dev.luis.asyncDisplay.animation.BarMode;
import dev.luis.asyncDisplay.animation.BoardRenderer;
import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.animation.TransitionType;
import dev.luis.asyncDisplay.life.Overlay;
import dev.luis.asyncDisplay.model.Lod;
import dev.luis.asyncDisplay.rig.RigSettings;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientOptTest {

    private static final long TICK = 50L;
    private static final double LINE = 0.25D;

    private World world;

    @BeforeEach
    void setUp() {
        ViewCone.configure(shipped());
        TextEffect.configure(shipped());
        world = world();
    }

    @AfterEach
    void restore() {
        ViewCone.configure(shipped());
        TextEffect.configure(shipped());
        if (Perf.on()) Perf.stop(1L);
    }

    private static YamlConfiguration shipped() {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                ClientOptTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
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

    private Viewer viewer(Player player, double x, double z, float yaw) {
        return new Viewer(player, new Location(world, x, 64.0D, z, yaw, 0.0F), false);
    }

    private static Map<UUID, Viewer> online(Viewer... viewers) {
        Map<UUID, Viewer> online = new HashMap<>();
        for (Viewer viewer : viewers) online.put(viewer.player().getUniqueId(), viewer);
        return online;
    }

    private EntityBudget.Item item(String name, double x, double z, double size, int cost) {
        return new EntityBudget.Item(name, world, x, 64.0D, z, size, 128.0D, cost, cost, Double.MAX_VALUE);
    }

    private PacketBoard board(String name, double spacing) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("style: {billboard: FIXED, scale: 1.0, background: transparent}");
        PacketBoard board = new PacketBoard(null, name, new Location(world, 0.0D, 64.0D, 0.0D), false, spacing);
        board.style(DisplayStyle.read(config, 48.0F));
        board.metrics(Map.of(), LINE);
        return board;
    }

    private static DisplayStyle style(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return DisplayStyle.read(config, 48.0F);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object owner, String name) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(owner);
    }

    private static List<PacketDisplay> rows(PacketBoard board) throws ReflectiveOperationException {
        return field(board, "rows");
    }

    private static void watch(PacketBoard board, Map<UUID, Viewer> online) throws ReflectiveOperationException {
        Set<UUID> viewers = field(board, "viewers");
        viewers.addAll(online.keySet());
        board.sync(online, false);
    }

    @Test
    void budgetKeepsBigNearObjectsAndDropsSmallFarOrBehindOnesFirst() {
        EntityBudget budget = new EntityBudget(new EntityBudget.Rules(10, 4.0D, 0.35D, 0.3D, 0));
        UUID uuid = UUID.randomUUID();
        Map<UUID, Viewer> online = online(viewer(player(uuid), 0.0D, 0.0D, 0.0F));
        List<EntityBudget.Item> items = List.of(item("front", 0.0D, 10.0D, 2.0D, 6),
                item("far", 0.0D, 40.0D, 0.5D, 6), item("behind", 0.0D, -10.0D, 2.0D, 6),
                item("close", 0.0D, 3.0D, 1.0D, 2));
        budget.plan(online, items);
        assertTrue(budget.allows(uuid, "front"));
        assertTrue(budget.allows(uuid, "close"));
        assertFalse(budget.allows(uuid, "far"));
        assertFalse(budget.allows(uuid, "behind"));
        assertTrue(budget.allows(uuid, "unplanned"));

        EntityBudget roomy = new EntityBudget(new EntityBudget.Rules(14, 4.0D, 0.35D, 0.3D, 0));
        roomy.plan(online, items);
        assertTrue(roomy.allows(uuid, "behind"), "a near object behind still beats a tiny far one");
        assertFalse(roomy.allows(uuid, "far"));

        EntityBudget huge = new EntityBudget(new EntityBudget.Rules(100, 4.0D, 0.35D, 0.3D, 0));
        huge.plan(online, items);
        assertEquals(0, huge.rejected(uuid));

        UUID bedrock = UUID.randomUUID();
        budget.plan(Map.of(bedrock, new Viewer(player(bedrock), new Location(world, 0, 64, 0), true)), items);
        assertTrue(budget.allows(bedrock, "far"));
    }

    @Test
    void budgetBorderDoesNotFlickerAndRemovesShownObjectsGradually() {
        UUID uuid = UUID.randomUUID();
        Player player = player(uuid);
        List<EntityBudget.Item> pair = List.of(item("left", -1.0D, 10.0D, 1.0D, 6), item("right", 1.0D, 10.0D, 1.0D, 6));
        EntityBudget sticky = new EntityBudget(new EntityBudget.Rules(6, 4.0D, 0.35D, 0.3D, 0));
        EntityBudget plain = new EntityBudget(new EntityBudget.Rules(6, 4.0D, 0.35D, 0.0D, 0));
        for (EntityBudget budget : List.of(sticky, plain)) {
            budget.plan(online(viewer(player, -0.5D, 0.0D, 0.0F)), pair);
            assertTrue(budget.allows(uuid, "left"));
            budget.plan(online(viewer(player, 0.5D, 0.0D, 0.0F)), pair);
        }
        assertTrue(sticky.allows(uuid, "left"), "hysteresis keeps the shown object");
        assertFalse(sticky.allows(uuid, "right"));
        assertTrue(plain.allows(uuid, "right"), "without hysteresis it flips at the border");

        EntityBudget soft = new EntityBudget(new EntityBudget.Rules(12, 4.0D, 0.35D, 0.3D, 1));
        Map<UUID, Viewer> online = online(viewer(player, 0.0D, 0.0D, 0.0F));
        List<EntityBudget.Item> shown = new ArrayList<>(List.of(item("a", -2.0D, 10.0D, 1.0D, 4),
                item("b", 0.0D, 10.0D, 1.0D, 4), item("c", 2.0D, 10.0D, 1.0D, 4)));
        soft.plan(online, shown);
        assertEquals(0, soft.rejected(uuid));
        shown.add(item("big", 0.0D, 2.0D, 1.0D, 12));
        shown.add(item("new", 0.0D, 20.0D, 1.0D, 4));
        soft.plan(online, shown);
        assertFalse(soft.allows(uuid, "new"), "objects that were never shown are held back at once");
        assertEquals(2, soft.rejected(uuid));
        soft.plan(online, shown);
        assertEquals(3, soft.rejected(uuid));
        soft.plan(online, shown);
        assertEquals(4, soft.rejected(uuid));
    }

    @Test
    void boardsLeftOutOfTheBudgetAreNotSpawned() throws Exception {
        EntityBudget budget = new EntityBudget(new EntityBudget.Rules(1, 0.0D, 0.35D, 0.3D, 0));
        UUID uuid = UUID.randomUUID();
        Map<UUID, Viewer> online = online(viewer(player(uuid), 0.0D, -20.0D, 0.0F));
        PacketBoard kept = board("kept", 0.28D);
        PacketBoard dropped = board("dropped", 0.28D);
        kept.admit(viewer -> budget.allows(viewer, "kept"));
        dropped.admit(viewer -> budget.allows(viewer, "dropped"));
        budget.plan(online, List.of(item("kept", 0.0D, 0.0D, 2.0D, 1), item("dropped", 0.0D, 0.0D, 0.5D, 1)));
        kept.sync(online, true);
        dropped.sync(online, true);
        assertEquals(1, kept.viewerCount());
        assertEquals(0, dropped.viewerCount());
        assertFalse(dropped.wanted(online));
    }

    private static AnimationSettings tips(TransitionType type, double spacing, String... lines) {
        AnimationSettings settings = new AnimationSettings("tips");
        settings.setTransition(type);
        settings.setTransitionMillis(400L);
        settings.setRowDelayMillis(60L);
        settings.setRowSpacing(spacing);
        settings.bar().setMode(BarMode.NONE);
        settings.frames().add(new Frame(List.of(lines), 2_000L));
        settings.frames().add(new Frame(List.of(lines), 2_000L));
        return settings;
    }

    @Test
    void onlyBoardsWhoseLinesNeverMoveOnTheirOwnAreMerged() throws Exception {
        DisplayStyle clear = style("style: {background: transparent}");
        String[] lines = {"<b>TITLE", "<gray>first", "<white>second"};
        assertTrue(LineMerge.mergeable(tips(TransitionType.FLIP, LINE, lines), clear, LINE, 0.0D, raw -> 1));
        assertTrue(LineMerge.mergeable(tips(TransitionType.FLIP, 0.28D, lines), clear, LINE, 0.03D, raw -> 1));
        assertFalse(LineMerge.mergeable(tips(TransitionType.FLIP, 0.28D, lines), clear, LINE, 0.0D, raw -> 1));
        assertFalse(LineMerge.mergeable(tips(TransitionType.SLIDE, LINE, lines), clear, LINE, 0.0D, raw -> 1));
        assertFalse(LineMerge.mergeable(tips(TransitionType.BLINDS, LINE, lines), clear, LINE, 0.0D, raw -> 1));
        assertFalse(LineMerge.mergeable(tips(TransitionType.FLIP, LINE, lines),
                style("style: {background: '#80000000'}"), LINE, 0.0D, raw -> 1));
        assertFalse(LineMerge.mergeable(tips(TransitionType.FLIP, LINE, lines),
                style("style: {alignment: LEFT}"), LINE, 0.0D, raw -> 1));
        assertFalse(LineMerge.mergeable(tips(TransitionType.FLIP, LINE, lines), clear, LINE, 0.0D, raw -> 2));
        assertTrue(LineMerge.mergeable(tips(TransitionType.FLIP, LINE, "<fx:wave>moving", "still"), clear, LINE,
                0.0D, raw -> 1), "effects run per line inside the block");
        AnimationSettings effect = tips(TransitionType.FLIP, LINE, lines);
        effect.setTextEffect(TextEffect.defaults(TextEffect.Type.WAVE));
        assertTrue(LineMerge.mergeable(effect, clear, LINE, 0.0D, raw -> 1));
        AnimationSettings kept = tips(TransitionType.FLIP, LINE, lines);
        kept.setKeepUnchanged(true);
        assertFalse(LineMerge.mergeable(kept, clear, LINE, 0.0D, raw -> 1));
        AnimationSettings paged = tips(TransitionType.FLIP, LINE, lines);
        paged.interactive().setEnabled(true);
        assertFalse(LineMerge.mergeable(paged, clear, LINE, 0.0D, raw -> 1), "click zones per line stay split");
    }

    @Test
    void mergedBoardShowsTheSameTextAtTheSamePlace() throws Exception {
        String[] lines = {"<#FFE23B><b>TIPS", "<gray>first line", "<white>second line", "<white>third"};
        for (TransitionType type : List.of(TransitionType.FLIP, TransitionType.NONE)) {
            AnimationSettings split = tips(type, LINE, lines);
            AnimationSettings merged = tips(type, LINE, lines);
            merged.setPerLine(false);
            PacketBoard perLine = board("split", LINE);
            PacketBoard single = board("merged", LINE);
            BoardRenderer one = new BoardRenderer(() -> 1000L);
            BoardRenderer two = new BoardRenderer(() -> 1000L);
            AnimationState first = new AnimationState(split, 0L);
            AnimationState second = new AnimationState(merged, 0L);
            for (long now = 0L; now <= 1_000L; now += TICK) {
                first.advance(now);
                second.advance(now);
                one.render(perLine, split, first, now);
                two.render(single, merged, second, now);
            }
            assertEquals(lines.length, perLine.rowCount(), type.name());
            assertEquals(1, single.rowCount(), type.name());
            List<String> texts = new ArrayList<>();
            for (PacketDisplay row : rows(perLine)) texts.add(plain(row));
            assertEquals(String.join("\n", texts), plain(rows(single).getFirst()), type.name());
            float top = rows(perLine).getFirst().translation().getY();
            float bottom = rows(perLine).getLast().translation().getY();
            float block = rows(single).getFirst().translation().getY();
            assertEquals(bottom, block, 1.0E-5F, type.name());
            assertEquals(top, block + (lines.length - 1) * LINE, 1.0E-5F, type.name());
        }
    }

    @Test
    void mergedEffectBoardShowsEveryLineExactlyLikeTheSplitBoard() throws Exception {
        for (TextEffect.Type type : List.of(TextEffect.Type.TYPEWRITER, TextEffect.Type.WAVE, TextEffect.Type.SCRAMBLE)) {
            String[] lines = {"<#FFE23B><b>TIPS", "<gray>first line", "<white>second line"};
            AnimationSettings split = tips(TransitionType.FLIP, LINE, lines);
            AnimationSettings merged = tips(TransitionType.FLIP, LINE, lines);
            split.setTextEffect(TextEffect.defaults(type));
            merged.setTextEffect(TextEffect.defaults(type));
            merged.setPerLine(false);
            merged.setMerged(true);
            check(split, merged, lines.length, type.name());
        }
        String[] inline = {"<white>TITLE", "<fx:rainbow>colours", "<gray>plain"};
        AnimationSettings split = tips(TransitionType.NONE, LINE, inline);
        AnimationSettings merged = tips(TransitionType.NONE, LINE, inline);
        merged.setPerLine(false);
        merged.setMerged(true);
        check(split, merged, inline.length, "inline");
    }

    private void check(AnimationSettings split, AnimationSettings merged, int count, String label) throws Exception {
        PacketBoard perLine = board("split", LINE);
        PacketBoard single = board("merged", LINE);
        BoardRenderer one = new BoardRenderer(() -> 1000L);
        BoardRenderer two = new BoardRenderer(() -> 1000L);
        AnimationState first = new AnimationState(split, 0L);
        AnimationState second = new AnimationState(merged, 0L);
        first.advance(0L);
        second.advance(0L);
        one.render(perLine, split, first, 0L);
        two.render(single, merged, second, 0L);
        Viewer near = viewer(player(UUID.randomUUID()), 0.0D, -3.0D, 0.0F);
        for (PacketBoard board : List.of(perLine, single)) {
            watch(board, online(near));
            Map<UUID, Overlay> held = field(board, "overlays");
            held.put(near.player().getUniqueId(), new Overlay(1.0F, 0.0F, 0.0F, null, List.of(""), 0));
        }
        for (long now = TICK; now <= 1_500L; now += TICK) {
            first.advance(now);
            second.advance(now);
            one.render(perLine, split, first, now);
            two.render(single, merged, second, now);
            assertEquals(count, perLine.rowCount(), label);
            assertEquals(1, single.rowCount(), label);
            List<String> texts = new ArrayList<>();
            for (PacketDisplay row : rows(perLine)) texts.add(plain(row).isEmpty() ? " " : plain(row));
            assertEquals(String.join("\n", texts), plain(rows(single).getFirst()), label + " at " + now);
        }
    }

    private static String plain(PacketDisplay row) {
        return PlainTextComponentSerializer.plainText().serialize(row.text());
    }

    @Test
    void farTextKeepsTheTitleAndSwitchesWithHysteresis() throws Exception {
        TextLod lod = new TextLod(40.0D, 4.0D, 2, true);
        assertFalse(lod.far(39.0D * 39.0D, 1.0D, false));
        assertTrue(lod.far(41.0D * 41.0D, 1.0D, false));
        assertTrue(lod.far(37.0D * 37.0D, 1.0D, true), "stays far inside the hysteresis");
        assertFalse(lod.far(35.0D * 35.0D, 1.0D, true));
        assertFalse(lod.far(70.0D * 70.0D, 2.0D, false), "big text counts as near for longer");
        assertFalse(TextLod.OFF.far(1.0E9D, 1.0D, false));

        assertEquals("TITLE\nsub\n \n ", lod.shorten("TITLE\nsub\nthird\nfourth", raw -> 1));
        assertEquals("TITLE\nsub\n \n \n ", lod.shorten("TITLE\nsub\nwraps\nfourth", raw -> raw.equals("wraps") ? 2 : 1));
        assertEquals("TITLE\nsub", lod.shorten("TITLE\nsub", raw -> 1));

        PacketBoard board = board("lod", 0.28D);
        board.lod(lod);
        UUID uuid = UUID.randomUUID();
        Player player = player(uuid);
        board.sync(online(viewer(player, 0.0D, -41.0D, 0.0F)), true);
        assertEquals(1, board.viewerCount());
        assertTrue(board.far(uuid));
        board.sync(online(viewer(player, 0.0D, -37.0D, 0.0F)), true);
        assertTrue(board.far(uuid));
        board.sync(online(viewer(player, 0.0D, -35.0D, 0.0F)), true);
        assertFalse(board.far(uuid));
        board.sync(online(viewer(player, 0.0D, -39.0D, 0.0F)), true);
        assertFalse(board.far(uuid));
    }

    @Test
    void modelAndRigDetailDropEarlierWithoutFlickerAtTheBorder() {
        RigSettings rig = RigSettings.read(shipped(), "textures.minecraft.net");
        assertTrue(rig.far(17.0D * 17.0D, false));
        assertFalse(rig.far(15.0D * 15.0D, false));
        assertTrue(rig.far(14.0D * 14.0D, true));
        assertFalse(rig.far(12.5D * 12.5D, true));

        List<Lod.Level> levels = List.of(new Lod.Level(16.0D, 0.002D), new Lod.Level(28.0D, 0.01D),
                new Lod.Level(40.0D, 0.03D));
        float[] volumes = {1.0F, 0.02F, 0.005F, 0.001F};
        assertEquals(4, Lod.held(volumes, 15.0D, 128.0D, levels, 100, 0, 3.0D));
        assertEquals(4, Lod.held(volumes, 17.0D, 128.0D, levels, 100, 4, 3.0D), "inside the hysteresis");
        assertEquals(3, Lod.held(volumes, 17.0D, 128.0D, levels, 100, 0, 3.0D));
        assertEquals(3, Lod.held(volumes, 19.5D, 128.0D, levels, 100, 4, 3.0D));
        assertEquals(2, Lod.held(volumes, 31.5D, 128.0D, levels, 100, 4, 3.0D));
        assertEquals(1, Lod.held(volumes, 45.0D, 128.0D, levels, 100, 3, 3.0D));
        assertEquals(4, Lod.held(volumes, 14.0D, 128.0D, levels, 100, 1, 3.0D), "coming closer is immediate");
        assertEquals(0, Lod.held(volumes, 130.0D, 128.0D, levels, 100, 4, 3.0D));
    }

    @Test
    void viewConeKeepsWhatIsSeenALittleLonger() {
        Location eye = new Location(world, 0.0D, 64.0D, -20.0D, 80.0F, 0.0F);
        assertTrue(ViewCone.sees(eye, world, 0.0D, 64.0D, 0.0D, 0.0D, true));
        assertFalse(ViewCone.sees(eye, world, 0.0D, 64.0D, 0.0D, 0.0D, false));
        Location turned = new Location(world, 0.0D, 64.0D, -20.0D, 180.0F, 0.0F);
        assertFalse(ViewCone.sees(turned, world, 0.0D, 64.0D, 0.0D, 0.0D, true));
        assertTrue(ViewCone.sees(turned, world, 0.0D, 64.0D, 0.0D, 15.0D, false), "big objects reach into the cone");
        assertTrue(ViewCone.sees(new Location(world, 0.0D, 64.0D, -5.0D, 180.0F, 0.0F), world, 0.0D, 64.0D, 0.0D,
                0.0D, false), "close by always counts as seen");
        YamlConfiguration off = shipped();
        off.set("render.pause-behind.enabled", false);
        ViewCone.configure(off);
        assertTrue(ViewCone.sees(turned, world, 0.0D, 64.0D, 0.0D, 0.0D, false));
    }

    @Test
    void transformsBehindTheViewerWaitAndCatchUpSoftly() throws Exception {
        PacketBoard board = board("pause", 0.28D);
        board.ensureRows(2);
        board.pausable(true);
        UUID uuid = UUID.randomUUID();
        Player player = player(uuid);
        Map<UUID, Viewer> away = online(viewer(player, 0.0D, -20.0D, 180.0F));
        watch(board, away);
        for (int tick = 0; tick < 10; tick++) {
            board.setTransform(0, new Vector3f(0.0F, tick * 0.1F, 0.0F), new Vector3f(1.0F, 1.0F, 1.0F), 0, 2);
            board.setTransformAndOpacity(1, new Vector3f(0.0F, -tick * 0.1F, 0.0F), new Vector3f(1.0F, 1.0F, 1.0F),
                    0, 2, 200);
            board.flushStale(TextEffect.viewCos(), TextEffect.viewNear());
        }
        Map<UUID, BitSet> held = field(board, "held");
        assertEquals(2, held.get(uuid).cardinality(), "both rows wait instead of being sent");
        assertEquals(0.9F, rows(board).getFirst().translation().getY(), 1.0E-5F, "the latest pose is kept");
        assertEquals(ViewCone.resumeTicks(), 3);

        Method paused = PacketBoard.class.getDeclaredMethod("paused", Viewer.class);
        paused.setAccessible(true);
        assertTrue((boolean) paused.invoke(board, viewer(player, 0.0D, -20.0D, 80.0F)), "still away at 80 degrees");
        assertFalse((boolean) paused.invoke(board, viewer(player, 0.0D, -20.0D, 0.0F)), "looking at it resumes");
        assertFalse((boolean) paused.invoke(board, viewer(player, 0.0D, -20.0D, 80.0F)), "and keeps it until 85");
        assertTrue((boolean) paused.invoke(board, viewer(player, 0.0D, -20.0D, 120.0F)));
        assertFalse((boolean) paused.invoke(board, viewer(player, 0.0D, -4.0D, 180.0F)), "close by never pauses");
        board.pausable(false);
        assertTrue(held.isEmpty());
        assertFalse((boolean) paused.invoke(board, viewer(player, 0.0D, -20.0D, 180.0F)));
    }

    private static AnimationSettings folding(TransitionType type) {
        AnimationSettings settings = new AnimationSettings("fold");
        settings.setTransition(type);
        settings.setTransitionMillis(600L);
        settings.setRowDelayMillis(60L);
        settings.bar().setMode(BarMode.BAR);
        settings.bar().setRow(-1);
        settings.bar().setFollowFrameColor(true);
        settings.bar().setThickness(4.0D);
        String[] colors = {"<#85FF00>", "<#17FF8B>", "<#00C8E0>"};
        for (int page = 0; page < colors.length; page++) {
            settings.frames().add(new Frame(List.of("<#FFE23B><b>TIPS</b>", " ", colors[page] + "Command " + page,
                    "<white>line " + page + (page == 1 ? " with more words in it" : "")), 1_500L));
        }
        return settings;
    }

    @Test
    void foldCacheChangesNothingThatIsSent() throws Exception {
        Field duration = PacketDisplay.class.getDeclaredField("interpolationDuration");
        duration.setAccessible(true);
        for (TransitionType type : List.of(TransitionType.FLIP, TransitionType.CUBE, TransitionType.BLINDS,
                TransitionType.ROLL, TransitionType.PUSH)) {
            AnimationSettings settings = folding(type);
            PacketBoard cachedBoard = board("fold", 0.28D);
            PacketBoard freshBoard = board("fold", 0.28D);
            BoardRenderer cached = new BoardRenderer(() -> 1000L);
            BoardRenderer fresh = new BoardRenderer(() -> 1000L);
            fresh.cacheFolds(false);
            AnimationState one = new AnimationState(settings, 0L);
            AnimationState two = new AnimationState(settings, 0L);
            for (long now = 0L; now < 12_000L; now += TICK) {
                one.advance(now);
                two.advance(now);
                cached.render(cachedBoard, settings, one, now);
                fresh.render(freshBoard, settings, two, now);
                List<PacketDisplay> a = rows(cachedBoard);
                List<PacketDisplay> b = rows(freshBoard);
                assertEquals(b.size(), a.size());
                for (int i = 0; i < a.size(); i++) {
                    String at = type + " row " + i + " at " + now;
                    assertEquals(vector(b.get(i).translation()), vector(a.get(i).translation()), at);
                    assertEquals(vector(b.get(i).scale()), vector(a.get(i).scale()), at);
                    assertEquals(turn(b.get(i).leftRotation()), turn(a.get(i).leftRotation()), at);
                    assertEquals(plain(b.get(i)), plain(a.get(i)), at);
                    assertEquals(b.get(i).textOpacityValue(), a.get(i).textOpacityValue(), at);
                    assertEquals(duration.getInt(b.get(i)), duration.getInt(a.get(i)), at);
                }
            }
        }
    }

    private static String vector(Vector3f value) {
        return value.getX() + "," + value.getY() + "," + value.getZ();
    }

    private static String turn(Quaternion4f value) {
        return value == null ? "-" : value.getX() + "," + value.getY() + "," + value.getZ() + "," + value.getW();
    }
}
