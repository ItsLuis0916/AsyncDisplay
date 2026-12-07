package dev.luis.asyncDisplay.bridge;

import dev.luis.asyncDisplay.api.Changes;
import dev.luis.asyncDisplay.api.DisplayException;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Groups;
import dev.luis.asyncDisplay.object.Placement;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.life.Reaction;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

final class ChangeSet implements Changes {

    private static final Set<String> FIXED = Set.of("type", "id");

    private final ConfigurationSection config;
    private final Function<String, DisplayObject> lookup;

    ChangeSet(ConfigurationSection config, Function<String, DisplayObject> lookup) {
        this.config = config;
        this.lookup = lookup;
    }

    @Override
    public Changes text(List<String> lines) {
        config.set("text", lines == null ? List.of() : List.copyOf(lines));
        return this;
    }

    @Override
    public Changes text(String... lines) {
        return text(lines == null ? List.of() : List.of(lines));
    }

    @Override
    public Changes location(Location at) {
        Placement.move(config, position(at));
        return this;
    }

    @Override
    public Changes style(String key, Object value) {
        if (key == null || key.isBlank()) throw new DisplayException(DisplayException.Reason.INVALID_VALUE, "style");
        config.set("style." + key.trim(), value);
        return this;
    }

    @Override
    public Changes skin(String skin) {
        config.set("skin", skin == null || skin.isBlank() ? null : skin.trim());
        return this;
    }

    @Override
    public Changes reactions(List<Map<String, Object>> reactions) {
        List<Map<String, Object>> copy = new ArrayList<>();
        if (reactions != null) reactions.forEach(reaction -> copy.add(new LinkedHashMap<>(reaction)));
        config.set(Reaction.KEY, copy.isEmpty() ? null : copy);
        return this;
    }

    @Override
    public Changes group(String group) {
        String clean = Groups.clean(group);
        if (group != null && !group.isBlank() && !Groups.valid(clean)) {
            throw new DisplayException(DisplayException.Reason.INVALID_VALUE, Groups.KEY + "=" + group);
        }
        Groups.set(config, clean);
        return this;
    }

    @Override
    public Changes attachTo(String target, double height) {
        if (target == null || target.isBlank()) {
            config.set(Attach.KEY, null);
            return this;
        }
        String name = target.trim().toLowerCase(Locale.ROOT);
        config.set("attach.to", name);
        config.set("attach.offset.x", 0.0D);
        config.set("attach.offset.y", height);
        config.set("attach.offset.z", 0.0D);
        DisplayObject carrier = lookup.apply(name);
        if (carrier == null) return this;
        Position at = carrier.position();
        new Position(at.world(), at.x(), at.y() + height, at.z(), at.yaw(), 0.0F).write(config);
        Groups.set(config, Groups.of(carrier.config()));
        return this;
    }

    @Override
    public Changes set(String path, Object value) {
        if (path == null || path.isBlank() || FIXED.contains(path.trim())) {
            throw new DisplayException(DisplayException.Reason.INVALID_VALUE, String.valueOf(path));
        }
        config.set(path.trim(), value);
        return this;
    }

    static Position position(Location at) {
        if (at == null || at.getWorld() == null) {
            throw new DisplayException(DisplayException.Reason.INVALID_VALUE, "position.world");
        }
        return Position.of(at);
    }
}
