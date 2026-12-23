package dev.luis.asyncDisplay.config;

import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.editor.EditorTool;
import dev.luis.asyncDisplay.model.BedrockView;
import dev.luis.asyncDisplay.model.Lod;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.render.DisplayStyle;
import dev.luis.asyncDisplay.render.CullBox;
import dev.luis.asyncDisplay.render.EntityBudget;
import dev.luis.asyncDisplay.render.TextLod;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Settings {

    private final FileConfiguration file;
    private final Map<String, Integer> ints = new ConcurrentHashMap<>();
    private final Map<String, Long> longs = new ConcurrentHashMap<>();
    private final Map<String, Double> doubles = new ConcurrentHashMap<>();
    private final Map<String, Boolean> booleans = new ConcurrentHashMap<>();
    private final Map<String, String> strings = new ConcurrentHashMap<>();
    private volatile double clientReach = Double.NaN;
    private volatile double clientReachCone = Double.NaN;

    public Settings(FileConfiguration file) {
        this.file = file;
    }

    public FileConfiguration file() {
        return file;
    }

    private int integer(String path, int fallback) {
        Integer value = ints.get(path);
        if (value == null) {
            value = file.getInt(path, fallback);
            ints.put(path, value);
        }
        return value;
    }

    private long whole(String path, long fallback) {
        Long value = longs.get(path);
        if (value == null) {
            value = file.getLong(path, fallback);
            longs.put(path, value);
        }
        return value;
    }

    private double real(String path, double fallback) {
        Double value = doubles.get(path);
        if (value == null) {
            value = file.getDouble(path, fallback);
            doubles.put(path, value);
        }
        return value;
    }

    private boolean flag(String path, boolean fallback) {
        Boolean value = booleans.get(path);
        if (value == null) {
            value = file.getBoolean(path, fallback);
            booleans.put(path, value);
        }
        return value;
    }

    private String text(String path, String fallback) {
        if (fallback == null) return file.getString(path, null);
        String value = strings.get(path);
        if (value == null) {
            value = file.getString(path, fallback);
            if (value == null) return null;
            strings.put(path, value);
        }
        return value;
    }

    public int tickPeriod() {
        return Math.max(1, integer("render.tick-period", 1));
    }

    public int viewerCheckTicks() {
        return Math.max(1, integer("render.viewer-check-ticks", 5));
    }

    public float defaultViewDistance() {
        return (float) real("render.default-view-distance", 128.0D);
    }

    public int moveTicks() {
        return Math.max(0, integer("render.move-interpolation-ticks", 2));
    }

    public int entityIdStart() {
        return integer("render.entity-id-start", 0x60000000);
    }

    public long placeholderRefreshMillis() {
        return Math.max(50L, whole("render.placeholder-refresh-millis", 1000L));
    }

    public double placeholderDistance() {
        return Math.max(0.0D, real("render.placeholder-distance", 48.0D));
    }

    public EntityBudget.Rules budgetRules() {
        return new EntityBudget.Rules(Math.max(0, integer("render.entity-budget", 120)),
                Math.max(0.0D, real("render.budget.always-within", 8.0D)),
                Math.max(0.0D, Math.min(1.0D, real("render.budget.behind-weight", 0.35D))),
                Math.max(0.0D, real("render.budget.hysteresis", 0.3D)),
                Math.max(0, integer("render.budget.changes-per-check", 6)));
    }

    public TextLod textLod() {
        return new TextLod(Math.max(0.0D, real("render.text-lod-distance", 40.0D)),
                Math.max(0.0D, real("render.text-lod.hysteresis", 4.0D)),
                Math.max(1, integer("render.text-lod.lines", 2)),
                flag("render.text-lod.shadow-off", true));
    }

    public boolean foldCache() {
        return flag("render.fold-cache", true);
    }

    public boolean mergeLines() {
        return flag("render.merge-lines.enabled", true);
    }

    public double mergeTolerance() {
        return Math.max(0.0D, real("render.merge-lines.spacing-tolerance", 0.03D));
    }

    public double lodHysteresis() {
        return Math.max(0.0D, real("models.lod-hysteresis", 3.0D));
    }

    public double rowHeight() {
        return real("render.row-height", 0.27D);
    }

    public long watchMillis() {
        return Math.max(100L, whole("store.watch-millis", 1000L));
    }

    public long shutdownWaitMillis() {
        return Math.max(0L, whole("render.shutdown-wait-millis", 2000L));
    }

    public long fullScanMillis() {
        return Math.max(1000L, whole("store.full-scan-millis", 30000L));
    }

    public int undoLimit() {
        return Math.max(1, integer("store.undo-limit", 50));
    }

    public boolean bedrockEnabled() {
        return flag("bedrock.enabled", true);
    }

    public double bedrockSpacing() {
        return real("bedrock.line-spacing", 0.28D);
    }

    public String bedrockObjectSymbol() {
        return text("bedrock.object-symbol", "");
    }

    public Material toolMaterial(EditorTool tool) {
        Material material = Material.matchMaterial(text("editor.tools." + tool.id() + ".material", "STICK"));
        return material == null || !material.isItem() || material.isAir() ? Material.STICK : material;
    }

    public NamespacedKey toolModel(EditorTool tool) {
        String model = text("editor.tools." + tool.id() + ".model", "");
        return model.isBlank() ? null : NamespacedKey.fromString(model.toLowerCase(Locale.ROOT));
    }

    public int highlightTicks() {
        return Math.max(1, integer("editor.highlight.every-ticks", 3));
    }

    public String highlightColor() {
        return text("editor.highlight.color", "aqua").toLowerCase(Locale.ROOT);
    }

    public boolean editorLabels() {
        return flag("editor.labels.enabled", true);
    }

    public String editorLabelFormat() {
        return text("editor.labels.format", "<gray>{name}");
    }

    public double editorLabelOffset() {
        return real("editor.labels.offset", 0.15D);
    }

    public DisplayStyle editorLabelStyle() {
        YamlConfiguration style = new YamlConfiguration();
        style.set("style.see-through", true);
        style.set("style.background", text("editor.labels.background", "#80000000"));
        style.set("style.view-distance", real("editor.labels.range", 32.0D));
        style.set("style.scale", real("editor.labels.scale", 0.45D));
        return DisplayStyle.read(style, 32.0F);
    }

    public double createRange() {
        return Math.max(1.0D, real("editor.create.range", 8.0D));
    }

    public double createSurfaceOffset() {
        return real("editor.create.surface-offset", 0.3D);
    }

    public long landingGraceMillis() {
        return Math.max(0L, whole("editor.landing-grace-millis", 10000L));
    }

    public double grabRange() {
        return real("editor.grab-range", 24.0D);
    }

    public double hitRadius() {
        return real("editor.hit-radius", 0.7D);
    }

    public double distanceMin() {
        return real("editor.distance.min", 1.0D);
    }

    public double distanceMax() {
        return Math.max(distanceMin(), real("editor.distance.max", 32.0D));
    }

    public double distanceStep() {
        return real("editor.distance.step", 0.5D);
    }

    public double rotateStep() {
        return real("editor.rotate-step", 7.5D);
    }

    public double scaleStep() {
        return real("editor.scale.step", 0.1D);
    }

    public double scaleMin() {
        return Math.max(0.01D, real("editor.scale.min", 0.1D));
    }

    public double scaleMax() {
        return Math.max(scaleMin(), real("editor.scale.max", 16.0D));
    }

    public int actionbarTicks() {
        return Math.max(1, integer("editor.actionbar-ticks", 10));
    }

    public boolean snapEnabled() {
        return flag("editor.snap.enabled", false);
    }

    public double snapMove() {
        return real("editor.snap.move-step", 0.5D);
    }

    public double snapAngle() {
        return real("editor.snap.rotate-step", 15.0D);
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
        return real("create.distance", 3.0D);
    }

    public double createWallGap() {
        return Math.max(0.0D, real("create.wall-gap", 0.6D));
    }

    public int dialogWidth() {
        return clamp(integer("dialog.input-width", 300), 1, 1024);
    }

    public int dialogTextLength() {
        return Math.max(32, integer("dialog.text-max-length", 8000));
    }

    public int dialogTextHeight() {
        return clamp(integer("dialog.multiline-height", 100), 32, 512);
    }

    public int dialogButtonWidth() {
        return clamp(integer("dialog.button-width", 150), 1, 1024);
    }

    public int dialogColumns() {
        return Math.max(1, integer("dialog.columns", 2));
    }

    public long dialogCloseDelayTicks() {
        return Math.max(1, integer("dialog.close-delay-ticks", 4));
    }

    public int dialogMinutes() {
        return Math.max(1, integer("dialog.callback-minutes", 30));
    }

    public int maxPartsPerModel() {
        return Math.max(1, integer("models.max-parts-per-model", 2000));
    }

    public int maxPartsPerPlayer() {
        return Math.max(0, integer("models.max-parts-per-player", 1500));
    }

    public double animateDistance() {
        return Math.max(0.0D, real("models.animate-distance", 32.0D));
    }


    public List<Lod.Level> lodLevels() {
        if (!file.isList("models.lod-levels")) {
            return List.of(new Lod.Level(16.0D, 0.002D), new Lod.Level(28.0D, 0.01D), new Lod.Level(40.0D, 0.03D));
        }
        List<Lod.Level> levels = new ArrayList<>();
        for (Map<?, ?> level : file.getMapList("models.lod-levels")) {
            if (level.get("distance") instanceof Number distance && level.get("min-volume") instanceof Number volume) {
                levels.add(new Lod.Level(distance.doubleValue(), volume.doubleValue()));
            }
        }
        return levels;
    }

    public int bedrockMaxParts() {
        return Math.max(0, integer("models.bedrock.max-parts", 300));
    }

    public BedrockView.Rules bedrockRules() {
        List<String> unseen = file.isList("models.bedrock.unseen-blocks")
                ? file.getStringList("models.bedrock.unseen-blocks")
                : List.of("air", "head", "skull", "banner", "sign", "bed", "chest", "shulker_box", "conduit",
                "decorated_pot", "light", "barrier", "structure_void");
        return new BedrockView.Rules(real("models.bedrock.min-size", 0.4D),
                real("models.bedrock.max-size", 1.6D),
                Math.max(0.0D, Math.min(1.0D, real("models.bedrock.min-coverage", 0.5D))), unseen);
    }

    public double bedrockTextGap() {
        return real("models.bedrock.text-gap", 0.35D);
    }

    public float bedrockTextScale() {
        return (float) Math.max(0.1D, real("models.bedrock.text-scale", 1.5D));
    }

    public String bedrockTextBackground() {
        return text("models.bedrock.text-background", "#b0000000");
    }

    public boolean bedrockTextShadow() {
        return flag("models.bedrock.text-shadow", true);
    }

    public List<String> bedrockFallbackText() {
        return file.isList("models.bedrock.fallback-text")
                ? file.getStringList("models.bedrock.fallback-text")
                : List.of();
    }

    public double clickReach() {
        return Math.max(1.0D, real("models.click.reach", 6.0D));
    }

    public long captureCooldownMillis() {
        return Math.max(0L, whole("models.capture.cooldown-millis", 2000L));
    }

    public int defaultStepTicks() {
        return Math.max(1, integer("models.default-step-ticks", 2));
    }

    public String apiUrl() {
        return text("models.api.url", "https://www.block-display.com/server-api");
    }

    public int apiTimeoutSeconds() {
        return Math.max(1, integer("models.api.timeout-seconds", 20));
    }

    public int apiMaxBytes() {
        return Math.max(1024, integer("models.api.max-bytes", 8388608));
    }

    public double captureRadius() {
        return Math.max(0.1D, real("models.capture.radius", 3.0D));
    }

    public double captureMaxRadius() {
        return Math.max(0.1D, real("models.capture.max-radius", 16.0D));
    }

    public double clientReach() {
        double known = clientReach;
        if (Double.isNaN(known)) clientReach = known = Math.max(0.0D, real("life.click.client-reach", 6.0D));
        return known;
    }

    public boolean lookHint() {
        return flag("look-hint.enabled", true);
    }

    public int lookHintTicks() {
        return Math.max(1, integer("look-hint.check-ticks", 2));
    }

    public boolean cull() {
        return flag("render.cull.enabled", true);
    }

    public double cullFactor() {
        return Math.max(1.0D, real("render.cull.factor", 1.25D));
    }

    public double cullMargin() {
        return Math.max(0.0D, real("render.cull.margin", 0.5D));
    }

    public CullBox rigCull(double scale) {
        if (!cull()) return CullBox.OFF;
        return CullBox.fixed(Math.max(0.0D, real("npc.rig.cull-half-width", 1.2D)) * scale,
                Math.max(0.0D, real("npc.rig.cull-height", 2.4D)) * scale, cullFactor(), cullMargin());
    }

    public int conditionRefreshTicks() {
        return Math.max(1, integer("conditions.refresh-ticks", 20));
    }

    public long lookHintRefreshMillis() {
        return Math.max(0L, whole("look-hint.refresh-millis", 2000L));
    }

    public double clientReachCone() {
        double known = clientReachCone;
        if (Double.isNaN(known)) {
            double degrees = real("life.click.client-reach-cone", 30.0D);
            known = degrees <= 0.0D ? 2.0D : Math.cos(Math.toRadians(Math.min(180.0D, degrees)));
            clientReachCone = known;
        }
        return known;
    }

    public double entityGuardSlack() {
        return Math.max(0.0D, real("life.click.entity-guard-slack", 1.0D));
    }

    public long clickDedupeMillis() {
        return Math.max(0L, whole("interact.dedupe-millis", 100L));
    }

    public double textCenter() {
        return real("interact.text-center", 0.125D);
    }

    public double maxHitboxWidth() {
        return Math.max(0.1D, real("interact.max-hitbox-width", 6.0D));
    }

    public int skinCacheHours() {
        return Math.max(1, integer("npc.skin.cache-hours", 24));
    }

    public int skinRetryMinutes() {
        return Math.max(1, integer("npc.skin.retry-minutes", 10));
    }

    public int skinTimeoutSeconds() {
        return Math.max(1, integer("npc.skin.timeout-seconds", 30));
    }

    public String skinTextureHost() {
        return text("npc.skin.texture-host", "textures.minecraft.net");
    }

    public String skinFallbackUrl() {
        return text("npc.skin.profile-fallback-url",
                "https://api.minecraftservices.com/minecraft/profile/lookup/name/");
    }

    public String skinProfileUrl() {
        return text("npc.skin.profile-url", "https://api.mojang.com/users/profiles/minecraft/");
    }

    public String skinSessionUrl() {
        return text("npc.skin.session-url", "https://sessionserver.mojang.com/session/minecraft/profile/");
    }

    public String mineSkinUrl() {
        return text("npc.skin.mineskin-url", "https://api.mineskin.org/v2/generate");
    }

    public String mineSkinSkinUrl() {
        return text("npc.skin.mineskin-skin-url", "https://api.mineskin.org/v2/skins/");
    }

    public String mineSkinKey() {
        return text("npc.rig.mineskin-key", "");
    }

    public double nameGap() {
        return real("npc.name-gap", 0.2D);
    }

    public float maxHeadYaw() {
        return (float) Math.max(0.0D, Math.min(180.0D, real("npc.look.max-head-yaw", 60.0D)));
    }

    public float bodyTurnPerTick() {
        return (float) Math.max(0.1D, real("npc.look.body-turn-per-tick", 10.0D));
    }

    public double eyeHeight() {
        return real("npc.eye-height", 0.9D);
    }

    private double boardAnimate = Double.NaN;

    public double boardAnimateDistance() {
        double value = boardAnimate;
        if (Double.isNaN(value)) {
            value = Math.max(0.0D, real("render.animate-distance", 32.0D));
            boardAnimate = value;
        }
        return value;
    }

    public double seatNpcDrop(boolean rig) {
        return real(rig ? "seats.npc.rig-drop" : "seats.npc.plain-drop", 0.0D);
    }

    public String seatRigClip() {
        return file.getString("seats.npc.rig-clip", "sitting");
    }

    public double sitOffset() {
        return real("npc.sit-offset", 0.0D);
    }

    public float hitboxPadding() {
        return (float) Math.max(0.0D, real("npc.hitbox-padding", 0.1D));
    }

    public int lookTicks() {
        return Math.max(1, integer("npc.look-every-ticks", 2));
    }

    public double pathSpeed() {
        return real("npc.path-speed", 2.0D);
    }


    public double[] npcSize(String type) {
        List<Double> size = file.getDoubleList("npc.sizes." + type.toLowerCase(Locale.ROOT));
        if (size.size() != 2) size = file.getDoubleList("npc.sizes.default");
        return size.size() == 2 ? new double[]{size.get(0), size.get(1)} : new double[]{0.8D, 1.8D};
    }

    public double poseHeight(String pose) {
        return real("npc.pose-height." + pose.toLowerCase(Locale.ROOT), 1.0D);
    }

    public Emote.Timing emoteTiming(Emote emote) {
        String path = "npc.emotes." + emote.key() + ".";
        String base = "npc.emotes." + emote.baseKey() + ".";
        return new Emote.Timing(Math.max(1, integer(path + "duration-ticks", integer(base + "duration-ticks", 40))),
                Math.max(1, integer(path + "interval-ticks", integer(base + "interval-ticks", 6))),
                (float) real(path + "angle", real(base + "angle", 60.0D)));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public double collisionRange() {
        return Math.max(1.0D, real("collision.range", 16.0D));
    }

    public int collisionMaxBoxes() {
        return Math.max(1, Math.min(256, integer("collision.max-boxes", 24)));
    }

    public double collisionMinSize() {
        return real("collision.min-size", 0.25D);
    }

    public double collisionMinPartSize() {
        return Math.max(0.0D, real("collision.min-part-size", 0.3D));
    }

    public double collisionMergeSlack() {
        return Math.max(0.0D, real("collision.merge-slack", 0.1D));
    }

    public boolean collisionStanding() {
        return flag("collision.stand-without-kick", true);
    }

    public Object collisionDefault(ObjectType type) {
        return file.get("collision.defaults." + type.name().toLowerCase(java.util.Locale.ROOT),
                type == ObjectType.MODEL ? "BOX" : "OFF");
    }

    public boolean collisionBedrock() {
        return flag("collision.bedrock.enabled", true);
    }

    public String collisionBedrockBlock() {
        return text("collision.bedrock.block", "minecraft:barrier");
    }

    public double collisionBedrockMinOverlap() {
        return Math.max(0.0D, Math.min(1.0D, real("collision.bedrock.min-overlap", 0.3D)));
    }

    public int collisionBedrockMaxBlocks() {
        return Math.max(0, Math.min(512, integer("collision.bedrock.max-blocks", 64)));
    }

    public long collisionBedrockRefreshMillis() {
        return Math.max(250L, whole("collision.bedrock.refresh-millis", 2000L));
    }
}
