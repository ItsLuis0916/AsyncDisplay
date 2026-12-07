package dev.luis.asyncDisplay.bridge;

import dev.luis.asyncDisplay.api.Changes;
import dev.luis.asyncDisplay.api.Display;
import dev.luis.asyncDisplay.api.DisplayKind;
import dev.luis.asyncDisplay.life.Reaction;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Groups;
import dev.luis.asyncDisplay.render.ApiHooks;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

final class DisplayView implements Display {

    interface Actions {
        CompletableFuture<Display> edit(String name, Consumer<Changes> changes);

        CompletableFuture<Void> delete(String name);

        void watch(String name, double near, double look);
    }

    private final DisplayObject object;
    private final boolean temporary;
    private final Actions actions;
    private YamlConfiguration config;

    DisplayView(DisplayObject object, boolean temporary, Actions actions) {
        this.object = object;
        this.temporary = temporary;
        this.actions = actions;
    }

    static DisplayKind kind(DisplayObject object) {
        return DisplayKind.valueOf(object.type().name());
    }

    private synchronized YamlConfiguration config() {
        if (config == null) config = object.config();
        return config;
    }

    @Override
    public String name() {
        return object.name();
    }

    @Override
    public DisplayKind kind() {
        return kind(object);
    }

    @Override
    public boolean temporary() {
        return temporary;
    }

    @Override
    public String world() {
        return object.position().world();
    }

    @Override
    public Location location() {
        World world = Bukkit.getWorld(world());
        return world == null ? null : object.position().toLocation(world);
    }

    @Override
    public List<String> text() {
        return kind() == DisplayKind.HOLOGRAM ? List.copyOf(config().getStringList("text")) : List.of();
    }

    @Override
    public String group() {
        return Groups.of(config());
    }

    @Override
    public String skin() {
        return config().getString("skin", "");
    }

    @Override
    public List<Map<String, Object>> reactions() {
        List<Map<String, Object>> copy = new ArrayList<>();
        for (Map<?, ?> raw : config().getMapList(Reaction.KEY)) {
            Map<String, Object> entry = new LinkedHashMap<>();
            raw.forEach((key, value) -> entry.put(String.valueOf(key), value));
            copy.add(entry);
        }
        return copy;
    }

    @Override
    public Object get(String path) {
        if (path == null) return null;
        Object value = config().get(path);
        return value instanceof ConfigurationSection section ? section.getValues(true) : value;
    }

    @Override
    public CompletableFuture<Display> edit(Consumer<Changes> changes) {
        return actions.edit(name(), changes);
    }

    @Override
    public CompletableFuture<Void> delete() {
        return actions.delete(name());
    }

    @Override
    public Optional<Set<UUID>> viewers() {
        return Optional.ofNullable(ApiHooks.audience(name()));
    }

    @Override
    public Display viewers(Collection<UUID> viewers) {
        ApiHooks.audience(name(), viewers);
        return this;
    }

    @Override
    public Display clickable(boolean clickable) {
        ApiHooks.clickable(name(), clickable);
        return this;
    }

    @Override
    public Display watch(double near, double look) {
        actions.watch(name(), near, look);
        return this;
    }

    @Override
    public String toString() {
        return "Display[" + name() + "]";
    }
}
