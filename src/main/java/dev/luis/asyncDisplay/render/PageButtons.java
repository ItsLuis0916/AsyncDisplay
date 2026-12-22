package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import dev.luis.asyncDisplay.interact.Plane;
import dev.luis.asyncDisplay.life.PageBar;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.menu.MenuFold;
import dev.luis.asyncDisplay.util.TextFormat;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

final class PageButtons {

    record Hint(String name, int sign, int page, String color, String icon, String title) {
    }

    interface Turner {
        boolean turn(String name, UUID viewer, int sign);
    }

    record Geometry(double x, double bedrockX, double y, double step, double size, double halfWidth,
                    double halfHeight) {

        static Geometry of(double barPixels, double bedrockPixels, double arrowPixels, double scale,
                           PageBar.Buttons buttons, double pixel, double line) {
            double size = buttons.size() * scale;
            double arrow = arrowPixels * pixel * size / 2.0D;
            double halfHeight = line * size / 2.0D;
            double x = buttons.gap() * scale + arrow;
            double bedrockX = Math.max(arrow, (bedrockPixels - arrowPixels) * pixel * scale / 2.0D);
            double y = -buttons.below() * line * scale - halfHeight;
            return new Geometry(x, bedrockX, y, line * scale, size, Math.max(arrow, halfHeight), halfHeight);
        }

        double center(int below) {
            return y + Math.max(0, below) * step;
        }

        double outer() {
            return x + halfWidth;
        }

        Vector3f translation(int sign, int below, double factor) {
            return new Vector3f((float) (sign * x), (float) (center(below) - halfHeight * factor), 0.0F);
        }

        int hit(double across, double up, int below, boolean bedrock, double padding) {
            double middle = bedrock ? below * step + step / 2.0D : center(below);
            if (Math.abs(up - middle) > halfHeight * padding) return 0;
            double side = bedrock ? bedrockX : x;
            double reach = halfWidth * padding;
            if (across > 0.0D && Math.abs(across - side) <= reach) return 1;
            if (across < 0.0D && Math.abs(across + side) <= reach) return -1;
            return 0;
        }

        Vector3f separator(int below) {
            return new Vector3f(0.0F, (float) (center(below) - halfHeight), 0.0F);
        }

        boolean near(double across, double up, int below, double padding) {
            double top = below * step + step;
            double bottom = center(below) - halfHeight * padding;
            return up <= top && up >= bottom && Math.abs(across) <= outer() * padding;
        }
    }

    private static final class View {
        private final Player player;
        private boolean bedrock;
        private boolean spawned;
        private boolean ready;
        private int hovered;
        private int pressed;
        private boolean pressSent;
        private long pressedAt;
        private long clickedAt;
        private int below = -1;
        private int page = -1;

        private View(Player player) {
            this.player = player;
        }
    }

    private static final class Board {
        private Object source;
        private Pages pages;
        private DisplayStyle style;
        private Geometry geometry;
        private Location origin;
        private PacketDisplay previous;
        private PacketDisplay next;
        private PacketDisplay separator;
        private final Map<UUID, View> views = new HashMap<>();
    }

    private static final long TICK_MILLIS = 50L;

    private final Plugin plugin;
    private final Outbox wire;
    private final int moveTicks;
    private final Map<String, Board> boards = new HashMap<>();
    private final Map<UUID, Hint> hovers = new ConcurrentHashMap<>();

    PageButtons(Plugin plugin, Outbox wire, int moveTicks) {
        this.plugin = plugin;
        this.wire = wire;
        this.moveTicks = moveTicks;
    }

