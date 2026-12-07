package dev.luis.asyncDisplay.api;

import org.bukkit.Location;

import java.util.List;
import java.util.Map;

/**
 * Collects changes for one object. Every value is checked like in the editor before it is applied.
 */
public interface Changes {

    /**
     * Hologram lines in MiniMessage. Placeholders and {@code <sprite:...>} work like in the editor.
     */
    Changes text(List<String> lines);

    Changes text(String... lines);

    /**
     * Moves the object; an NPC walk path moves along.
     */
    Changes location(Location at);

    /**
     * A key below {@code style:}, e.g. {@code scale}, {@code billboard}, {@code background}, {@code view-distance}.
     */
    Changes style(String key, Object value);

    /**
     * NPC skin: a player name, {@code viewer} (each player sees their own skin), a skin image URL
     * ({@code https://...}) or a placeholder such as {@code %player_name%}.
     */
    Changes skin(String skin);

    /**
     * Replaces every reaction. Each map is one entry of {@code reactions:}, see documentation/reactions.md.
     */
    Changes reactions(List<Map<String, Object>> reactions);

    Changes group(String group);

    /**
     * Lets a hologram follow an NPC or model, {@code height} blocks above its position.
     */
    Changes attachTo(String target, double height);

    /**
     * Any yml path of the object file; {@code null} removes it. {@code type} and {@code id} cannot be changed.
     */
    Changes set(String path, Object value);
}
