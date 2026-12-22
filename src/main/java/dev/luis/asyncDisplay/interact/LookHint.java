package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.life.Effect;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.life.Sight;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class LookHint {

    public record Spec(boolean custom, boolean enabled, String text) {

        public static final Spec STANDARD = new Spec(false, true, "");
        public static final Spec OWN = new Spec(true, false, "");

        public static Spec read(DisplayObject object) {
            if (!object.yaml().toUpperCase(Locale.ROOT).contains(Effect.ACTIONBAR.name())) return STANDARD;
            for (Map<?, ?> reaction : object.config().getMapList(Reaction.KEY)) {
                if (Effect.ACTIONBAR.name().equalsIgnoreCase(String.valueOf(reaction.get("effect")).trim())) return OWN;
            }
            return STANDARD;
        }

        public static Spec pick(Spec own, Spec carrier) {
            if (own == null) return carrier;
            return own.custom() || carrier == null ? own : carrier;
        }
    }

    public record Spot(String name, String text, double reach, String kind) {

        public Spot(String name, String text, double reach) {
            this(name, text, reach, STANDARD_KIND);
        }
    }

    public static final String STANDARD_KIND = "standard";
    public static final String BAR_KIND = "page-bar";
    public static final String BEDROCK_SUFFIX = "-bedrock";
    private static final String NEXT_KEY = "look-hint.page-next";
    private static final String PREVIOUS_KEY = "look-hint.page-previous";

    public static String pageKey(int sign, boolean bedrock) {
        return (sign > 0 ? NEXT_KEY : PREVIOUS_KEY) + (bedrock ? BEDROCK_SUFFIX : "");
    }

    public static String page(String template, String color, String icon, String title, int number) {
        if (template == null) return "";
        return template.replace("{color}", "<" + color + ">").replace("{icon}", icon == null ? "" : icon)
                .replace("{title}", title == null ? "" : title).replace("{page}", String.valueOf(number));
    }

    public static String kind(List<DisplayObject> clicked) {
        boolean pages = false;
        boolean bar = false;
        boolean talks = false;
        for (DisplayObject object : clicked) {
            if (object == null) continue;
            if (object.yaml().contains("pages:")) {
                Pages read = Pages.read(object.config());
                if (read != null && read.click() && read.size() > 1) pages = true;
                if (read != null && read.barRow() >= 0) bar = true;
            }
            for (Map<?, ?> reaction : object.config().getMapList("reactions")) {
                String trigger = String.valueOf(reaction.get("trigger")).toUpperCase(java.util.Locale.ROOT);
                if (!trigger.contains("CLICK")) continue;
                String effect = String.valueOf(reaction.get("effect")).toUpperCase(java.util.Locale.ROOT);
                if (effect.equals("COMMAND") || effect.equals("CONSOLE") || effect.equals("SERVER")) {
                    return STANDARD_KIND;
                }
                if (effect.equals("MESSAGE")) talks = true;
            }
        }
        return talks ? "talk" : bar ? BAR_KIND : pages ? "page" : STANDARD_KIND;
    }

    record Shown(String key, long at) {
    }

    private final Map<UUID, Shown> shown = new ConcurrentHashMap<>();

    public static Spot aimed(List<Spot> spots, Function<String, Target> targets, World world, double x, double y,
                             double z, float yaw, float pitch, double playerReach, double sight) {
        Spot best = null;
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < spots.size(); i++) {
            Spot spot = spots.get(i);
            double reach = Math.min(sight, Math.max(playerReach, spot.reach()));
            if (reach <= 0.0D) continue;
            Target target = targets.apply(spot.name());
            if (target == null || target.world() != world) continue;
            if (target.panel() == null && Sight.distanceSquared(x, y, z, target.box()) > reach * reach) continue;
            double distance = target.panel() == null
                    ? Sight.hit(x, y, z, yaw, pitch, target.box(), 0.0D, reach)
                    : Sight.hit(x, y, z, yaw, pitch, target.panel(), 0.0D, reach);
            if (Double.isNaN(distance) || distance > reach || distance >= nearest) continue;
            nearest = distance;
            best = spot;
        }
        return best;
    }

    static boolean resend(Shown last, String key, long now, long refreshMillis) {
        return last == null || !last.key().equals(key) || refreshMillis > 0L && now - last.at() >= refreshMillis;
    }

    public void show(Player player, Spot spot, String standard, long refreshMillis) {
        UUID uuid = player.getUniqueId();
        Shown last = shown.get(uuid);
        if (spot == null) {
            if (last != null && shown.remove(uuid) != null) player.sendActionBar(Component.empty());
            return;
        }
        String raw = spot.text().isEmpty() ? standard : spot.text();
        long now = System.currentTimeMillis();
        if (!resend(last, raw, now, refreshMillis)) return;
        shown.put(uuid, new Shown(raw, now));
        player.sendActionBar(TextFormat.parse(Placeholders.apply(player, raw)));
    }

    public void forget(UUID uuid) {
        shown.remove(uuid);
    }
}
