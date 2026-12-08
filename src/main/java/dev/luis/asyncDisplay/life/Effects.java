package dev.luis.asyncDisplay.life;

import org.bukkit.entity.Player;

public interface Effects {

    void play(Player player, Reaction reaction, Target target);

    default void actionbar(Player player, Reaction reaction) {
    }

    default void bossbar(Player player, String key, Reaction reaction) {
    }
}
