package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import dev.luis.asyncDisplay.interact.Plane;
import dev.luis.asyncDisplay.life.LifeEngine;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.menu.MenuFold;
import dev.luis.asyncDisplay.npc.IdlePool;
import dev.luis.asyncDisplay.life.TextWidth;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.profile.Morph;
import dev.luis.asyncDisplay.profile.ProfileLayout;
import dev.luis.asyncDisplay.profile.ProfileFlow;
import dev.luis.asyncDisplay.profile.ProfileSettings;
import dev.luis.asyncDisplay.profile.ProfileText;
import dev.luis.asyncDisplay.profile.RowGeometry;
import dev.luis.asyncDisplay.profile.RowTargets;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

final class ProfileBoards {

    private static final long TICK_MILLIS = 50L;
    private static final int POP_TICKS = 2;
    private static final long REFRESH_MILLIS = 1000L;
    private static final byte FIXED = 0;
    private static final byte VERTICAL = 1;
    private static final double BACK_PADDING = 0.08D;
    private static final double FLOOR_SEARCH = 16.0D;

    record Board(Pages pages, DisplayStyle style, Location origin, double halfPixels, double pixelWidth,
                 PacketBoard paper) {
    }

    private record Hot(String name, Component lit) {
    }

    private static final class Rows {
        private volatile int page = -1;
        private volatile Map<Integer, Hot> hot = Map.of();
        private long at;
    }

    private static final class View {
        private final Player player;
        private String board;
        private int row = -1;
        private int page = -1;
        private volatile String hotName;
        private final Map<String, Rows> rows = new HashMap<>();
        private RowPop pop;
        private PacketBoard covered;
        private ProfileFlow flow;
        private ProfileFlow.Phase seen = ProfileFlow.Phase.DONE;
        private volatile List<String> lines;
        private volatile double floor = Double.NaN;
        private volatile boolean skinReady;
        private volatile String skin;
        private ProfileLayout layout;
        private float yaw;
        private Location at;
        private ProfileMorph morph;
        private int clicked;
        private HitBox hit;
        private boolean backHot;
        private String npc;
        private long clickedAt;

        private View(Player player) {
            this.player = player;
        }
    }

    private final Plugin plugin;
    private final Outbox wire;
    private final ObjectStore store;
    private final LifeEngine life;
    private final ProfileSettings config;
    private final double lineHeight;
    private final double center;
    private final int moveTicks;
    private final Map<Integer, String> targets;
    private final Map<Integer, Integer> glyphs;
    private final SkinService skins;
    private final NpcEngine npcs;
    private final Map<UUID, View> views = new HashMap<>();
    private final Map<String, Board> boards = new HashMap<>();

    ProfileBoards(Plugin plugin, Outbox wire, ObjectStore store, LifeEngine life, ProfileSettings config,
                  double lineHeight, double center, int moveTicks, Map<Integer, String> targets,
                  Map<Integer, Integer> glyphs, SkinService skins, NpcEngine npcs) {
        this.plugin = plugin;
        this.wire = wire;
        this.store = store;
        this.life = life;
        this.config = config;
        this.lineHeight = lineHeight;
        this.center = center;
        this.moveTicks = moveTicks;
        this.targets = targets;
        this.glyphs = glyphs;
        this.skins = skins;
        this.npcs = npcs;
    }

