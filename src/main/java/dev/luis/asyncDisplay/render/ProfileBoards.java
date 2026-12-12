package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import dev.luis.asyncDisplay.animation.Fold;
import dev.luis.asyncDisplay.interact.Plane;
import dev.luis.asyncDisplay.life.LifeEngine;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.menu.MenuFold;
import dev.luis.asyncDisplay.life.TextWidth;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.profile.ProfileLayout;
import dev.luis.asyncDisplay.profile.ProfileFlow;
import dev.luis.asyncDisplay.profile.ProfileSettings;
import dev.luis.asyncDisplay.profile.ProfileText;
import dev.luis.asyncDisplay.profile.RowGeometry;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

final class ProfileBoards {

    private static final long TICK_MILLIS = 50L;
    private static final double EDGE = Math.PI / 2.0D;
    private static final int EASE_FIRST_TICKS = 2;
    private static final int EASE_REST_TICKS = 3;
    private static final float EASE_FIRST = 0.64F;
    private static final long POP_MILLIS = (EASE_FIRST_TICKS + EASE_REST_TICKS + 1) * TICK_MILLIS;
    private static final byte FIXED = 0;
    private static final double BACK_PADDING = 0.08D;
    private static final double FLOOR_SEARCH = 16.0D;

    record Board(Pages pages, DisplayStyle style, Location origin, double halfPixels, double pixelWidth,
                 PacketBoard paper) {
    }

    private static final class View {
        private final Player player;
        private String board;
        private int row = -1;
        private int page = -1;
        private long checkedAt;
        private volatile String hotName;
        private volatile int hotRow = -1;
        private final List<RowPop> pops = new ArrayList<>();
        private volatile Component hotText;
        private PacketBoard covered;
        private boolean unflip;
        private ProfileFlow flow;
        private ProfileFlow.Phase seen = ProfileFlow.Phase.DONE;
        private volatile List<String> lines;
        private volatile double floor = Double.NaN;
        private volatile boolean skinReady;
        private ProfileLayout layout;
        private float yaw;
        private Location at;
        private PacketDisplay card;
        private Component text;
        private HitBox hit;
        private boolean backHot;
        private boolean turned;
        private String npc;
        private long clickedAt;
        private boolean flipIn;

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
    private final Map<UUID, View> views = new HashMap<>();
    private final Map<String, Board> boards = new HashMap<>();

    ProfileBoards(Plugin plugin, Outbox wire, ObjectStore store, LifeEngine life, ProfileSettings config,
                  double lineHeight, double center, int moveTicks, Map<Integer, String> targets,
                  Map<Integer, Integer> glyphs, SkinService skins) {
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
        if (plane != null) {
            List<String> lines = board.pages().page(shown, false);
            double scale = board.style().scale();
            row = RowGeometry.row(plane.x(), plane.y(), lines.size(), lineHeight, center, scale,
                    board.halfPixels() * board.pixelWidth());
            if (row >= 0 && board.pages().targets(shown).at(row) == null) row = -1;
        }
        if (row < 0) {
            if (!name.equals(view.board)) return;
            unhover(view);
        } else {
            if (!name.equals(view.board)) {
                unhover(view);
                drop(view);
                view.board = name;
            }
            if (row != view.row || shown != view.page) {
                unhover(view);
                view.row = row;
                view.page = shown;
                request(view, board, shown, row);
            } else if (view.hotName != null && now - view.checkedAt >= 1000L) {
                request(view, board, shown, row);
            }
        }
        animate(view, board, settings, shown, now);
    }

    private void request(View view, Board board, int shown, int row) {
        String target = board.pages().targets(shown).at(row);
        String line = board.pages().page(shown, false).get(row);
        Player player = view.player;
        view.checkedAt = System.currentTimeMillis();
        player.getScheduler().run(plugin, task -> {
            if (!player.isOnline()) return;
            String name = Placeholders.apply(player, target).trim();
            String text = Placeholders.apply(player, line);
            if (view.row != row || view.page != shown) return;
            boolean usable = ProfileText.usable(name, config.unusable());
            view.hotText = usable ? TextFormat.parse(text) : null;
            view.hotRow = row;
            view.hotName = usable ? name : null;
        }, null);
    }

