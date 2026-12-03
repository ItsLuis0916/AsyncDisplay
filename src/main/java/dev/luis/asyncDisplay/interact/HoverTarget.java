package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import org.bukkit.Location;

public record HoverTarget(String boardKey,
                          AnimationSettings settings,
                          PageLine line,
                          ViewerSession session,
                          Location origin) {
}
