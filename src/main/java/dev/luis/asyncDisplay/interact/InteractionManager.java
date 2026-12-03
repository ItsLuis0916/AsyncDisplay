package dev.luis.asyncDisplay.interact;

import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.SoundSettings;
import dev.luis.asyncDisplay.render.PacketBoard;
import dev.luis.asyncDisplay.render.Viewer;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

public final class InteractionManager {

    private static final byte BILLBOARD_CENTER = 3;
    private static final byte BILLBOARD_FIXED = 0;
    private static final double MILLIS_PER_TICK = 50.0D;
    private static final int FULL_ALPHA = 255;
    private static final int STEP_TICKS = 1;
    private static final String PLAYER_TOKEN = "%player%";
    private static final String BEDROCK_SUFFIX = "~b";

    private final Plugin plugin;
    private final LongSupplier refreshMillis;

    private final Map<String, Map<UUID, ViewerSession>> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, HoverTarget> hovered = new ConcurrentHashMap<>();

    public InteractionManager(Plugin plugin, LongSupplier refreshMillis) {
        this.plugin = plugin;
        this.refreshMillis = refreshMillis;
    }

    public void render(PacketBoard board, AnimationSettings settings, long now) {
        InteractSettings interact = settings.interactive();
        if (!interact.isEnabled() || !interact.hasPages()) return;

        String key = key(board.name());
        float boardScale = (float) (board.style().scale() * settings.scale());

        Map<UUID, ViewerSession> viewerSessions = sessions.computeIfAbsent(key, ignored -> new ConcurrentHashMap<>());
        Set<UUID> present = new HashSet<>();

        for (Viewer viewer : board.viewers()) {
            UUID uuid = viewer.player().getUniqueId();
            present.add(uuid);
            ViewerSession session = viewerSessions.computeIfAbsent(uuid, ignored -> new ViewerSession());
            renderViewer(board, settings, interact, viewer, session, boardScale, now);
        }

        for (Map.Entry<UUID, HoverTarget> entry : hovered.entrySet()) {
            if (!entry.getValue().boardKey().equals(key)) continue;
            if (present.contains(entry.getKey())) continue;

            entry.getValue().session().hoveredRow(-1);
            hovered.remove(entry.getKey());
        }

        for (Map.Entry<UUID, ViewerSession> entry : viewerSessions.entrySet()) {
            if (present.contains(entry.getKey())) continue;
            entry.getValue().renderedPage(-1);
            entry.getValue().hoveredRow(-1);
        }
    }

    private void renderViewer(PacketBoard board,
                              AnimationSettings settings,
                              InteractSettings interact,
                              Viewer snapshot,
                              ViewerSession session,
                              float boardScale,
                              long now) {

        Player viewer = snapshot.player();

        advanceSwitch(session, interact, now);

        HoloPage page = interact.page(session.page());
        if (page == null) return;

        int rows = interact.rowCount();
        boolean pageChanged = session.renderedPage() != session.page();
        boolean refreshDue = now - session.lastRefresh() >= refreshMillis.getAsLong();

        if (pageChanged || refreshDue) {
            for (int index = 0; index < rows; index++) {
                PageLine line = index < page.rowCount() ? page.lines().get(index) : null;
                String raw = line == null ? "" : line.textFor(hot(page, index, session.hoveredRow()));
                if (!pageChanged && !Placeholders.has(raw)) continue;
                board.sendViewerText(viewer, index, raw);
            }
            session.lastRefresh(now);
        }

        boolean switching = session.phase() != ViewerSession.Switch.NONE;

        if (switching) {
            boolean leaving = session.phase() == ViewerSession.Switch.OUT;
            double sign = leaving ? interact.switchOutSign() : interact.switchInSign();

            for (int index = 0; index < rows; index++) {
                PageLine line = index < page.rowCount() ? page.lines().get(index) : null;
                if (line != null && line.fixed()) continue;

                double progress = switchProgress(session, interact, now, line == null ? 0 : line.line());
                double eased = leaving
                        ? interact.switchOutEasing().clamped(progress)
                        : interact.switchInEasing().clamped(progress);

                double travel = leaving ? eased : 1.0D - eased;
                double visible = leaving ? 1.0D - progress : progress;

                double shift = sign * interact.switchDistance() * travel * boardScale;
                int alpha = (int) Math.round(1.0D + visible * (FULL_ALPHA - 1.0D));

                sendRow(board, settings, interact, page, viewer, index, boardScale, false, STEP_TICKS, shift, alpha);
            }

            session.renderedPage(session.page());
        } else if (pageChanged) {
            for (int index = 0; index < rows; index++) {
                boolean hovering = index == session.hoveredRow();
                sendRow(board, settings, interact, page, viewer, index, boardScale, hovering, 0, 0.0D, FULL_ALPHA);
            }
            session.renderedPage(session.page());
        }

        int hit = hitTest(snapshot.eye(), board, settings, interact, page, boardScale, session);
        if (hit == session.hoveredRow()) return;

        int previous = session.hoveredRow();
        int ticks = (int) Math.max(0L, Math.round(interact.hoverMillis() / MILLIS_PER_TICK));
        session.hoveredRow(hit);

        if (previous >= 0) {
            sendRow(board, settings, interact, page, viewer, previous, boardScale, false, ticks, 0.0D, FULL_ALPHA);
            sendGroupText(board, page, viewer, previous, false);
        }

        if (hit < 0) {
            hovered.remove(viewer.getUniqueId());
            return;
        }

        sendRow(board, settings, interact, page, viewer, hit, boardScale, true, ticks, 0.0D, FULL_ALPHA);
        sendGroupText(board, page, viewer, hit, true);
        play(viewer, interact.hoverSound(), board.origin());
        hovered.put(viewer.getUniqueId(),
                new HoverTarget(key(board.name()), settings, page.lines().get(hit), session, board.origin()));
    }