    synchronized void sync(String name, Board board, Map<UUID, Viewer> snapshot, Predicate<UUID> sees,
                           ToIntFunction<UUID> page, long now) {
        ProfileSettings settings = config;
        if (!settings.enabled()) {
            remove(name);
            return;
        }
        boards.put(name, board);
        Set<UUID> present = new HashSet<>();
        for (Viewer viewer : snapshot.values()) {
            UUID uuid = viewer.player().getUniqueId();
            if (!sees.test(uuid)) continue;
            View view = views.get(uuid);
            if (view != null && view.flow != null && !name.equals(view.board)) continue;
            if (view == null) {
                if (!aimed(viewer, board, settings)) continue;
                view = views.computeIfAbsent(uuid, ignored -> new View(viewer.player()));
            }
            present.add(uuid);
            if (view.flow != null) profile(view, viewer, board, settings, now);
            else list(view, viewer, board, settings, name, page.applyAsInt(uuid), now);
        }
        for (View view : views.values()) {
            if (!name.equals(view.board) || present.contains(view.player.getUniqueId())) continue;
            if (view.flow != null) finish(view, settings);
            else {
                unhover(view);
                drop(view);
            }
        }
    }

    private boolean aimed(Viewer viewer, Board board, ProfileSettings settings) {
        return plane(viewer, board, settings.reach()) != null;
    }

    private Plane plane(Viewer viewer, Board board, double reach) {
        Location eye = viewer.eye();
        if (eye.getWorld() != board.origin().getWorld()) return null;
        Plane plane = Plane.hit(eye.getDirection(), board.origin().toVector().subtract(eye.toVector()),
                board.style().billboard(), board.origin().getYaw());
        if (plane == null || plane.distance() <= 0.0D || plane.distance() > reach || plane.distance() > viewer.sight()) {
            return null;
        }
        return plane;
    }

    private void list(View view, Viewer viewer, Board board, ProfileSettings settings, String name, int shown,
                      long now) {
        Plane plane = plane(viewer, board, settings.reach());
        int row = -1;
        Hot hot = null;
        if (plane != null) {
            Rows rows = rows(view, board, name, shown, now);
            double scale = board.style().scale();
            row = RowGeometry.row(plane.x(), plane.y(), board.pages().page(shown, false).size(), lineHeight, center,
                    scale, board.halfPixels() * board.pixelWidth());
            if (row >= 0) hot = rows.hot.get(row);
        }
        if (!name.equals(view.board)) {
            if (hot == null) return;
            drop(view);
            view.board = name;
        }
        hover(view, board, settings, shown, row, hot);
    }

    private Rows rows(View view, Board board, String name, int shown, long now) {
        Rows rows = view.rows.computeIfAbsent(name, ignored -> new Rows());
        if (rows.page != shown) {
            rows.page = shown;
            rows.hot = Map.of();
            rows.at = 0L;
        }
        if (now - rows.at >= REFRESH_MILLIS) {
            rows.at = now;
            request(view.player, board, shown, rows);
        }
        return rows;
    }

    private void request(Player player, Board board, int shown, Rows rows) {
        List<String> lines = board.pages().page(shown, false);
        RowTargets targets = board.pages().targets(shown);
        player.getScheduler().run(plugin, task -> {
            if (!player.isOnline()) return;
            RowTint.Mark mark = new RowTint.Mark(TextColor.fromHexString(config.hoverColor()), config.hoverBold(),
                    config.hoverPrefix(), config.hoverSuffix());
            Map<Integer, Hot> hot = new HashMap<>();
            for (int row = 0; row < lines.size(); row++) {
                String target = targets.at(row);
                if (target == null) continue;
                String name = Placeholders.apply(player, target).trim();
                if (!ProfileText.usable(name, config.unusable())) continue;
                Component text = TextFormat.parse(Placeholders.apply(player, lines.get(row)));
                hot.put(row, new Hot(name, RowTint.tint(text, 0, mark)));
                if (config.npcRig()) npcs.prepare(SkinSource.parse(name));
            }
            if (rows.page == shown) rows.hot = hot;
        }, null);
    }

