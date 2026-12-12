package dev.luis.asyncDisplay.profile;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

public record Morph(int titleTicks, int collapseTicks, double collapseStagger, int unfoldStart, int unfoldTicks,
                    double unfoldStagger, int npcStart, int npcTicks) {

    public record Cue(int delay, int duration) {

        public int end() {
            return delay + duration;
        }

        public Cue reversed(int total) {
            return new Cue(total - end(), duration);
        }
    }

    public static Morph read(ConfigurationSection section) {
        ConfigurationSection root = section == null ? new MemoryConfiguration() : section;
        return new Morph(Math.max(2, root.getInt("title-ticks", 8)),
                Math.max(1, root.getInt("collapse-ticks", 5)),
                Math.max(0.0D, root.getDouble("collapse-stagger-ticks", 0.5D)),
                Math.max(0, root.getInt("unfold-start-ticks", 6)),
                Math.max(1, root.getInt("unfold-ticks", 5)),
                Math.max(0.0D, root.getDouble("unfold-stagger-ticks", 1.0D)),
                Math.max(0, root.getInt("npc-start-ticks", 6)),
                Math.max(1, root.getInt("npc-ticks", 8)));
    }

    public Cue title() {
        return new Cue(0, titleTicks);
    }

    public Cue collapse(int distance) {
        return new Cue((int) Math.round(Math.max(0, distance - 1) * collapseStagger), collapseTicks);
    }

    public Cue unfold(int order) {
        return new Cue(unfoldStart + (int) Math.round(Math.max(0, order) * unfoldStagger), unfoldTicks);
    }

    public Cue npc() {
        return new Cue(npcStart, npcTicks);
    }

    public int total(int farthestRow, int cardRows) {
        int rows = Math.max(title().end(), collapse(farthestRow).end());
        int card = cardRows > 0 ? unfold(cardRows - 1).end() : 0;
        return Math.max(rows, Math.max(card, npc().end()));
    }
}
