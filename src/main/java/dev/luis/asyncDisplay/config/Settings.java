package dev.luis.asyncDisplay.config;

import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.editor.EditorTool;
import dev.luis.asyncDisplay.model.BedrockView;
import dev.luis.asyncDisplay.model.Lod;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.render.DisplayStyle;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public record Settings(FileConfiguration file) {

    public int tickPeriod() {
        return Math.max(1, file.getInt("render.tick-period", 1));
    }

    public int viewerCheckTicks() {
        return Math.max(1, file.getInt("render.viewer-check-ticks", 5));
    }

    public float defaultViewDistance() {
        return (float) file.getDouble("render.default-view-distance", 512.0D);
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

    public String bedrockObjectSymbol() {
        return file.getString("bedrock.object-symbol", "");
    }

    public Material toolMaterial(EditorTool tool) {
        Material material = Material.matchMaterial(file.getString("editor.tools." + tool.id() + ".material", "STICK"));
        return material == null || !material.isItem() || material.isAir() ? Material.STICK : material;
    }

    public NamespacedKey toolModel(EditorTool tool) {
        String model = file.getString("editor.tools." + tool.id() + ".model", "");
        return model.isBlank() ? null : NamespacedKey.fromString(model.toLowerCase(Locale.ROOT));
    }

    public int highlightTicks() {
        return Math.max(1, file.getInt("editor.highlight.every-ticks", 3));
    }

    public String highlightColor() {
        return file.getString("editor.highlight.color", "aqua").toLowerCase(Locale.ROOT);
    }

    public boolean editorLabels() {
        return file.getBoolean("editor.labels.enabled", true);
    }

    public String editorLabelFormat() {
        return file.getString("editor.labels.format", "<gray>{name}");
    }

    public double editorLabelOffset() {
        return file.getDouble("editor.labels.offset", 0.15D);
    }

    public DisplayStyle editorLabelStyle() {
        YamlConfiguration style = new YamlConfiguration();
        style.set("style.see-through", true);
        style.set("style.background", file.getString("editor.labels.background", "#80000000"));
        style.set("style.view-distance", file.getDouble("editor.labels.range", 32.0D));
        style.set("style.scale", file.getDouble("editor.labels.scale", 0.45D));
        return DisplayStyle.read(style, 32.0F);
    }

    public double createRange() {
        return Math.max(1.0D, file.getDouble("editor.create.range", 8.0D));
    }

    public double createSurfaceOffset() {
        return file.getDouble("editor.create.surface-offset", 0.3D);
    }

    public long landingGraceMillis() {
        return Math.max(0L, file.getLong("editor.landing-grace-millis", 10000L));
    }

    public double grabRange() {
        return file.getDouble("editor.grab-range", 24.0D);
    }

    public double hitRadius() {
        return file.getDouble("editor.hit-radius", 0.7D);
    }

    public double distanceMin() {
        return file.getDouble("editor.distance.min", 1.0D);
    }

    public double distanceMax() {
        return Math.max(distanceMin(), file.getDouble("editor.distance.max", 32.0D));
    }

    public double distanceStep() {
        return file.getDouble("editor.distance.step", 0.5D);
    }

    public double rotateStep() {
        return file.getDouble("editor.rotate-step", 7.5D);
    }

    public double scaleStep() {
        return file.getDouble("editor.scale.step", 0.1D);
    }

    public double scaleMin() {
        return Math.max(0.01D, file.getDouble("editor.scale.min", 0.1D));
    }

    public double scaleMax() {
        return Math.max(scaleMin(), file.getDouble("editor.scale.max", 16.0D));
    }

    public int actionbarTicks() {
        return Math.max(1, file.getInt("editor.actionbar-ticks", 10));
    }

    public boolean snapEnabled() {
        return file.getBoolean("editor.snap.enabled", false);
    }

    public double snapMove() {
        return file.getDouble("editor.snap.move-step", 0.5D);
    }

    public double snapAngle() {
        return file.getDouble("editor.snap.rotate-step", 15.0D);
    }

    public List<Double> snapMoveSteps() {
        return steps("editor.snap.move-steps", snapMove());
    }

    public List<Double> snapAngleSteps() {
        return steps("editor.snap.rotate-steps", snapAngle());
    }

    private List<Double> steps(String path, double fallback) {
        List<Double> steps = file.getDoubleList(path).stream().filter(step -> step > 0.0D).toList();
        return steps.isEmpty() ? List.of(fallback) : steps;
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

    public int maxPartsPerModel() {
        return Math.max(1, file.getInt("models.max-parts-per-model", 2000));
    }

    public int maxPartsPerPlayer() {
        return Math.max(0, file.getInt("models.max-parts-per-player", 1500));
    }

    public double animateDistance() {
        return Math.max(0.0D, file.getDouble("models.animate-distance", 48.0D));
    }


    public List<Lod.Level> lodLevels() {
        List<Lod.Level> levels = new ArrayList<>();
        for (Map<?, ?> level : file.getMapList("models.lod-levels")) {
            if (level.get("distance") instanceof Number distance && level.get("min-volume") instanceof Number volume) {
                levels.add(new Lod.Level(distance.doubleValue(), volume.doubleValue()));
            }
        }
        return levels;
    }

    public int bedrockMaxParts() {
        return Math.max(0, file.getInt("models.bedrock.max-parts", 300));
    }

    public BedrockView.Rules bedrockRules() {
        List<String> unseen = file.isList("models.bedrock.unseen-blocks")
                ? file.getStringList("models.bedrock.unseen-blocks")
                : List.of("air", "head", "skull", "banner", "sign", "bed", "chest", "shulker_box", "conduit",
                "decorated_pot", "light", "barrier", "structure_void");
        return new BedrockView.Rules(file.getDouble("models.bedrock.min-size", 0.4D),
                file.getDouble("models.bedrock.max-size", 1.6D),
                Math.max(0.0D, Math.min(1.0D, file.getDouble("models.bedrock.min-coverage", 0.5D))), unseen);
    }

    public double bedrockTextGap() {
        return file.getDouble("models.bedrock.text-gap", 0.35D);
    }

    public float bedrockTextScale() {
        return (float) Math.max(0.1D, file.getDouble("models.bedrock.text-scale", 1.5D));
    }

    public String bedrockTextBackground() {
        return file.getString("models.bedrock.text-background", "#b0000000");
    }

    public boolean bedrockTextShadow() {
        return file.getBoolean("models.bedrock.text-shadow", true);
    }

    public List<String> bedrockFallbackText() {
        return file.isList("models.bedrock.fallback-text")
                ? file.getStringList("models.bedrock.fallback-text")
                : List.of("<#00B0FF>{name}");
    }

    public double clickReach() {
        return Math.max(1.0D, file.getDouble("models.click.reach", 6.0D));
    }

    public boolean clickCancel() {
        return file.getBoolean("models.click.cancel-event", true);
    }

    public long clickCooldownMillis() {
        return Math.max(0L, file.getLong("models.click.cooldown-millis", 300L));
    }

    public long captureCooldownMillis() {
        return Math.max(0L, file.getLong("models.capture.cooldown-millis", 2000L));
    }

    public int defaultStepTicks() {
        return Math.max(1, file.getInt("models.default-step-ticks", 2));
    }

    public String apiUrl() {
        return file.getString("models.api.url", "https://www.block-display.com/server-api");
    }

    public int apiTimeoutSeconds() {
        return Math.max(1, file.getInt("models.api.timeout-seconds", 20));
    }

    public int apiMaxBytes() {
        return Math.max(1024, file.getInt("models.api.max-bytes", 8388608));
    }

    public double captureRadius() {
        return Math.max(0.1D, file.getDouble("models.capture.radius", 3.0D));
    }

    public double captureMaxRadius() {
        return Math.max(0.1D, file.getDouble("models.capture.max-radius", 16.0D));
    }

    public long clickDedupeMillis() {
        return Math.max(0L, file.getLong("interact.dedupe-millis", 100L));
    }

    public double textCenter() {
        return file.getDouble("interact.text-center", 0.125D);
    }

    public double maxHitboxWidth() {
        return Math.max(0.1D, file.getDouble("interact.max-hitbox-width", 6.0D));
    }

    public int skinCacheHours() {
        return Math.max(1, file.getInt("npc.skin.cache-hours", 24));
    }

    public int skinRetryMinutes() {
        return Math.max(1, file.getInt("npc.skin.retry-minutes", 10));
    }

    public int skinTimeoutSeconds() {
        return Math.max(1, file.getInt("npc.skin.timeout-seconds", 30));
    }

    public String skinTextureHost() {
        return file.getString("npc.skin.texture-host", "textures.minecraft.net");
    }

    public String skinFallbackUrl() {
        return file.getString("npc.skin.profile-fallback-url",
                "https://api.minecraftservices.com/minecraft/profile/lookup/name/");
    }

    public String skinProfileUrl() {
        return file.getString("npc.skin.profile-url", "https://api.mojang.com/users/profiles/minecraft/");
    }

    public String skinSessionUrl() {
        return file.getString("npc.skin.session-url", "https://sessionserver.mojang.com/session/minecraft/profile/");
    }

    public String mineSkinUrl() {
        return file.getString("npc.skin.mineskin-url", "https://api.mineskin.org/v2/generate");
    }

    public String mineSkinKey() {
        return "";
    }

    public double nameGap() {
        return file.getDouble("npc.name-gap", 0.2D);
    }

    public float maxHeadYaw() {
        return (float) Math.max(0.0D, Math.min(180.0D, file.getDouble("npc.look.max-head-yaw", 60.0D)));
    }

    public float bodyTurnPerTick() {
        return (float) Math.max(0.1D, file.getDouble("npc.look.body-turn-per-tick", 10.0D));
    }

    public double eyeHeight() {
        return file.getDouble("npc.eye-height", 0.9D);
    }

    public double sitOffset() {
        return file.getDouble("npc.sit-offset", 0.0D);
    }

    public float hitboxPadding() {
        return (float) Math.max(0.0D, file.getDouble("npc.hitbox-padding", 0.1D));
    }

    public int lookTicks() {
        return Math.max(1, file.getInt("npc.look-every-ticks", 2));
    }

    public double pathSpeed() {
        return file.getDouble("npc.path-speed", 2.0D);
    }

    public long npcCooldownMillis() {
        return Math.max(0L, file.getLong("npc.click-cooldown-millis", 500L));
    }

    public double[] npcSize(String type) {
        List<Double> size = file.getDoubleList("npc.sizes." + type.toLowerCase(Locale.ROOT));
        if (size.size() != 2) size = file.getDoubleList("npc.sizes.default");
        return size.size() == 2 ? new double[]{size.get(0), size.get(1)} : new double[]{0.8D, 1.8D};
    }

    public double poseHeight(String pose) {
        return file.getDouble("npc.pose-height." + pose.toLowerCase(Locale.ROOT), 1.0D);
    }

    public Emote.Timing emoteTiming(Emote emote) {
        String path = "npc.emotes." + emote.key() + ".";
        return new Emote.Timing(Math.max(1, file.getInt(path + "duration-ticks", 40)),
                Math.max(1, file.getInt(path + "interval-ticks", 6)),
                (float) file.getDouble(path + "angle", 60.0D));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public double collisionRange() {
        return Math.max(1.0D, file.getDouble("collision.range", 16.0D));
    }

    public int collisionMaxBoxes() {
        return Math.max(1, Math.min(256, file.getInt("collision.max-boxes", 24)));
    }

    public double collisionMinSize() {
        return file.getDouble("collision.min-size", 0.25D);
    }

    public double collisionMinPartSize() {
        return Math.max(0.0D, file.getDouble("collision.min-part-size", 0.3D));
    }

    public double collisionMergeSlack() {
        return Math.max(0.0D, file.getDouble("collision.merge-slack", 0.1D));
    }

    public boolean collisionStanding() {
        return file.getBoolean("collision.stand-without-kick", true);
    }

    public Object collisionDefault(ObjectType type) {
        return file.get("collision.defaults." + type.name().toLowerCase(java.util.Locale.ROOT),
                type == ObjectType.MODEL ? "BOX" : "OFF");
    }

    public boolean collisionBedrock() {
        return file.getBoolean("collision.bedrock.enabled", true);
    }

    public String collisionBedrockBlock() {
        return file.getString("collision.bedrock.block", "minecraft:barrier");
    }

    public double collisionBedrockMinOverlap() {
        return Math.max(0.0D, Math.min(1.0D, file.getDouble("collision.bedrock.min-overlap", 0.3D)));
    }

    public int collisionBedrockMaxBlocks() {
        return Math.max(0, Math.min(512, file.getInt("collision.bedrock.max-blocks", 64)));
    }

    public long collisionBedrockRefreshMillis() {
        return Math.max(250L, file.getLong("collision.bedrock.refresh-millis", 2000L));
    }
}
