package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import dev.luis.asyncDisplay.animation.Fold;
import dev.luis.asyncDisplay.interact.Plane;
import dev.luis.asyncDisplay.life.LifeEngine;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.menu.MenuFold;
import dev.luis.asyncDisplay.profile.ProfileFlow;
import dev.luis.asyncDisplay.profile.ProfileSettings;
import dev.luis.asyncDisplay.profile.ProfileText;
import dev.luis.asyncDisplay.profile.RowGeometry;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

final class ProfileBoards {

    private static final long TICK_MILLIS = 50L;
    private static final double CENTER_GAP = 1.25D;
    private static final double PLAYER_HEIGHT = 1.8D;
    private static final double STATS_GAP = 0.12D;
    private static final double EDGE = Math.PI / 2.0D;

    record Board(Pages pages, DisplayStyle style, Location origin, double halfPixels, double pixelWidth) {
    }

    private static final class View {
        private final Player player;
        private String board;
        private int row = -1;
        private int page = -1;
        private long checkedAt;
        private volatile String hotName;
        private volatile Component hotText;
        private volatile int hotRow = -1;
        private PacketDisplay plate;
        private boolean plateOn;
        private ProfileFlow flow;
        private ProfileFlow.Phase seen = ProfileFlow.Phase.DONE;
        private volatile List<String> lines;
        private PacketDisplay stats;
        private PacketDisplay back;
        private boolean backHot;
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
    private final Map<UUID, View> views = new HashMap<>();
    private final Map<String, Board> boards = new HashMap<>();

    ProfileBoards(Plugin plugin, Outbox wire, ObjectStore store, LifeEngine life, ProfileSettings config,
                  double lineHeight, double center, int moveTicks) {
        this.plugin = plugin;
        this.wire = wire;
        this.store = store;
        this.life = life;
        this.config = config;
        this.lineHeight = lineHeight;
        this.center = center;
        this.moveTicks = moveTicks;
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
            else unhover(view);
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
            if (name.equals(view.board)) unhover(view);
            return;
        }
        if (!name.equals(view.board)) {
            unhover(view);
            view.board = name;
        }
        if (row == view.row && shown == view.page) {
            if (view.hotName != null && now - view.checkedAt >= 1000L) request(view, board, shown, row);
            if (view.hotName != null && view.hotRow == row) show(view, board, settings, shown, row);
            return;
        }
        unhover(view);
        view.row = row;
        view.page = shown;
        request(view, board, shown, row);
        view.checkedAt = now;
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

    private void show(View view, Board board, ProfileSettings settings, int shown, int row) {
        Component text = view.hotText;
        if (text == null) return;
        double scale = board.style().scale();
        double plateScale = scale * settings.hoverScale();
        int rows = board.pages().page(shown, false).size();
        double middle = RowGeometry.centerY(row, rows, lineHeight, center, scale);
        Vector3f at = new Vector3f(0.0F, (float) (middle - center * plateScale), (float) (settings.plateNudge() * scale));
        Vector3f size = new Vector3f((float) plateScale, (float) plateScale, (float) plateScale);
        TextColor color = TextColor.fromHexString(settings.hoverColor());
        Component shownText = color == null ? text : PacketBoard.tinted(text, color);
        if (view.plate == null) {
            view.plate = new PacketDisplay(board.origin());
            view.plate.owner(view.board);
            board.style().applyTo(view.plate);
            view.plate.twin(false);
            view.plate.moveDuration(moveTicks);
            view.plate.interpolation(0, 0);
            view.plate.rotation(MenuFold.IDENTITY, MenuFold.IDENTITY);
            view.plate.backgroundArgb(settings.hoverBackground());
            view.plate.textFlags((byte) (view.plate.textFlags() & ~PacketDisplay.FLAG_DEFAULT_BACKGROUND));
        }
        if (!view.plateOn) {
            view.plate.location(board.origin());
            view.plate.translation(at);
            view.plate.scale(size);
            view.plate.text(shownText);
            wire.add(view.player, view.plate.spawnPacket());
            wire.add(view.player, view.plate.metadataPacket());
            view.plateOn = true;
            sound(view.player, settings.hoverSound(), board.origin());
            return;
        }
        if (!shownText.equals(view.plate.text()) || !at.equals(view.plate.translation())) {
            view.plate.text(shownText);
            view.plate.translation(at);
            view.plate.sendTextTo(view.player, shownText);
            wire.add(view.player, view.plate.placedPacket(at, size, MenuFold.IDENTITY, 0, 0, null));
        }
    }