    synchronized void sync(String name, Object source, Pages pages, DisplayStyle style, Geometry geometry,
                           Location origin, Map<UUID, Viewer> snapshot, Predicate<UUID> java, Predicate<UUID> flat,
                           ToIntFunction<UUID> page, Predicate<UUID> blocked, long now) {
        Board board = boards.computeIfAbsent(name, ignored -> new Board());
        if (board.source != source || !geometry.equals(board.geometry) || !style.equals(board.style)) {
            clear(board);
            board.source = source;
            board.pages = pages;
            board.style = style;
            board.geometry = geometry;
            board.origin = origin.clone();
            board.previous = display(board, -1);
            board.next = display(board, 1);
            board.separator = display(board, 0);
        } else if (!same(board.origin, origin)) {
            board.origin = origin.clone();
            board.previous.location(origin);
            board.next.location(origin);
            board.separator.location(origin);
            for (View view : board.views.values()) {
                if (!view.spawned) continue;
                wire.add(view.player, board.previous.teleportPacket());
                wire.add(view.player, board.next.teleportPacket());
                wire.add(view.player, board.separator.teleportPacket());
            }
        }
        PageBar.Buttons settings = board.pages.buttons();
        for (Iterator<Map.Entry<UUID, View>> iterator = board.views.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<UUID, View> entry = iterator.next();
            Viewer viewer = snapshot.get(entry.getKey());
            View view = entry.getValue();
            boolean sees = viewer != null && viewer.player() == view.player && !blocked.test(entry.getKey())
                    && (java.test(entry.getKey()) || flat.test(entry.getKey()));
            if (sees) continue;
            despawn(board, view);
            unhover(entry.getKey(), name);
            iterator.remove();
        }
        for (Viewer viewer : snapshot.values()) {
            UUID uuid = viewer.player().getUniqueId();
            if (blocked.test(uuid)) continue;
            boolean bedrock = flat.test(uuid);
            if (!bedrock && !java.test(uuid)) continue;
            View view = board.views.computeIfAbsent(uuid, ignored -> new View(viewer.player()));
            if (view.bedrock != bedrock) {
                despawn(board, view);
                view.bedrock = bedrock;
            }
            int shown = page.applyAsInt(uuid);
            int below = pages.below(shown);
            if (!bedrock && !view.spawned) {
                spawn(board, view, below);
                view.page = shown;
                continue;
            }
            view.ready = true;
            if (!bedrock && below != view.below) {
                view.below = below;
                pose(board, view, -1, 0);
                pose(board, view, 1, 0);
                moveSeparator(board, view);
            }
            Plane plane = plane(board, viewer, settings);
            int hit = plane == null ? 0 : board.geometry.hit(plane.x(), plane.y(), below, bedrock, settings.padding());
            boolean near = plane != null && board.geometry.near(plane.x(), plane.y(), below, settings.padding());
            if (hit != view.hovered) {
                int before = view.hovered;
                view.hovered = hit;
                int ticks = ticks(settings.hoverMillis());
                if (!bedrock && before != 0) highlight(board, view, before, ticks);
                if (!bedrock && hit != 0) highlight(board, view, hit, ticks);
                if (hit != 0) sound(view.player, settings.hoverSound(), board.origin);
            }
            Hint current = hovers.get(uuid);
            if (hit == 0 && !near) {
                unhover(uuid, name);
            } else if (shown != view.page || current == null || current.sign() != hit) {
                hovers.put(uuid, hint(name, pages, shown, hit));
            }
            view.page = shown;
            press(board, view, settings, now);
        }
    }

    private void press(Board board, View view, PageBar.Buttons settings, long now) {
        if (view.pressed == 0 || view.bedrock) {
            view.pressed = 0;
            return;
        }
        int ticks = Math.max(1, ticks(settings.pressMillis()) / 2);
        if (!view.pressSent) {
            view.pressSent = true;
            pose(board, view, view.pressed, ticks);
            return;
        }
        if (now - view.pressedAt < settings.pressMillis()) return;
        int sign = view.pressed;
        view.pressed = 0;
        pose(board, view, sign, ticks);
    }

    static Hint hint(String name, Pages pages, int shown, int sign) {
        int target = sign > 0 ? pages.next(shown) : sign < 0 ? pages.previous(shown) : Math.floorMod(shown, pages.size());
        return new Hint(name, sign, target, pages.color(target), pages.icon(target), pages.title(target));
    }

    private static Plane plane(Board board, Viewer viewer, PageBar.Buttons settings) {
        Location eye = viewer.eye();
        if (eye.getWorld() != board.origin.getWorld()) return null;
        Plane plane = Plane.hit(eye.getDirection(), board.origin.toVector().subtract(eye.toVector()),
                board.style.billboard(), board.origin.getYaw());
        if (plane == null || plane.distance() <= 0.0D || plane.distance() > settings.reach()
                || plane.distance() > viewer.sight()) return null;
        return plane;
    }

    synchronized boolean click(Player player, Turner turner) {
        UUID uuid = player.getUniqueId();
        Hint hint = hovers.get(uuid);
        Board board = hint == null ? null : boards.get(hint.name());
        View view = board == null ? null : board.views.get(uuid);
        if (view == null || view.hovered == 0) return false;
        PageBar.Buttons settings = board.pages.buttons();
        long now = System.currentTimeMillis();
        if (now - view.clickedAt < settings.cooldownMillis()) return true;
        view.clickedAt = now;
        view.pressed = view.hovered;
        view.pressSent = false;
        view.pressedAt = now;
        sound(player, settings.clickSound(), board.origin);
        turner.turn(hint.name(), uuid, view.hovered);
        return true;
    }

    Hint hint(UUID uuid) {
        return hovers.get(uuid);
    }

    boolean aimed(UUID uuid) {
        return hovers.containsKey(uuid);
    }