    private static boolean hot(HoloPage page, int index, int hovered) {
        if (index == hovered) return true;
        if (hovered < 0 || hovered >= page.rowCount() || index >= page.rowCount()) return false;
        return page.lines().get(index).sharesHover(page.lines().get(hovered));
    }

    private void sendGroupText(PacketBoard board, HoloPage page, Player viewer, int index, boolean hover) {
        if (index >= page.rowCount()) return;
        for (int row = 0; row < page.rowCount(); row++) {
            if (row == index || hot(page, row, index)) sendHoverText(board, page, viewer, row, hover);
        }
    }

    private void sendHoverText(PacketBoard board, HoloPage page, Player viewer, int index, boolean hover) {
        if (index >= page.rowCount()) return;

        PageLine line = page.lines().get(index);
        if (!line.hasHoverText()) return;

        board.sendViewerText(viewer, index, line.textFor(hover));
    }

    private void sendRow(PacketBoard board,
                         AnimationSettings settings,
                         InteractSettings interact,
                         HoloPage page,
                         Player viewer,
                         int index,
                         float boardScale,
                         boolean hover,
                         int durationTicks,
                         double shiftX,
                         int alpha) {

        PageLine line = index < page.rowCount() ? page.lines().get(index) : null;

        double offsetX = (line == null ? 0.0D : line.offsetX() * boardScale) + shiftX;
        double offsetY = line == null
                ? 0.0D
                : (settings.rowStartOffset() - line.line() * settings.rowSpacing() + line.offsetY()) * boardScale;

        double lineScale = line == null ? 1.0D : line.ownScale();
        float scale = (float) (boardScale * lineScale * (hover ? interact.hoverScaleOf(line) : 1.0D));

        board.sendViewerTransform(viewer, index,
                new Vector3f((float) offsetX, (float) offsetY, line == null ? 0.0F : (float) (line.offsetZ() * boardScale)),
                new Vector3f(scale, scale, scale),
                0, durationTicks, alpha);
    }

    private static void advanceSwitch(ViewerSession session, InteractSettings interact, long now) {
        if (session.phase() == ViewerSession.Switch.NONE) return;

        long half = Math.max(1L, interact.switchMillis())
                + interact.switchRowDelayMillis() * interact.lastAnimatedLine();
        if (now - session.switchStart() < half) return;

        if (session.phase() == ViewerSession.Switch.OUT) {
            session.page(session.pendingPage());
            session.phase(ViewerSession.Switch.IN);
            session.switchStart(now);
        } else {
            session.phase(ViewerSession.Switch.NONE);
        }

        session.renderedPage(-1);
    }

    private static double switchProgress(ViewerSession session, InteractSettings interact, long now, int line) {
        long delay = interact.switchRowDelayMillis() * line;
        double raw = (now - session.switchStart() - delay) / (double) Math.max(1L, interact.switchMillis());
        return Math.max(0.0D, Math.min(1.0D, raw));
    }

    private static void beginSwitch(ViewerSession session, InteractSettings interact, int page, long now) {
        if (interact.switchMillis() <= 0L) {
            session.page(page);
            session.phase(ViewerSession.Switch.NONE);
            return;
        }

        if (session.phase() == ViewerSession.Switch.OUT) {
            session.pendingPage(page);
            return;
        }

        session.pendingPage(page);
        session.phase(ViewerSession.Switch.OUT);
        session.switchStart(now);
    }

    private static int targetPage(ViewerSession session) {
        return session.phase() == ViewerSession.Switch.NONE ? session.page() : session.pendingPage();
    }