    private void hover(View view, Board board, ProfileSettings settings, int shown, int row, Hot hot) {
        view.row = hot == null ? -1 : row;
        view.page = shown;
        view.hotName = hot == null ? null : hot.name();
        RowPop pop = view.pop;
        if (pop != null && (hot == null || pop.row != row || pop.page != shown || pop.paper != board.paper())) {
            destroy(view, pop);
            if (hot == null || pop.paper != board.paper()) pop.paper.blank(view.player, Set.of(), wire::add);
            view.pop = pop = null;
        }
        if (hot == null) return;
        if (pop == null) {
            view.pop = spawn(view, board, settings, shown, row, hot.lit());
            sound(view.player, settings.hoverSound(), board.origin());
        } else {
            if (!hot.lit().equals(pop.display.text())) {
                pop.display.text(hot.lit());
                wire.add(view.player, pop.display.textPacket(hot.lit()));
            }
            if (!pop.grown) {
                pop.grown = true;
                resize(view, pop, 1.0F, POP_TICKS, MenuFold.IDENTITY);
            }
        }
        board.paper().blank(view.player, Set.of(row), wire::add);
    }

    private RowPop spawn(View view, Board board, ProfileSettings settings, int shown, int row, Component text) {
        double scale = board.style().scale();
        double factor = settings.hoverScale();
        int rows = board.pages().page(shown, false).size();
        Vector3f restAt = new Vector3f(0.0F,
                (float) RowGeometry.popY(row, rows, lineHeight, center, scale, 1.0D), 0.0F);
        Vector3f grownAt = new Vector3f(0.0F,
                (float) RowGeometry.popY(row, rows, lineHeight, center, scale, factor), 0.0F);
        Vector3f restSize = new Vector3f((float) scale, (float) scale, (float) scale);
        float big = (float) (scale * factor);
        PacketDisplay display = display(view, board.style(), board.origin());
        display.rotation(MenuFold.IDENTITY, MenuFold.IDENTITY);
        display.translation(restAt);
        display.scale(restSize);
        display.text(text);
        wire.add(view.player, display.spawnPacket());
        wire.add(view.player, display.metadataPacket());
        return new RowPop(display, board.paper(), shown, row, restAt, restSize, grownAt, new Vector3f(big, big, big));
    }

    private void resize(View view, RowPop pop, float grown, int ticks, Quaternion4f turn) {
        wire.add(view.player, pop.display.placedPacket(between(pop.restAt, pop.grownAt, grown),
                between(pop.restSize, pop.grownSize, grown), turn, 0, ticks, null));
    }

    private static Vector3f between(Vector3f from, Vector3f to, float part) {
        return new Vector3f(from.x + (to.x - from.x) * part, from.y + (to.y - from.y) * part,
                from.z + (to.z - from.z) * part);
    }

    private void destroy(View view, RowPop pop) {
        wire.add(view.player, new WrapperPlayServerDestroyEntities(pop.display.entityId()));
    }

    private void drop(View view) {
        if (view.pop == null) return;
        destroy(view, view.pop);
        view.pop.paper.blank(view.player, Set.of(), wire::add);
        view.pop = null;
    }

    private void uncover(View view) {
        if (view.covered == null) return;
        view.covered.cover(view.player, false, wire::add);
        view.covered = null;
    }

    private void unhover(View view) {
        view.row = -1;
        view.page = -1;
        view.hotName = null;
    }

    private void profile(View view, Viewer viewer, Board board, ProfileSettings settings, long now) {
        ProfileFlow flow = view.flow;
        Plane plane = view.morph == null ? plane(viewer, board, settings.reach()) : cardPlane(view, viewer, settings);
        Location eye = viewer.eye();
        double leave = settings.leaveDistance();
        boolean near = eye.getWorld() == board.origin().getWorld() && eye.distanceSquared(board.origin()) <= leave * leave;
        boolean looking = plane != null;
        boolean loaded = view.lines != null && view.skinReady && !Double.isNaN(view.floor);
        ProfileFlow.Phase phase = flow.advance(now, loaded, looking, near, settings.timeoutMillis());
        view.covered = board.paper();
        if (phase != view.seen) {
            view.seen = phase;
            enter(view, viewer, board, settings, phase);
        }
        if (phase == ProfileFlow.Phase.DONE) {
            finish(view, settings);
            return;
        }
        int tick = (int) ((now - flow.phaseAt() + TICK_MILLIS / 2L) / TICK_MILLIS);
        boolean hidden = hides(view, phase, tick);
        board.paper().cover(view.player, hidden, wire::add);
        if (hidden) board.paper().blank(view.player, Set.of(), wire::add);
        animate(view, settings, tick);
        if (phase == ProfileFlow.Phase.OPEN) hoverBack(view, viewer, board, settings, plane);
    }