    private void unhover(View view) {
        if (view.plateOn && view.plate != null) {
            wire.add(view.player, new WrapperPlayServerDestroyEntities(view.plate.entityId()));
            view.plateOn = false;
        }
        view.row = -1;
        view.page = -1;
        view.hotName = null;
        view.hotText = null;
        view.hotRow = -1;
    }

    private void profile(View view, Viewer viewer, Board board, ProfileSettings settings, long now) {
        ProfileFlow flow = view.flow;
        if (view.plateOn) unhover(view);
        if (view.flipIn) {
            view.flipIn = false;
            flip(view, board, settings, 0.0D, ticks(settings.flipMillis()));
        }
        Plane plane = plane(viewer, board, settings.reach());
        Location eye = viewer.eye();
        double leave = settings.leaveDistance();
        boolean near = eye.getWorld() == board.origin().getWorld() && eye.distanceSquared(board.origin()) <= leave * leave;
        boolean looking = plane != null;
        ProfileFlow.Phase phase = flow.advance(now, view.lines != null, looking, near, settings.timeoutMillis());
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
                spawnParts(view, viewer, board, settings);
                spawnNpc(view, board, settings, viewer);
                view.flipIn = true;
            }
            case PROFILE_OUT -> {
                view.backHot = false;
                removeNpc(view);
                flip(view, board, settings, EDGE, leg);
            }
            case LIST_IN -> {
                destroyParts(view);
                life.hide(view.board, view.player.getUniqueId(), false, leg);
            }
            default -> {
            }
        }
    }

    private void spawnParts(View view, Viewer viewer, Board board, ProfileSettings settings) {
        double scale = board.style().scale();
        List<String> lines = view.lines == null ? List.of(settings.empty()) : view.lines;
        double statsScale = scale * settings.textScale();
        view.stats = display(view, board, 0);
        view.stats.text(TextFormat.parse(String.join("\n", lines)));
        view.stats.scale(new Vector3f((float) statsScale, (float) statsScale, (float) statsScale));
        view.stats.translation(new Vector3f(0.0F, (float) statsBottom(board, settings), 0.0F));
        view.back = display(view, board, settings.backBackground());
        view.back.text(TextFormat.parse(settings.backText()));
        double backScale = scale * settings.backScale();
        view.back.scale(new Vector3f((float) backScale, (float) backScale, (float) backScale));
        view.back.translation(new Vector3f(0.0F, 0.0F, 0.0F));
        for (PacketDisplay part : new PacketDisplay[]{view.stats, view.back}) {
            part.rotation(Fold.quaternionY(EDGE), MenuFold.IDENTITY);
            wire.add(view.player, part.spawnPacket());
            wire.add(view.player, part.metadataPacket());
        }
    }

    private PacketDisplay display(View view, Board board, int background) {
        PacketDisplay display = new PacketDisplay(board.origin());
        display.owner(view.board);
        board.style().applyTo(display);
        display.twin(false);
        display.moveDuration(moveTicks);
        display.interpolation(0, 0);
        display.backgroundArgb(background);
        display.textFlags((byte) (display.textFlags() & ~PacketDisplay.FLAG_DEFAULT_BACKGROUND));
        return display;
    }

    private double npcFloor(Board board) {
        return lineHeight * board.style().scale() * CENTER_GAP;
    }

    private double statsBottom(Board board, ProfileSettings settings) {
        return npcFloor(board) + PLAYER_HEIGHT * settings.npcScale() + STATS_GAP * board.style().scale();
    }

    private void flip(View view, Board board, ProfileSettings settings, double angle, int ticks) {
        Quaternion4f turn = Fold.quaternionY(angle);
        if (view.stats != null) {
            wire.add(view.player, view.stats.placedPacket(view.stats.translation(), view.stats.scale(), turn, 0, ticks,
                    null));
        }
        if (view.back != null) {
            wire.add(view.player, view.back.placedPacket(view.back.translation(), view.back.scale(), turn, 0, ticks,
                    null));
        }
    }

    private void spawnNpc(View view, Board board, ProfileSettings settings, Viewer viewer) {
        UUID uuid = view.player.getUniqueId();
        String name = settings.npcPrefix() + uuid.toString().substring(0, 8);
        Location at = board.origin();
        double dx = viewer.eye().getX() - at.getX();
        double dz = viewer.eye().getZ() - at.getZ();
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("id", UUID.randomUUID().toString());
        yaml.set("type", "NPC");
        yaml.set("entity", "minecraft:player");
        yaml.set("position.world", at.getWorld().getName());
        yaml.set("position.x", at.getX());
        yaml.set("position.y", at.getY() + npcFloor(board));
        yaml.set("position.z", at.getZ());
        yaml.set("position.yaw", (double) (float) Math.toDegrees(Math.atan2(-dx, dz)));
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

    private void destroyParts(View view) {
        if (view.stats != null && view.back != null) {
            wire.add(view.player, new WrapperPlayServerDestroyEntities(view.stats.entityId(), view.back.entityId()));
        }
        view.stats = null;
        view.back = null;
    }

    private void hoverBack(View view, Board board, ProfileSettings settings, Plane plane) {
        if (view.back == null) return;
        double scale = board.style().scale() * settings.backScale();
        boolean hit = plane != null && Math.abs(plane.x()) <= settings.backHalfWidth() * scale
                && Math.abs(plane.y() - center * scale) <= lineHeight * scale / 2.0D * 1.15D;
        if (hit == view.backHot) return;
        view.backHot = hit;
        double size = hit ? scale * settings.hoverScale() : scale;
        Vector3f translation = new Vector3f(0.0F, (float) (hit ? center * scale - center * size : 0.0D), 0.0F);
        Vector3f grown = new Vector3f((float) size, (float) size, (float) size);
        view.back.translation(translation);
        view.back.scale(grown);
        wire.add(view.player, view.back.placedPacket(translation, grown, MenuFold.IDENTITY, 0, 2, null));
        String raw = settings.backText();
        TextColor color = hit ? TextColor.fromHexString(settings.backHoverColor()) : null;
        Component text = TextFormat.parse(raw);
        view.back.sendTextTo(view.player, color == null ? text : PacketBoard.tinted(text, color));
        if (hit) sound(view.player, settings.hoverSound(), board.origin());
    }

    private void finish(View view, ProfileSettings settings) {
        removeNpc(view);
        destroyParts(view);
        if (view.flow != null && view.flow.phase() != ProfileFlow.Phase.LIST_IN
                && view.flow.phase() != ProfileFlow.Phase.DONE) {
            life.hide(view.board, view.player.getUniqueId(), false, ticks(settings.flipMillis()));
        }
        view.flow = null;
        view.seen = ProfileFlow.Phase.DONE;
        view.backHot = false;
        view.lines = null;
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
        view.hotName = null;
        view.hotText = null;
        view.hotRow = -1;
        life.hide(view.board, view.player.getUniqueId(), true, ticks(settings.flipMillis()));
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            List<String> resolved = resolve(name, settings);
            if (view.flow != null && view.flow.name().equals(name)) view.lines = resolved;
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
            else unhover(view);
        }
    }

    synchronized void forget(UUID uuid) {
        View view = views.remove(uuid);
        if (view != null) removeNpc(view);
    }

    synchronized void shutdown() {
        for (View view : views.values()) removeNpc(view);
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