    private int hitTest(Location eye,
                        PacketBoard board,
                        AnimationSettings settings,
                        InteractSettings interact,
                        HoloPage page,
                        float boardScale,
                        ViewerSession session) {

        Location origin = board.origin();
        if (eye.getWorld() != origin.getWorld()) return -1;

        Vector look = eye.getDirection();
        Vector toOrigin = origin.toVector().subtract(eye.toVector());

        Vector worldUp = new Vector(0.0D, 1.0D, 0.0D);
        boolean centered = board.style().billboard() == BILLBOARD_CENTER;
        boolean fixed = board.style().billboard() == BILLBOARD_FIXED;

        double yaw = Math.toRadians(origin.getYaw());
        Vector facing = centered ? look.clone()
                : fixed ? new Vector(Math.sin(yaw), 0.0D, -Math.cos(yaw))
                : new Vector(toOrigin.getX(), 0.0D, toOrigin.getZ());
        if (facing.lengthSquared() < 1.0E-6D) return -1;
        facing.normalize();

        Vector right = facing.clone().crossProduct(worldUp);
        if (right.lengthSquared() < 1.0E-6D) return -1;
        right.normalize();

        Vector up = centered ? right.clone().crossProduct(facing).normalize() : worldUp;
        Vector normal = right.clone().crossProduct(up);

        double denominator = look.dot(normal);
        if (Math.abs(denominator) < 1.0E-6D) return -1;

        double distance = toOrigin.dot(normal) / denominator;

        Vector hit = eye.toVector().add(look.clone().multiply(distance)).subtract(origin.toVector());
        double localX = hit.dot(right);
        double localY = hit.dot(up);
        session.aim(distance, localX, localY);

        if (distance <= 0.0D || distance > interact.maxDistance()) return -1;

        boolean switching = session.phase() != ViewerSession.Switch.NONE;

        int best = -1;
        double bestDistance = Double.MAX_VALUE;

        for (int index = 0; index < page.rowCount(); index++) {
            PageLine line = page.lines().get(index);
            if (!interact.isHoverable(line)) continue;
            if (switching && !line.fixed()) continue;

            double lineScale = line.ownScale();
            double centerX = localX - line.offsetX() * boardScale;
            double centerY = localY
                    - (settings.rowStartOffset() - line.line() * settings.rowSpacing() + line.offsetY()) * boardScale
                    - line.hitOffsetY() * boardScale * lineScale;
            double halfWidth = interact.halfWidthOf(line) * boardScale * lineScale;
            double halfHeight = (line.hitHalfHeight() > 0.0D ? line.hitHalfHeight() : settings.rowSpacing() * interact.hoverHalfHeight())
                    * boardScale * lineScale;

            if (Math.abs(centerX) > halfWidth || Math.abs(centerY) > halfHeight) continue;

            double offCenter = centerX * centerX + centerY * centerY;
            if (offCenter >= bestDistance) continue;

            bestDistance = offCenter;
            best = index;
        }

        return best;
    }

    public boolean click(Player player, boolean leftClick) {
        HoverTarget target = hovered.get(player.getUniqueId());
        if (target == null) return false;

        InteractSettings interact = target.settings().interactive();
        if (!interact.isEnabled() || !interact.button().matches(leftClick)) return false;
        if (!target.line().hasClick()) return interact.cancelClick();

        long now = System.currentTimeMillis();
        if (now - target.session().lastClick() < interact.clickCooldownMillis()) return interact.cancelClick();
        target.session().lastClick(now);

        ClickCommand command = ClickCommand.parse(target.line().click());
        if (command == null) return interact.cancelClick();

        run(player, target, interact, command);
        play(player, interact.clickSound(), target.origin());

        return interact.cancelClick();
    }

    private void run(Player player, HoverTarget target, InteractSettings interact, ClickCommand command) {
        ViewerSession session = target.session();
        String value = fill(player, command.value());

        long now = System.currentTimeMillis();

        switch (command.action()) {
            case PAGE_NEXT -> beginSwitch(session, interact, interact.nextPage(targetPage(session)), now);
            case PAGE_PREV -> beginSwitch(session, interact, interact.previousPage(targetPage(session)), now);
            case PAGE -> {
                int index = interact.indexOf(command.value());
                if (index >= 0) beginSwitch(session, interact, index, now);
            }
            case COMMAND -> player.getScheduler().run(plugin, task -> player.performCommand(value), null);
            case CONSOLE -> Bukkit.getGlobalRegionScheduler().run(plugin,
                    task -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), value));
            case MESSAGE -> player.sendMessage(TextFormat.parse(Placeholders.apply(player, value)));
        }
    }

    private static String fill(Player player, String raw) {
        return raw == null ? "" : raw.replace(PLAYER_TOKEN, player.getName());
    }

    private void play(Player player, SoundSettings sound, Location origin) {
        if (!sound.isEnabled() || sound.volume() <= 0.0F) return;
        player.playSound(origin == null ? player.getLocation() : origin,
                sound.key(), sound.volume(), sound.pitchMin());
    }

    public void forget(UUID uuid) {
        hovered.remove(uuid);
        for (Map<UUID, ViewerSession> viewerSessions : sessions.values()) viewerSessions.remove(uuid);
    }

    public void forgetBoard(String boardName) {
        for (String key : new String[]{key(boardName), key(boardName + BEDROCK_SUFFIX)}) {
            sessions.remove(key);
            hovered.entrySet().removeIf(entry -> entry.getValue().boardKey().equals(key));
        }
    }

    public void clear() {
        sessions.clear();
        hovered.clear();
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