    private void enter(View view, Viewer viewer, Board board, ProfileSettings settings, ProfileFlow.Phase phase) {
        switch (phase) {
            case PROFILE_IN -> {
                spawnMorph(view, board, settings);
                spawnNpc(view, board, settings);
                if (view.pop != null) destroy(view, view.pop);
                view.pop = null;
            }
            case OPEN -> {
                IdlePool emotes = IdlePool.of(settings.npcEmotes());
                if (view.npc != null && emotes != null) {
                    npcs.emote(view.npc, view.player.getUniqueId(),
                            List.of(emotes.pick(ThreadLocalRandom.current().nextDouble())));
                }
            }
            case PROFILE_OUT -> {
                view.backHot = false;
                removeHit(view);
            }
            default -> {
            }
        }
    }

    private void spawnMorph(View view, Board board, ProfileSettings settings) {
        List<String> raw = new ArrayList<>(view.lines == null ? List.of(settings.empty()) : view.lines);
        raw.add("");
        raw.add(settings.backText());
        List<Component> card = raw.stream().map(TextFormat::parse).toList();
        double widest = 0.0D;
        for (Component line : card) widest = Math.max(widest, width(line));
        Location origin = board.origin();
        double scale = board.style().scale();
        double pixel = board.pixelWidth();
        double floor = Double.isNaN(view.floor) ? origin.getY() : view.floor;
        List<Component> shown = RowTint.lines(board.paper().shown(view.player.getUniqueId()));
        ProfileLayout layout = ProfileLayout.of(settings.layout(), card.size(), widest,
                width(card.get(card.size() - 1)), pixel, lineHeight, scale, settings.textScale(), settings.npcScale(),
                settings.sideGap(), settings.bottomGap(), settings.npcGap(), floor - origin.getY(),
                shown.size() * lineHeight * scale);
        view.layout = layout;
        view.yaw = origin.getYaw();
        view.at = beside(origin, view.yaw, layout.cardAcross(), layout.cardBottom());

        int longest = 0;
        for (Component line : shown) longest = Math.max(longest, width(line));
        byte flags = board.style().textFlags();
        int side = (flags & PacketDisplay.FLAG_ALIGN_LEFT) != 0 ? -1
                : (flags & PacketDisplay.FLAG_ALIGN_RIGHT) != 0 ? 1 : 0;
        List<ProfileMorph.Line> list = new ArrayList<>(shown.size());
        for (int i = 0; i < shown.size(); i++) {
            int wide = width(shown.get(i));
            list.add(wide == 0 ? null : line(shown.get(i), side * (longest - wide) / 2.0D * pixel * scale,
                    (shown.size() - 1 - i) * lineHeight * scale, scale));
        }
        int clicked = Math.max(0, Math.min(view.clicked, shown.size() - 1));
        ProfileMorph.Line row = list.get(clicked) != null ? list.get(clicked)
                : line(Component.text(view.flow.name()), 0.0D, (shown.size() - 1 - clicked) * lineHeight * scale,
                scale);
        RowPop pop = view.pop;
        ProfileMorph.Line lit = pop == null ? row : new ProfileMorph.Line(pop.display.text(),
                new ProfileMorph.Pose(pop.grownAt, pop.grownSize));

        double size = layout.cardScale();
        boolean aligned = layout.cardAcross() != 0.0D;
        List<ProfileMorph.Line> rows = new ArrayList<>(card.size());
        for (int i = 0; i < card.size(); i++) {
            Component text = card.get(i);
            int wide = width(text);
            if (wide == 0 && i == 0) {
                text = Component.text(view.flow.name());
                wide = width(text);
            }
            double across = aligned ? (wide * pixel * size - layout.cardWidth()) / 2.0D : 0.0D;
            rows.add(wide == 0 ? null : line(text, across, (card.size() - 1 - i) * lineHeight * size, size));
        }
        DisplayStyle upright = board.style().with(VERTICAL, (float) size);
        view.morph = new ProfileMorph(view.player, wire, settings.morph(), at -> display(view, board.style(), at),
                at -> display(view, upright, at), origin, view.at, list, clicked, lit, row, rows,
                (float) (lineHeight * scale), (float) (lineHeight * size));
        view.flow.lasts((view.morph.total() + ProfileMorph.LEAD_TICKS + 1) * TICK_MILLIS);
    }

