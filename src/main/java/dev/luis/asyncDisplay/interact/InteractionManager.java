package dev.luis.asyncDisplay.interact;

import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.SoundSettings;
import dev.luis.asyncDisplay.render.PacketBoard;
import dev.luis.asyncDisplay.render.Viewer;
import dev.luis.asyncDisplay.util.Placeholders;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;

public final class InteractionManager {

    private static final double MILLIS_PER_TICK = 50.0D;
    private static final int FULL_ALPHA = 255;
    private static final int STEP_TICKS = 1;
    private static final String BEDROCK_SUFFIX = "~b";

    private final Actions actions;
    private final LongSupplier refreshMillis;
    private final DoubleSupplier textCenter;

    private final Map<String, Map<UUID, ViewerSession>> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, HoverTarget> hovered = new ConcurrentHashMap<>();

    public InteractionManager(Actions actions, LongSupplier refreshMillis, DoubleSupplier textCenter) {
        this.actions = actions;
        this.refreshMillis = refreshMillis;
        this.textCenter = textCenter;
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

        advanceSwitch(session, interact, now, settings.block(board.flat()) ? 0 : interact.lastAnimatedLine());

        HoloPage page = interact.page(session.page());
        if (page == null) return;

        if (settings.block(board.flat())) {
            renderBlock(board, settings, interact, page, snapshot, session, boardScale, now);
            return;
        }

        int rows = interact.rowCount();
        boolean pageChanged = session.renderedPage() != session.page();
        boolean refreshDue = now - session.lastRefresh() >= refreshMillis.getAsLong();

        if (pageChanged || refreshDue) {
            for (int index = 0; index < rows; index++) {
                PageLine line = index < page.rowCount() ? page.lines().get(index) : null;
                String raw = line == null ? "" : line.textFor(page.hot(index, session.hoveredRow()));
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

    private void renderBlock(PacketBoard board,
                             AnimationSettings settings,
                             InteractSettings interact,
                             HoloPage page,
                             Viewer snapshot,
                             ViewerSession session,
                             float boardScale,
                             long now) {

        Player viewer = snapshot.player();
        boolean pageChanged = session.renderedPage() != session.page();
        boolean refreshDue = now - session.lastRefresh() >= refreshMillis.getAsLong();
        boolean switching = session.phase() != ViewerSession.Switch.NONE;
        BlockLayout layout = BlockLayout.of(page, session.hoveredRow(), board::visualRows);

        if (pageChanged || refreshDue && Placeholders.has(layout.text())) {
            board.sendViewerText(viewer, 0, layout.text());
        }
        if (pageChanged || refreshDue) session.lastRefresh(now);

        int opacity = board.style().textOpacity() & 0xFF;
        float y = (float) (settings.blockOffset(layout.rows(), board.lineHeight()) * boardScale);
        Vector3f scale = new Vector3f(boardScale, boardScale, boardScale);

        if (switching) {
            boolean leaving = session.phase() == ViewerSession.Switch.OUT;
            double progress = switchProgress(session, interact, now, 0);
            double eased = leaving
                    ? interact.switchOutEasing().clamped(progress)
                    : interact.switchInEasing().clamped(progress);
            double travel = leaving ? eased : 1.0D - eased;
            double visible = leaving ? 1.0D - progress : progress;
            double sign = leaving ? interact.switchOutSign() : interact.switchInSign();
            float shift = (float) (sign * interact.switchDistance() * travel * boardScale);
            int alpha = (int) Math.round(1.0D + visible * (opacity - 1.0D));
            board.sendViewerTransform(viewer, 0, new Vector3f(shift, y, 0.0F), scale, 0, STEP_TICKS, alpha);
        } else if (pageChanged) {
            board.sendViewerTransform(viewer, 0, new Vector3f(0.0F, y, 0.0F), scale, 0, 0, opacity);
        }
        session.renderedPage(session.page());

        int hit = hitTest(snapshot.eye(), board, settings, interact, page, boardScale, session);
        if (hit == session.hoveredRow()) return;
        session.hoveredRow(hit);
        board.sendViewerText(viewer, 0, BlockLayout.of(page, hit, board::visualRows).text());

        if (hit < 0) {
            hovered.remove(viewer.getUniqueId());
            return;
        }

        play(viewer, interact.hoverSound(), board.origin());
        hovered.put(viewer.getUniqueId(),
                new HoverTarget(key(board.name()), settings, page.lines().get(hit), session, board.origin()));
    }

    private void sendGroupText(PacketBoard board, HoloPage page, Player viewer, int index, boolean hover) {
        if (index >= page.rowCount()) return;
        for (int row = 0; row < page.rowCount(); row++) {
            if (row == index || page.hot(row, index)) sendHoverText(board, page, viewer, row, hover);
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

    private static void advanceSwitch(ViewerSession session, InteractSettings interact, long now, int lastLine) {
        if (session.phase() == ViewerSession.Switch.NONE) return;

        long half = Math.max(1L, interact.switchMillis())
                + interact.switchRowDelayMillis() * lastLine;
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

        Plane plane = Plane.hit(eye.getDirection(), origin.toVector().subtract(eye.toVector()),
                board.style().billboard(), origin.getYaw());
        if (plane == null) return -1;
        double distance = plane.distance();
        double localX = plane.x();
        double localY = plane.y();
        session.aim(distance, localX, localY);

        if (distance <= 0.0D || distance > interact.maxDistance()) return -1;

        boolean switching = session.phase() != ViewerSession.Switch.NONE;

        boolean block = settings.block(board.flat());
        BlockLayout layout = block ? BlockLayout.of(page, session.hoveredRow(), board::visualRows) : null;

        int best = -1;
        double bestDistance = Double.MAX_VALUE;

        for (int index = 0; index < page.rowCount(); index++) {
            PageLine line = page.lines().get(index);
            if (!interact.isHoverable(line)) continue;
            if (switching && (block || !line.fixed())) continue;

            InteractSettings.Zone zone = block
                    ? interact.blockZone(line, layout, settings.rowStartOffset(), board.lineHeight())
                    : interact.zone(line, settings.rowStartOffset(), settings.rowSpacing(), textCenter.getAsDouble());
            double centerX = localX - line.offsetX() * boardScale;
            double centerY = localY - zone.center() * boardScale;
            double halfWidth = interact.halfWidthOf(line) * boardScale * (block ? 1.0D : line.ownScale());
            double halfHeight = zone.halfHeight() * boardScale;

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

        long now = System.currentTimeMillis();

        switch (command.action()) {
            case PAGE_NEXT -> beginSwitch(session, interact, interact.nextPage(targetPage(session)), now);
            case PAGE_PREV -> beginSwitch(session, interact, interact.previousPage(targetPage(session)), now);
            case PAGE -> {
                int index = interact.indexOf(command.value());
                if (index >= 0) beginSwitch(session, interact, index, now);
            }
            case COMMAND, CONSOLE, MESSAGE, SOUND, DIALOG -> actions.run(player, command);
        }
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
