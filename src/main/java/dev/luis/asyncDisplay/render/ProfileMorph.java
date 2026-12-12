package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import dev.luis.asyncDisplay.menu.MenuFold;
import dev.luis.asyncDisplay.profile.Morph;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

final class ProfileMorph {

    record Pose(Vector3f at, Vector3f size) {

        Pose flat(float height) {
            return new Pose(new Vector3f(at.x, height, at.z), new Vector3f(size.x, 0.0F, size.z));
        }
    }

    record Line(Component text, Pose pose) {
    }

    private record Part(PacketDisplay display, Pose list, Pose card, Morph.Cue cue) {
    }

    static final int LEAD_TICKS = 2;
    private static final float SQUASH = 0.45F;

    private final Player player;
    private final Outbox wire;
    private final Morph plan;
    private final Location listAt;
    private final Location cardAt;
    private final Line row;
    private final Line name;
    private final int total;
    private final PacketDisplay title;
    private final List<Part> parts = new ArrayList<>();
    private PacketDisplay back;
    private Component backText;
    private boolean started;
    private boolean swapped;
    private boolean left;

    ProfileMorph(Player player, Outbox wire, Morph plan, Function<Location, PacketDisplay> rowDisplay,
                 Function<Location, PacketDisplay> cardDisplay, Location listAt, Location cardAt, List<Line> list,
                 int clicked, Line lit, Line row, List<Line> card, float listStep, float cardStep) {
        this.player = player;
        this.wire = wire;
        this.plan = plan;
        this.listAt = listAt;
        this.cardAt = cardAt;
        this.row = row;
        this.name = card.get(0);
        int farthest = 0;
        for (int i = 0; i < list.size(); i++) {
            Line line = list.get(i);
            if (i == clicked || line == null) continue;
            int distance = Math.abs(i - clicked);
            farthest = Math.max(farthest, distance);
            PacketDisplay display = spawn(rowDisplay, listAt, line.text(), line.pose());
            float gone = line.pose().at().y + (i < clicked ? -listStep : listStep);
            parts.add(new Part(display, line.pose(), line.pose().flat(gone), plan.collapse(distance)));
        }
        int order = 0;
        for (int i = 1; i < card.size(); i++) {
            Line line = card.get(i);
            if (line == null) continue;
            Pose folded = line.pose().flat(line.pose().at().y + cardStep);
            PacketDisplay display = spawn(cardDisplay, cardAt, line.text(), folded);
            parts.add(new Part(display, folded, line.pose(), plan.unfold(order++)));
            back = display;
            backText = line.text();
        }
        this.total = plan.total(farthest, order);
        this.title = spawn(rowDisplay, listAt, lit.text(), lit.pose());
        title.moveDuration(plan.titleTicks());
        wire.add(player, title.moveDurationPacket(plan.titleTicks()));
    }

    int total() {
        return total;
    }

    void open(int tick) {
        if (tick < LEAD_TICKS) return;
        int half = plan.titleTicks() / 2;
        if (!started) {
            started = true;
            for (Part part : parts) move(part.display(), part.card(), part.cue());
            fly(cardAt, row.pose(), name.pose(), half);
        }
        if (!swapped && tick >= LEAD_TICKS + half) {
            swapped = true;
            land(name, plan.titleTicks() - half);
        }
    }

    void close(int tick) {
        int half = plan.titleTicks() / 2;
        if (!left) {
            left = true;
            started = false;
            swapped = false;
            light(null);
            for (Part part : parts) move(part.display(), part.list(), part.cue().reversed(total));
        }
        int from = plan.title().reversed(total).delay();
        if (!started && tick >= from) {
            started = true;
            fly(listAt, name.pose(), row.pose(), half);
        }
        if (!swapped && tick >= from + half) {
            swapped = true;
            land(row, plan.titleTicks() - half);
        }
    }

    void light(Component lit) {
        if (back == null) return;
        Component text = lit == null ? backText : lit;
        if (text.equals(back.text())) return;
        back.text(text);
        wire.add(player, back.textPacket(text));
    }

    Component backText() {
        return backText;
    }

    void destroy() {
        int[] ids = new int[parts.size() + 1];
        for (int i = 0; i < parts.size(); i++) ids[i] = parts.get(i).display().entityId();
        ids[parts.size()] = title.entityId();
        wire.add(player, new WrapperPlayServerDestroyEntities(ids));
    }

    private PacketDisplay spawn(Function<Location, PacketDisplay> factory, Location at, Component text, Pose pose) {
        PacketDisplay display = factory.apply(at);
        display.rotation(MenuFold.IDENTITY, MenuFold.IDENTITY);
        display.translation(pose.at());
        display.scale(pose.size());
        display.text(text);
        wire.add(player, display.spawnPacket());
        wire.add(player, display.metadataPacket());
        return display;
    }

    private void move(PacketDisplay display, Pose to, Morph.Cue cue) {
        wire.add(player, display.placedPacket(to.at(), to.size(), MenuFold.IDENTITY, cue.delay(), cue.duration(),
                null));
    }

    private void fly(Location target, Pose from, Pose to, int ticks) {
        title.location(target);
        wire.add(player, title.teleportPacket());
        Vector3f at = new Vector3f((from.at().x + to.at().x) / 2.0F, (from.at().y + to.at().y) / 2.0F, 0.0F);
        Vector3f size = new Vector3f((from.size().x + to.size().x) / 2.0F,
                (from.size().y + to.size().y) / 2.0F * SQUASH, (from.size().z + to.size().z) / 2.0F);
        move(title, new Pose(at, size), new Morph.Cue(0, ticks));
    }

    private void land(Line line, int ticks) {
        title.text(line.text());
        wire.add(player, title.textPacket(line.text()));
        move(title, line.pose(), new Morph.Cue(0, ticks));
    }
}