    private int width(Component text) {
        int widest = 0;
        for (int pixels : TextWidth.lines(text, glyphs)) widest = Math.max(widest, pixels);
        return widest;
    }

    private static ProfileMorph.Line line(Component text, double across, double up, double scale) {
        float size = (float) scale;
        return new ProfileMorph.Line(text, new ProfileMorph.Pose(new Vector3f((float) across, (float) up, 0.0F),
                new Vector3f(size, size, size)));
    }

    private static Location beside(Location origin, float yaw, double across, double up) {
        double turn = Math.toRadians(yaw);
        Location at = origin.clone().add(Math.cos(turn) * across, up, Math.sin(turn) * across);
        at.setYaw(yaw);
        at.setPitch(0.0F);
        return at;
    }

    private static boolean hides(View view, ProfileFlow.Phase phase, int tick) {
        return switch (phase) {
            case PROFILE_IN -> tick >= ProfileMorph.LEAD_TICKS;
            case OPEN -> true;
            case PROFILE_OUT -> view.morph != null && tick <= view.morph.total();
            default -> false;
        };
    }

    private void animate(View view, ProfileSettings settings, int tick) {
        ProfileFlow.Phase phase = view.flow.phase();
        if (view.morph == null || phase == ProfileFlow.Phase.OPEN) return;
        boolean closing = phase == ProfileFlow.Phase.PROFILE_OUT;
        if (closing) view.morph.close(tick);
        else view.morph.open(tick);
        if (view.npc == null || !settings.npcGrow()) return;
        Morph.Cue cue = settings.morph().npc();
        if (closing) {
            if (tick >= cue.reversed(view.morph.total()).delay()) npcs.size(view.npc, 0.0F, cue.duration());
        } else if (tick >= cue.delay() + ProfileMorph.LEAD_TICKS) {
            npcs.size(view.npc, 1.0F, cue.duration());
        }
    }

    private PacketDisplay display(View view, DisplayStyle style, Location at) {
        PacketDisplay display = new PacketDisplay(at);
        display.owner(view.board);
        style.applyTo(display);
        display.twin(false);
        display.moveDuration(moveTicks);
        display.interpolation(0, 0);
        display.backgroundArgb(0);
        display.textFlags((byte) (display.textFlags() & ~PacketDisplay.FLAG_DEFAULT_BACKGROUND));
        return display;
    }

    private Plane cardPlane(View view, Viewer viewer, ProfileSettings settings) {
        Location eye = viewer.eye();
        if (eye.getWorld() != view.at.getWorld()) return null;
        Plane plane = Plane.hit(eye.getDirection(), view.at.toVector().subtract(eye.toVector()), FIXED,
                eye.getYaw() + 180.0F);
        if (plane == null || plane.distance() <= 0.0D || plane.distance() > settings.reach()
                || plane.distance() > viewer.sight()) return null;
        return plane;
    }

