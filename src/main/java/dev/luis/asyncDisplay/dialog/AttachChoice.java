package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

public final class AttachChoice {

    private static final String NPC_PREFIX = "npc_";
    private static final String HOLOGRAM_PREFIX = "hologram_";
    private static final String HOLOGRAM_SUFFIX = "_hologram";

    private AttachChoice() {
    }

    public static List<DisplayObject> targets(Collection<DisplayObject> all, String self, Position from, int limit) {
        return nearest(all, from, limit, object -> (object.type() == ObjectType.NPC || object.type() == ObjectType.MODEL)
                && !object.name().equals(self));
    }

    public static List<DisplayObject> free(Collection<DisplayObject> all, Position from, int limit) {
        return nearest(all, from, limit, object -> object.type() == ObjectType.HOLOGRAM && follows(object) == null);
    }

    public static List<String> followers(Collection<DisplayObject> all, String name) {
        return all.stream()
                .filter(object -> object.type() == ObjectType.HOLOGRAM && name.equals(follows(object)))
                .map(DisplayObject::name)
                .sorted()
                .toList();
    }

    public static String follows(DisplayObject object) {
        if (object.type() != ObjectType.HOLOGRAM && object.type() != ObjectType.MENU
                || !object.yaml().contains(Attach.KEY)) return null;
        Attach attach = Attach.read(object.config());
        return attach == null ? null : attach.to();
    }

    public static String hologramName(String owner, Predicate<String> taken) {
        String base = owner.startsWith(NPC_PREFIX) ? HOLOGRAM_PREFIX + owner.substring(NPC_PREFIX.length())
                : owner + HOLOGRAM_SUFFIX;
        if (base.length() > 44) base = base.substring(0, 44);
        if (!taken.test(base)) return base;
        int number = 2;
        while (taken.test(base + "-" + number)) number++;
        return base + "-" + number;
    }

    public static double distance(Position from, Position to) {
        double x = from.x() - to.x();
        double y = from.y() - to.y();
        double z = from.z() - to.z();
        return Math.sqrt(x * x + y * y + z * z);
    }

    private static List<DisplayObject> nearest(Collection<DisplayObject> all, Position from, int limit,
                                               Predicate<DisplayObject> wanted) {
        return all.stream()
                .filter(wanted)
                .filter(object -> object.position().world().equals(from.world()))
                .sorted(Comparator.comparingDouble((DisplayObject object) -> distance(from, object.position()))
                        .thenComparing(DisplayObject::name))
                .limit(Math.max(1, limit))
                .toList();
    }
}
