package dev.luis.asyncDisplay.interact;

import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.SoundSettings;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.render.PacketBoard;
import dev.luis.asyncDisplay.render.Viewer;
import dev.luis.asyncDisplay.util.Placeholders;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;

public final class InteractionManager {

    private static final double MILLIS_PER_TICK = 50.0D;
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
            entry.getValue().page(targetPage(entry.getValue()));
            entry.getValue().phase(ViewerSession.Switch.NONE);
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

        PageSwitch.advance(session, animatedRows(settings, interact, board, session), now);

        HoloPage page = interact.page(session.page());
        if (page == null) return;

        if (settings.block(board.flat())) {
            renderBlock(board, settings, interact, page, snapshot, session, boardScale, now);
            return;
        }

        int rows = interact.rowCount();
        boolean pageChanged = session.renderedPage() != session.page();
        if (pageChanged) session.shownAt(now);
        boolean live = lively(snapshot, board);
        boolean refreshDue = now - session.lastRefresh() >= refreshMillis.getAsLong();
        boolean switching = session.phase() != ViewerSession.Switch.NONE;
        int opacity = board.style().textOpacity() & 0xFF;

        for (int index = 0; index < rows; index++) {
            PageLine line = index < page.rowCount() ? page.lines().get(index) : null;
            if (switching && (line == null || !line.fixed())) {
                int row = index;
                Row base = row(settings, interact, line, boardScale, false);
                PageSwitch.run(session, interact, row, interact.switchRowDelayMillis() * (line == null ? 0 : line.line()),
                        opacity, base.position(), (float) (interact.switchDistance() * boardScale), now,
                        (position, alpha, duration, unseen) -> board.sendViewerTransform(viewer, row, position,
                                unseen ? new Vector3f(0.0F, 0.0F, 0.0F) : base.scale(), 0, duration, alpha));
            } else if (pageChanged) {
                sendRow(board, settings, interact, page, viewer, index, boardScale,
                        index == session.hoveredRow(), 0, opacity);
            }
        }

        for (int index = 0; index < rows; index++) {
            PageLine line = index < page.rowCount() ? page.lines().get(index) : null;
            String raw = line == null ? "" : line.textFor(page.hot(index, session.hoveredRow()));
            boolean moving = TextEffect.moves(raw, settings.textEffect());
            if (!pageChanged && !moving && !(refreshDue && Placeholders.has(raw))) continue;
            board.sendViewerText(viewer, index,
                    TextEffect.animate(raw, settings.textEffect(), now - session.shownAt(), live));
        }
        if (pageChanged || refreshDue) session.lastRefresh(now);

        session.renderedPage(session.page());

        int hit = hitTest(snapshot.eye(), board, settings, interact, page, boardScale, session);
        if (hit == session.hoveredRow()) return;

        int previous = session.hoveredRow();
        int ticks = (int) Math.max(0L, Math.round(interact.hoverMillis() / MILLIS_PER_TICK));
        session.hoveredRow(hit);

        if (previous >= 0 && !(switching && moves(page, previous))) {
            sendRow(board, settings, interact, page, viewer, previous, boardScale, false, ticks, opacity);
            sendGroupText(board, page, viewer, previous, false, switching);
        }

        if (hit < 0) {
            hovered.remove(viewer.getUniqueId());
            return;
        }

        sendRow(board, settings, interact, page, viewer, hit, boardScale, true, ticks, opacity);
        sendGroupText(board, page, viewer, hit, true, switching);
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
        if (pageChanged) session.shownAt(now);
        boolean refreshDue = now - session.lastRefresh() >= refreshMillis.getAsLong();
        boolean switching = session.phase() != ViewerSession.Switch.NONE;
        BlockLayout layout = BlockLayout.of(page, session.hoveredRow(), board::visualRows);

        int opacity = board.style().textOpacity() & 0xFF;
        float y = (float) (settings.blockOffset(layout.rows(), board.lineHeight()) * boardScale);
        Vector3f scale = new Vector3f(boardScale, boardScale, boardScale);

        if (switching) {
            PageSwitch.run(session, interact, 0, 0L, opacity, new Vector3f(0.0F, y, 0.0F),
                    (float) (interact.switchDistance() * boardScale), now,
                    (position, alpha, duration, unseen) -> board.sendViewerTransform(viewer, 0, position,
                            unseen ? new Vector3f(0.0F, 0.0F, 0.0F) : scale, 0, duration, alpha));
        } else if (pageChanged) {
            board.sendViewerTransform(viewer, 0, new Vector3f(0.0F, y, 0.0F), scale, 0, 0, opacity);
        }