    private void spawnNpc(View view, Board board, ProfileSettings settings) {
        UUID uuid = view.player.getUniqueId();
        String name = settings.npcPrefix() + uuid.toString().substring(0, 8);
        double floor = Double.isNaN(view.floor) ? board.origin().getY() : view.floor;
        Location at = beside(board.origin(), view.yaw, view.layout.npcAcross(), floor - board.origin().getY());
        if (settings.npcGrow()) npcs.size(name, 0.0F, 0);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("id", UUID.randomUUID().toString());
        yaml.set("type", "NPC");
        yaml.set("entity", "minecraft:player");
        yaml.set("position.world", at.getWorld().getName());
        yaml.set("position.x", at.getX());
        yaml.set("position.y", at.getY());
        yaml.set("position.z", at.getZ());
        yaml.set("position.yaw", (double) view.yaw);
        yaml.set("position.pitch", 0.0D);
        yaml.set("name", List.of());
        yaml.set("style.scale", settings.npcScale());
        yaml.set("style.view-distance", Math.max(16.0D, settings.leaveDistance() * 2.0D));
        yaml.set("skin", view.skin);
        yaml.set("rig.enabled", settings.npcRig());
        yaml.set("look.enabled", true);
        yaml.set("look.radius", settings.npcLookRadius());
        yaml.set("look.mode", "BODY");
        ApiHooks.audience(name, List.of(uuid));
        if (store.putTemporary(name, yaml.saveToString()) == ObjectStore.Result.OK) view.npc = name;
        else ApiHooks.forget(name);
    }

    private void removeNpc(View view) {
        if (view.npc == null) return;
        store.removeTemporary(view.npc);
        npcs.unsize(view.npc);
        ApiHooks.forget(view.npc);
        view.npc = null;
    }

    private void destroyMorph(View view) {
        removeHit(view);
        if (view.morph != null) view.morph.destroy();
        view.morph = null;
    }

    private void removeHit(View view) {
        if (view.hit == null) return;
        view.hit.remove(wire);
        view.hit = null;
    }

    private void hoverBack(View view, Viewer viewer, Board board, ProfileSettings settings, Plane plane) {
        if (view.morph == null) return;
        ProfileLayout layout = view.layout;
        Location at = beside(view.at, viewer.eye().getYaw() + 180.0F,
                layout.backLeft() + layout.backWidth() / 2.0D - layout.cardAcross(), 0.0D);
        if (view.hit == null) view.hit = new HitBox(targets, view.board);
        view.hit.sync(Map.of(view.player.getUniqueId(), view.player), at.getX(), at.getY(), at.getZ(),
                (float) (layout.backWidth() + 2.0D * BACK_PADDING), (float) (layout.lineHeight() + BACK_PADDING),
                wire);
        boolean hit = plane != null && view.layout.onBack(plane.x(), plane.y(), BACK_PADDING);
        if (hit == view.backHot) return;
        view.backHot = hit;
        view.morph.light(!hit ? null : RowTint.tint(view.morph.backText(), 0,
                TextColor.fromHexString(settings.backHoverColor())));
        if (hit) sound(view.player, settings.hoverSound(), board.origin());
    }

    private void finish(View view, ProfileSettings settings) {
        removeNpc(view);
        destroyMorph(view);
        uncover(view);
        if (view.flow != null) life.hide(view.board, view.player.getUniqueId(), false);
        drop(view);
        view.flow = null;
        view.seen = ProfileFlow.Phase.DONE;
        view.backHot = false;
        view.lines = null;
        view.floor = Double.NaN;
        view.skinReady = false;
        unhover(view);
    }

    synchronized boolean click(Player player) {
        View view = views.get(player.getUniqueId());
        if (view == null) return false;
        ProfileSettings settings = config;
        Board board = boards.get(view.board);
        if (board == null) return false;
        long now = System.currentTimeMillis();
        if (view.flow != null) {
            if (now - view.clickedAt < settings.cooldownMillis()) return true;
            view.clickedAt = now;
            if (view.backHot && view.flow.back(now)) sound(player, settings.clickSound(), board.origin());
            return true;
        }
        String name = view.hotName;
        if (name == null || view.row < 0) return false;
        if (now - view.clickedAt < settings.cooldownMillis()) return true;
        view.clickedAt = now;
        open(view, board, settings, name, now);
        return true;
    }

