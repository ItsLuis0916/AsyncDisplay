package dev.luis.asyncDisplay.config;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

public record Settings(FileConfiguration file) {

    public int tickPeriod() {
        return Math.max(1, file.getInt("render.tick-period", 1));
    }

    public int viewerCheckTicks() {
        return Math.max(1, file.getInt("render.viewer-check-ticks", 5));
    }

    public float defaultViewDistance() {
        return (float) file.getDouble("render.default-view-distance", 48.0D);
    }

    public int moveTicks() {
        return Math.max(0, file.getInt("render.move-interpolation-ticks", 2));
    }

    public int entityIdStart() {
        return file.getInt("render.entity-id-start", 0x60000000);
    }

    public long placeholderRefreshMillis() {
        return Math.max(50L, file.getLong("render.placeholder-refresh-millis", 1000L));
    }

    public double rowHeight() {
        return file.getDouble("render.row-height", 0.27D);
    }

    public long watchMillis() {
        return Math.max(100L, file.getLong("store.watch-millis", 1000L));
    }

    public int undoLimit() {
        return Math.max(1, file.getInt("store.undo-limit", 50));
    }

    public boolean bedrockEnabled() {
        return file.getBoolean("bedrock.enabled", true);
    }

    public double bedrockSpacing() {
        return file.getDouble("bedrock.line-spacing", 0.28D);
    }

    public Material wandMaterial() {
        Material material = Material.matchMaterial(file.getString("wand.material", "BLAZE_ROD"));
        return material == null || !material.isItem() ? Material.BLAZE_ROD : material;
    }

    public double grabRange() {
        return file.getDouble("wand.grab-range", 24.0D);
    }

    public double hitRadius() {
        return file.getDouble("wand.hit-radius", 0.7D);
    }

    public double distanceMin() {
        return file.getDouble("wand.distance.min", 1.0D);
    }

    public double distanceMax() {
        return Math.max(distanceMin(), file.getDouble("wand.distance.max", 32.0D));
    }

    public double distanceStep() {
        return file.getDouble("wand.distance.step", 0.5D);
    }

    public double rotateStep() {
        return file.getDouble("wand.rotate-step", 7.5D);
    }

    public double scaleStep() {
        return file.getDouble("wand.scale.step", 0.1D);
    }

    public double scaleMin() {
        return Math.max(0.01D, file.getDouble("wand.scale.min", 0.1D));
    }

    public double scaleMax() {
        return Math.max(scaleMin(), file.getDouble("wand.scale.max", 16.0D));
    }

    public int actionbarTicks() {
        return Math.max(1, file.getInt("wand.actionbar-ticks", 10));
    }

    public boolean sneakLeftUndo() {
        return file.getBoolean("wand.sneak-left-undo", true);
    }

    public double spawnDistance() {
        return file.getDouble("create.distance", 3.0D);
    }

    public int dialogWidth() {
        return clamp(file.getInt("dialog.input-width", 300), 1, 1024);
    }

    public int dialogTextLength() {
        return Math.max(32, file.getInt("dialog.text-max-length", 8000));
    }

    public int dialogTextHeight() {
        return clamp(file.getInt("dialog.multiline-height", 100), 32, 512);
    }

    public int dialogButtonWidth() {
        return clamp(file.getInt("dialog.button-width", 150), 1, 1024);
    }

    public int dialogColumns() {
        return Math.max(1, file.getInt("dialog.columns", 2));
    }

    public int dialogPageSize() {
        return Math.max(1, file.getInt("dialog.objects-per-page", 20));
    }

    public int dialogMinutes() {
        return Math.max(1, file.getInt("dialog.callback-minutes", 30));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