    private void animate(View view, Board board, ProfileSettings settings, int shown, long now) {
        Component text = view.hotText;
        int wanted = view.hotName != null && text != null && view.hotRow == view.row ? view.row : -1;
        Component lit = wanted < 0 ? null : RowTint.tint(text, 0, new RowTint.Mark(
                TextColor.fromHexString(settings.hoverColor()), settings.hoverBold(), settings.hoverPrefix(),
                settings.hoverSuffix()));
        boolean found = false;
        Set<Integer> emptied = new HashSet<>();
        for (Iterator<RowPop> iterator = view.pops.iterator(); iterator.hasNext(); ) {
            RowPop pop = iterator.next();
            if (pop.paper != board.paper() || pop.page != shown) {
                destroy(view, pop);
                iterator.remove();
                continue;
            }
            boolean hovered = pop.row == wanted;
            if (!hovered && pop.goal < 0) {
                destroy(view, pop);
                iterator.remove();
                continue;
            }
            int goal = hovered ? 1 : 0;
            if (pop.goal != goal) ease(view, pop, goal, now);
            else if (!pop.eased && now - pop.goalAt >= EASE_FIRST_TICKS * TICK_MILLIS) finishEase(view, pop);
            if (hovered) {
                found = true;
                if (!lit.equals(pop.display.text())) {
                    pop.display.text(lit);
                    wire.add(view.player, pop.display.textPacket(lit));
                }
            } else if (now - pop.goalAt >= POP_MILLIS) {
                destroy(view, pop);
                iterator.remove();
                continue;
            }
            emptied.add(pop.row);
        }
        if (wanted >= 0 && !found) {
            view.pops.add(spawn(view, board, settings, shown, wanted, lit));
            emptied.add(wanted);
            sound(view.player, settings.hoverSound(), board.origin());
        }
        board.paper().blank(view.player, emptied, wire::add);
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

    private void ease(View view, RowPop pop, int goal, long now) {
        pop.goal = goal;
        pop.goalAt = now;
        pop.eased = false;
        resize(view, pop, goal == 1 ? EASE_FIRST : 1.0F - EASE_FIRST, EASE_FIRST_TICKS, MenuFold.IDENTITY);
    }

    private void finishEase(View view, RowPop pop) {
        pop.eased = true;
        resize(view, pop, pop.goal, EASE_REST_TICKS, MenuFold.IDENTITY);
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
        if (view.pops.isEmpty()) return;
        for (RowPop pop : view.pops) {
            destroy(view, pop);
            pop.paper.blank(view.player, Set.of(), wire::add);
        }
        view.pops.clear();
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
        view.hotText = null;
        view.hotRow = -1;
    }

    private void profile(View view, Viewer viewer, Board board, ProfileSettings settings, long now) {
        ProfileFlow flow = view.flow;
        if (!view.turned) {
            view.turned = true;
            for (RowPop pop : view.pops) {
                resize(view, pop, 1.0F, ticks(settings.flipMillis()), Fold.quaternionY(-EDGE));
            }
        }
        if (view.unflip) {
            view.unflip = false;
            life.hide(view.board, view.player.getUniqueId(), false, ticks(settings.flipMillis()));
        }
        if (view.flipIn) {
            view.flipIn = false;
            flip(view, 0.0D, ticks(settings.flipMillis()));
        }
        Plane plane = view.card == null ? plane(viewer, board, settings.reach()) : cardPlane(view, viewer, settings);
        Location eye = viewer.eye();
        double leave = settings.leaveDistance();
        boolean near = eye.getWorld() == board.origin().getWorld() && eye.distanceSquared(board.origin()) <= leave * leave;
        boolean looking = plane != null;
        boolean loaded = view.lines != null && view.skinReady && !Double.isNaN(view.floor);
        ProfileFlow.Phase phase = flow.advance(now, loaded, looking, near, settings.timeoutMillis());
        view.covered = board.paper();
        board.paper().cover(view.player, flow.hidesList(), wire::add);
        if (phase != view.seen) {
            view.seen = phase;
            enter(view, viewer, board, settings, phase);
        }
        if (phase == ProfileFlow.Phase.DONE) {
            finish(view, settings);
            return;
        }
        if (phase == ProfileFlow.Phase.OPEN) hoverBack(view, board, settings, plane);
    }

    private void enter(View view, Viewer viewer, Board board, ProfileSettings settings, ProfileFlow.Phase phase) {
        int leg = ticks(settings.flipMillis());
        switch (phase) {
            case PROFILE_IN -> {
                drop(view);
                spawnCard(view, viewer, board, settings);
                spawnNpc(view, board, settings);
                view.flipIn = true;
            }
            case PROFILE_OUT -> {
                view.backHot = false;
                removeHit(view);
                flip(view, EDGE, leg);
            }
            case LIST_IN -> {
                removeNpc(view);
                destroyCard(view);
                view.unflip = true;
            }
            default -> {
            }
        }
    }

    private void spawnCard(View view, Viewer viewer, Board board, ProfileSettings settings) {
        List<String> lines = new ArrayList<>(view.lines == null ? List.of(settings.empty()) : view.lines);
        lines.add("");
        lines.add(settings.backText());
        Component text = Component.join(JoinConfiguration.newlines(), lines.stream().map(TextFormat::parse).toList());
        double widest = 0.0D;
        for (int pixels : TextWidth.lines(text, glyphs)) widest = Math.max(widest, pixels);
        double back = 0.0D;
        for (int pixels : TextWidth.lines(TextFormat.parse(settings.backText()), glyphs)) back = Math.max(back, pixels);
        Location origin = board.origin();
        double scale = board.style().scale();
        double floor = Double.isNaN(view.floor) ? origin.getY() : view.floor;
        int rows = board.pages().page(view.flow.page(), false).size();
        ProfileLayout layout = ProfileLayout.of(settings.layout(), lines.size(), widest, back, board.pixelWidth(),
                lineHeight, scale, settings.textScale(), settings.npcScale(), settings.sideGap(),
                settings.bottomGap(), settings.npcGap(), floor - origin.getY(), rows * lineHeight * scale);
        double dx = viewer.eye().getX() - origin.getX();
        double dz = viewer.eye().getZ() - origin.getZ();
        view.layout = layout;
        view.text = text;
        view.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        view.at = beside(origin, view.yaw, layout.cardAcross(), layout.cardBottom());
        DisplayStyle style = board.style().with(FIXED, (float) layout.cardScale());
        PacketDisplay card = display(view, style, view.at);
        if (layout.cardAcross() != 0.0D) {
            card.textFlags((byte) (card.textFlags() & ~PacketDisplay.FLAG_ALIGN_RIGHT | PacketDisplay.FLAG_ALIGN_LEFT));
        }
        float size = (float) layout.cardScale();
        card.scale(new Vector3f(size, size, size));
        card.translation(new Vector3f(0.0F, 0.0F, 0.0F));
        card.rotation(Fold.quaternionY(EDGE), MenuFold.IDENTITY);
        card.text(text);
        wire.add(view.player, card.spawnPacket());
        wire.add(view.player, card.metadataPacket());
        view.card = card;
    }

    private static Location beside(Location origin, float yaw, double across, double up) {
        double turn = Math.toRadians(yaw);
        Location at = origin.clone().add(Math.cos(turn) * across, up, Math.sin(turn) * across);
        at.setYaw(yaw);
        at.setPitch(0.0F);
        return at;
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
        Plane plane = Plane.hit(eye.getDirection(), view.at.toVector().subtract(eye.toVector()), FIXED, view.yaw);
        if (plane == null || plane.distance() <= 0.0D || plane.distance() > settings.reach()
                || plane.distance() > viewer.sight()) return null;
        return plane;
    }

    private void flip(View view, double angle, int ticks) {
        if (view.card == null) return;
        wire.add(view.player, view.card.placedPacket(view.card.translation(), view.card.scale(),
                Fold.quaternionY(angle), 0, ticks, null));
    }

    private void spawnNpc(View view, Board board, ProfileSettings settings) {
        UUID uuid = view.player.getUniqueId();
        String name = settings.npcPrefix() + uuid.toString().substring(0, 8);
        double floor = Double.isNaN(view.floor) ? board.origin().getY() : view.floor;
        Location at = beside(board.origin(), view.yaw, view.layout.npcAcross(), floor - board.origin().getY());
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
        yaml.set("skin", view.flow.name());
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
        ApiHooks.forget(view.npc);
        view.npc = null;
    }

    private void destroyCard(View view) {
        removeHit(view);
        if (view.card != null) wire.add(view.player, new WrapperPlayServerDestroyEntities(view.card.entityId()));
        view.card = null;
        view.text = null;
    }

    private void removeHit(View view) {
        if (view.hit == null) return;
        view.hit.remove(wire);
        view.hit = null;
    }

    private void hoverBack(View view, Board board, ProfileSettings settings, Plane plane) {
        if (view.card == null) return;
        if (view.hit == null) {
            ProfileLayout layout = view.layout;
            Location at = beside(board.origin(), view.yaw, layout.backLeft() + layout.backWidth() / 2.0D,
                    layout.cardBottom());
            view.hit = new HitBox(targets, view.board);
            view.hit.sync(Map.of(view.player.getUniqueId(), view.player), at.getX(), at.getY(), at.getZ(),
                    (float) (layout.backWidth() + 2.0D * BACK_PADDING), (float) (layout.lineHeight() + BACK_PADDING),
                    wire);
        }
        boolean hit = plane != null && view.layout.onBack(plane.x(), plane.y(), BACK_PADDING);
        if (hit == view.backHot) return;
        view.backHot = hit;
        Component text = !hit ? view.text : RowTint.tint(view.text,
                TextWidth.lines(view.text, glyphs).size() - 1,
                RowTint.Mark.color(TextColor.fromHexString(settings.backHoverColor())));
        view.card.text(text);
        wire.add(view.player, view.card.textPacket(text));
        if (hit) sound(view.player, settings.hoverSound(), board.origin());
    }

    private void finish(View view, ProfileSettings settings) {
        removeNpc(view);
        destroyCard(view);
        uncover(view);
        if (view.flow != null && (view.unflip || view.flow.phase() != ProfileFlow.Phase.LIST_IN
                && view.flow.phase() != ProfileFlow.Phase.DONE)) {
            life.hide(view.board, view.player.getUniqueId(), false, ticks(settings.flipMillis()));
        }
        view.unflip = false;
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
        view.flow = new ProfileFlow(view.board, name, view.page, now, settings.flipMillis());
        view.seen = ProfileFlow.Phase.LIST_OUT;
        view.lines = null;
        view.floor = Double.NaN;
        view.skinReady = false;
        view.turned = false;
        view.hotName = null;
        view.hotText = null;
        view.hotRow = -1;
        life.hide(view.board, view.player.getUniqueId(), true, ticks(settings.flipMillis()));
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
        SkinSource skin = SkinSource.parse(name);
        if (skin == null || !skin.loadable()) view.skinReady = true;
        else skins.whenLoaded(skin, found -> view.skinReady = true);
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
        destroyCard(view);
        drop(view);
        uncover(view);
    }

    synchronized void shutdown() {
        for (View view : views.values()) {
            removeNpc(view);
            destroyCard(view);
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

    private static int ticks(long millis) {
        return millis <= 0L ? 0 : (int) Math.max(1L, Math.round(millis / (double) TICK_MILLIS));
    }
}