    private void open(View view, Board board, ProfileSettings settings, String name, long now) {
        sound(view.player, settings.clickSound(), board.origin());
        view.clicked = view.row;
        view.flow = new ProfileFlow(view.board, name, view.page, now, TICK_MILLIS);
        view.seen = ProfileFlow.Phase.LIST_OUT;
        view.lines = null;
        view.floor = Double.NaN;
        view.skinReady = false;
        view.hotName = null;
        life.hide(view.board, view.player.getUniqueId(), true);
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            List<String> resolved = resolve(name, settings);
            if (view.flow != null && view.flow.name().equals(name)) view.lines = resolved;
        });
        Location under = board.origin().clone();
        plugin.getServer().getRegionScheduler().run(plugin, under, task -> {
            RayTraceResult ground = under.getWorld().rayTraceBlocks(under, new Vector(0.0D, -1.0D, 0.0D),
                    FLOOR_SEARCH, FluidCollisionMode.NEVER, true);
            view.floor = ground == null ? under.getY() : ground.getHitPosition().getY();
        });
        load(view, view.flow, name, settings.npcFallbackSkin());
    }

    private void load(View view, ProfileFlow flow, String skin, String fallback) {
        view.skin = skin;
        SkinSource source = SkinSource.parse(skin);
        if (source == null || !source.loadable()) {
            view.skinReady = true;
            return;
        }
        skins.quietly(source, found -> {
            if (view.flow != flow) return;
            if (found || skin.equals(fallback)) view.skinReady = true;
            else load(view, flow, fallback, fallback);
        });
    }

    private static List<String> resolve(String name, ProfileSettings settings) {
        OfflinePlayer owner = Bukkit.getOfflinePlayerIfCached(name);
        if (owner == null) owner = Bukkit.getOfflinePlayer(name);
        OfflinePlayer target = owner;
        return ProfileText.lines(settings.lines(), name, token -> PlaceholderAPI.setPlaceholders(target, token),
                settings.empty());
    }

    synchronized boolean open(UUID uuid) {
        View view = views.get(uuid);
        return view != null && view.flow != null;
    }

    boolean aimed(UUID uuid) {
        View view = views.get(uuid);
        return view != null && (view.flow != null ? view.backHot : view.hotName != null);
    }

    synchronized void remove(String name) {
        boards.remove(name);
        ProfileSettings settings = config;
        for (View view : views.values()) {
            if (!name.equals(view.board)) continue;
            if (view.flow != null) finish(view, settings);
            else {
                unhover(view);
                drop(view);
            }
        }
    }

    synchronized void forget(UUID uuid) {
        View view = views.remove(uuid);
        if (view == null) return;
        removeNpc(view);
        destroyMorph(view);
        drop(view);
        uncover(view);
    }

    synchronized void shutdown() {
        for (View view : views.values()) {
            removeNpc(view);
            destroyMorph(view);
            drop(view);
        }
        views.clear();
        boards.clear();
    }

    private void sound(Player player, String raw, Location at) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("none")) return;
        String[] parts = raw.trim().split("\\s+");
        float volume = parts.length > 1 ? number(parts[1]) : 1.0F;
        float pitch = parts.length > 2 ? number(parts[2]) : 1.0F;
        Location where = at.clone();
        player.getScheduler().run(plugin, task -> {
            if (player.isOnline()) player.playSound(where, parts[0], volume, pitch);
        }, null);
    }

    private static float number(String raw) {
        try {
            return Float.parseFloat(raw);
        } catch (NumberFormatException exception) {
            return 1.0F;
        }
    }
}