    synchronized void remove(String name) {
        Board board = boards.remove(name);
        if (board != null) clear(board);
        hovers.values().removeIf(hint -> hint.name().equals(name));
    }

    synchronized void reset(UUID uuid) {
        for (Board board : boards.values()) {
            View view = board.views.get(uuid);
            if (view != null) despawn(board, view);
        }
        forget(uuid);
    }

    synchronized void forget(UUID uuid) {
        for (Board board : boards.values()) board.views.remove(uuid);
        hovers.remove(uuid);
    }

    synchronized void shutdown() {
        for (Board board : boards.values()) clear(board);
        boards.clear();
        hovers.clear();
    }

    private void clear(Board board) {
        for (Map.Entry<UUID, View> entry : board.views.entrySet()) {
            despawn(board, entry.getValue());
            hovers.remove(entry.getKey());
        }
        board.views.clear();
    }

    private PacketDisplay display(Board board, int sign) {
        PageBar.Buttons buttons = board.pages.buttons();
        PacketDisplay display = new PacketDisplay(board.origin);
        board.style.applyTo(display);
        display.twin(false);
        display.moveDuration(moveTicks);
        display.interpolation(0, 0);
        display.rotation(MenuFold.IDENTITY, MenuFold.IDENTITY);
        display.backgroundArgb(0);
        display.textFlags((byte) (display.textFlags() & ~PacketDisplay.FLAG_DEFAULT_BACKGROUND));
        float size = (float) board.geometry.size();
        display.translation(sign == 0 ? board.geometry.separator(0) : board.geometry.translation(sign, 0, 1.0D));
        display.scale(new Vector3f(size, size, size));
        display.text(TextFormat.parse(sign == 0
                ? PageBar.button(buttons.separator(), buttons.separatorColor())
                : label(buttons, sign, false)));
        return display;
    }

    private static String label(PageBar.Buttons buttons, int sign, boolean lit) {
        PageBar.Style style = PageBar.style();
        return PageBar.button(sign > 0 ? style.next() : style.previous(), lit ? buttons.hover() : buttons.color());
    }

    private void spawn(Board board, View view, int below) {
        for (PacketDisplay display : new PacketDisplay[]{board.previous, board.next, board.separator}) {
            wire.add(view.player, display.spawnPacket());
            wire.add(view.player, display.metadataPacket());
        }
        view.spawned = true;
        view.ready = false;
        view.hovered = 0;
        view.pressed = 0;
        view.below = below;
        if (below != 0) {
            pose(board, view, -1, 0);
            pose(board, view, 1, 0);
            moveSeparator(board, view);
        }
    }

    private void moveSeparator(Board board, View view) {
        if (!view.spawned) return;
        float size = (float) board.geometry.size();
        wire.add(view.player, board.separator.placedPacket(board.geometry.separator(Math.max(0, view.below)),
                new Vector3f(size, size, size), MenuFold.IDENTITY, 0, 0, null));
    }

    private void despawn(Board board, View view) {
        if (!view.spawned) return;
        wire.add(view.player, new WrapperPlayServerDestroyEntities(board.previous.entityId(), board.next.entityId(),
                board.separator.entityId()));
        view.spawned = false;
        view.ready = false;
        view.hovered = 0;
        view.below = -1;
    }

    private void highlight(Board board, View view, int sign, int ticks) {
        pose(board, view, sign, ticks);
        PacketDisplay display = sign > 0 ? board.next : board.previous;
        display.sendTextTo(view.player, TextFormat.parse(label(board.pages.buttons(), sign, view.hovered == sign)));
    }

    private void pose(Board board, View view, int sign, int ticks) {
        if (!view.spawned) return;
        PageBar.Buttons settings = board.pages.buttons();
        double factor = view.pressed == sign ? settings.pressScale()
                : view.hovered == sign ? settings.hoverScale() : 1.0D;
        float size = (float) (board.geometry.size() * factor);
        PacketDisplay display = sign > 0 ? board.next : board.previous;
        wire.add(view.player, display.placedPacket(board.geometry.translation(sign, Math.max(0, view.below), factor),
                new Vector3f(size, size, size), MenuFold.IDENTITY, 0, ticks, null));
    }

    private void unhover(UUID uuid, String name) {
        Hint hint = hovers.get(uuid);
        if (hint != null && hint.name().equals(name)) hovers.remove(uuid);
    }

    private void sound(Player player, String raw, Location at) {
        if (raw == null || raw.isBlank()) return;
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

    private static boolean same(Location a, Location b) {
        return a.getWorld() == b.getWorld() && a.getX() == b.getX() && a.getY() == b.getY() && a.getZ() == b.getZ()
                && a.getYaw() == b.getYaw();
    }
}
