package dev.luis.asyncDisplay.api;

import org.bukkit.Location;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * An immutable snapshot of one object. Getters show the state at the time the snapshot was taken;
 * {@link #edit}, {@link #delete} and the runtime setters act on the live object with the same name.
 */
public interface Display {

    String name();

    DisplayKind kind();

    boolean temporary();

    String world();

    /**
     * @return the stored position, or {@code null} while its world is not loaded
     */
    Location location();

    /**
     * Hologram lines in MiniMessage, empty for other kinds.
     */
    List<String> text();

    String group();

    /**
     * NPC skin as stored: a player name, {@code viewer}, a skin image URL or a placeholder; empty if none.
     */
    String skin();

    List<Map<String, Object>> reactions();

    /**
     * Any value of the object file by its yml path, e.g. {@code style.scale}; {@code null} if unset.
     */
    Object get(String path);

    /**
     * Changes the object in one step (one undo entry for saved objects).
     * Saved objects: the future completes on AsyncDisplay's file thread.
     * Temporary objects: applied right away, the future is already complete.
     * Fails with {@link DisplayException}.
     */
    CompletableFuture<Display> edit(Consumer<Changes> changes);

    /**
     * Saved objects go to the trash folder and can be undone in game. Fails with {@link DisplayException}.
     */
    CompletableFuture<Void> delete();

    /**
     * The only players who see the object, empty while everyone does. Runtime only, never saved.
     */
    Optional<Set<UUID>> viewers();

    /**
     * Limits who sees the object; {@code null} shows it to everyone again. Runtime only, never saved.
     */
    Display viewers(Collection<UUID> viewers);

    /**
     * Gives a hologram without click reactions a hit box, so {@code ObjectClickEvent} fires for it.
     * NPCs and models are clickable anyway; on them it makes attached labels count as a click on the carrier.
     * Runtime only, never saved.
     */
    Display clickable(boolean clickable);

    /**
     * Fires {@code ObjectNearEvent} when a player comes within {@code near} blocks or leaves again, and
     * {@code ObjectLookEvent} when a player looks at it from within {@code look} blocks or looks away.
     * {@code 0} turns the check off. Runtime only, never saved.
     */
    Display watch(double near, double look);
}