        boolean moving = TextEffect.moves(layout.text(), settings.textEffect());
        if (pageChanged || moving || refreshDue && Placeholders.has(layout.text())) {
            board.sendViewerText(viewer, 0, TextEffect.animate(layout.text(), settings.textEffect(),
                    now - session.shownAt(), lively(snapshot, board)));
        }
        if (pageChanged || refreshDue) session.lastRefresh(now);
        session.renderedPage(session.page());

        int hit = hitTest(snapshot.eye(), board, settings, interact, page, boardScale, session);
        if (hit == session.hoveredRow()) return;
        session.hoveredRow(hit);
        if (!switching) board.sendViewerText(viewer, 0, TextEffect.animate(
                BlockLayout.of(page, hit, board::visualRows).text(), settings.textEffect(), now - session.shownAt(),
                lively(snapshot, board)));

        if (hit < 0) {
            hovered.remove(viewer.getUniqueId());
            return;
        }

        play(viewer, interact.hoverSound(), board.origin());
        hovered.put(viewer.getUniqueId(),
                new HoverTarget(key(board.name()), settings, page.lines().get(hit), session, board.origin()));
    }

    private void sendGroupText(PacketBoard board, HoloPage page, Player viewer, int index, boolean hover,
                               boolean switching) {
        if (index >= page.rowCount()) return;
        for (int row = 0; row < page.rowCount(); row++) {
            boolean frozen = switching && moves(page, row);
            if (!frozen && (row == index || page.hot(row, index))) sendHoverText(board, page, viewer, row, hover);
        }
    }

    private void sendHoverText(PacketBoard board, HoloPage page, Player viewer, int index, boolean hover) {
        if (index >= page.rowCount()) return;

        PageLine line = page.lines().get(index);
        if (!line.hasHoverText()) return;

        board.sendViewerText(viewer, index, TextEffect.animate(line.textFor(hover), null, 0L, false));
    }

    private static boolean lively(Viewer viewer, PacketBoard board) {
        Location eye = viewer.eye();
        double limit = TextEffect.animateDistance();
        return eye.getWorld() == board.origin().getWorld() && eye.distanceSquared(board.origin()) <= limit * limit;
    }

    private record Row(Vector3f position, Vector3f scale) {
    }

    private static Row row(AnimationSettings settings, InteractSettings interact, PageLine line,
                           float boardScale, boolean hover) {
        double offsetX = line == null ? 0.0D : line.offsetX() * boardScale;
        double offsetY = line == null
                ? 0.0D
                : (settings.rowStartOffset() - line.line() * settings.rowSpacing() + line.offsetY()) * boardScale;
        double lineScale = line == null ? 1.0D : line.ownScale();
        float scale = (float) (boardScale * lineScale * (hover ? interact.hoverScaleOf(line) : 1.0D));
        return new Row(
                new Vector3f((float) offsetX, (float) offsetY, line == null ? 0.0F : (float) (line.offsetZ() * boardScale)),
                new Vector3f(scale, scale, scale));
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
                         int alpha) {

        PageLine line = index < page.rowCount() ? page.lines().get(index) : null;
        Row row = row(settings, interact, line, boardScale, hover);
        board.sendViewerTransform(viewer, index, row.position(), row.scale(), 0, durationTicks, alpha);
    }

    private static boolean moves(HoloPage page, int index) {
        return index >= page.rowCount() || !page.lines().get(index).fixed();
    }

    private static List<Integer> animatedRows(AnimationSettings settings, InteractSettings interact,
                                              PacketBoard board, ViewerSession session) {
        if (settings.block(board.flat())) return List.of(0);
        HoloPage page = interact.page(session.page());
        if (page == null) return List.of();
        return IntStream.range(0, interact.rowCount()).filter(index -> moves(page, index)).boxed().toList();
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
                board.style().billboard(), origin.getYaw(), !board.flat() && board.style().twinned());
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
            case PAGE_NEXT -> PageSwitch.begin(session, interact, interact.nextPage(targetPage(session)), now);
            case PAGE_PREV -> PageSwitch.begin(session, interact, interact.previousPage(targetPage(session)), now);
            case PAGE -> {
                int index = interact.indexOf(command.value());
                if (index >= 0) PageSwitch.begin(session, interact, index, now);
            }
            case COMMAND, CONSOLE, MESSAGE, SOUND, DIALOG, SERVER, TELEPORT, GIVE -> actions.run(player, command);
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
