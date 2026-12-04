package dev.luis.asyncDisplay.render;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.LookTurn;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.npc.Texture;
import dev.luis.asyncDisplay.rig.Bone;
import dev.luis.asyncDisplay.rig.Clip;
import dev.luis.asyncDisplay.rig.EmoteLibrary;
import dev.luis.asyncDisplay.rig.MineSkinClient;
import dev.luis.asyncDisplay.rig.RigMath;
import dev.luis.asyncDisplay.rig.RigPose;
import dev.luis.asyncDisplay.rig.RigSettings;
import dev.luis.asyncDisplay.rig.RigSkins;
import dev.luis.asyncDisplay.rig.RigSpec;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

final class RigAnimator implements AutoCloseable {

    private static final String EMOTES = "rig/emotes.yml";
    private static final String THREAD = "AsyncDisplay-Rig";
    private static final String TEXTURES = "textures";
    private static final long MILLIS_PER_TICK = 50L;

    private final RigSettings settings;
    private final EmoteLibrary clips;
    private final MineSkinClient.HttpTransport transport;
    private final RigSkins skins;
    private final Map<Texture, ItemStack> heads = new ConcurrentHashMap<>();

    RigAnimator(Plugin plugin, Settings base, SkinService warnings) {
        RigSettings read = RigSettings.read(base.file(), base.skinTextureHost());
        this.settings = read;
        this.clips = load(plugin);
        Emote.register(clips.fallbacks(), clips.loops());
        this.transport = new MineSkinClient.HttpTransport(() -> read);
        this.skins = new RigSkins(plugin.getDataFolder().toPath().resolve(read.cacheFolder()), () -> read,
                new MineSkinClient(transport, () -> read), System::currentTimeMillis, warnings::warn,
                Executors.newSingleThreadScheduledExecutor(task -> {
                    Thread thread = new Thread(task, THREAD);
                    thread.setDaemon(true);
                    return thread;
                }));
    }

    private static EmoteLibrary load(Plugin plugin) {
        List<ConfigurationSection> roots = new ArrayList<>();
        try (InputStream stream = plugin.getResource(EMOTES)) {
            if (stream != null) {
                try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    roots.add(YamlConfiguration.loadConfiguration(reader));
                }
                if (!new File(plugin.getDataFolder(), EMOTES).exists()) plugin.saveResource(EMOTES, false);
            }
        } catch (IOException exception) {
            roots.clear();
        }
        File file = new File(plugin.getDataFolder(), EMOTES);
        if (file.exists()) roots.add(YamlConfiguration.loadConfiguration(file));
        return EmoteLibrary.read(roots);
    }

    RigSettings settings() {
        return settings;
    }

    Clip clip(String name) {
        return clips.get(name);
    }

    long stepMillis() {
        return settings.stepTicks() * MILLIS_PER_TICK;
    }

    RigSkins.Parts parts(Texture texture, RigSpec.Model model, String name) {
        return skins.parts(texture, model, name);
    }

    boolean far(Location eye, World world, double x, double y, double z, boolean wasFar) {
        if (eye.getWorld() != world) return wasFar;
        double dx = eye.getX() - x;
        double dy = eye.getY() - y;
        double dz = eye.getZ() - z;
        return settings.far(dx * dx + dy * dy + dz * dz, wasFar);
    }

    ItemStack head(Texture texture) {
        return heads.computeIfAbsent(texture, key -> {
            org.bukkit.inventory.ItemStack stack = new org.bukkit.inventory.ItemStack(Material.PLAYER_HEAD);
            if (stack.getItemMeta() instanceof SkullMeta meta) {
                PlayerProfile profile = Bukkit.createProfile(
                        UUID.nameUUIDFromBytes(key.value().getBytes(StandardCharsets.UTF_8)), settings.profileName());
                profile.setProperty(new ProfileProperty(TEXTURES, key.value(), key.signature()));
                meta.setPlayerProfile(profile);
                stack.setItemMeta(meta);
            }
            return SpigotConversionUtil.fromBukkitItemStack(stack);
        });
    }

    RigPose sample(Clip clip, double tick) {
        RigPose pose = new RigPose();
        if (clip != null) clip.sample(tick, pose);
        return pose;
    }

    Clip.Face face(String name) {
        Clip clip = clips.get(name);
        return clip == null ? Clip.Face.NONE : clip.face();
    }

    static float blend(long elapsedMillis, int ticks) {
        if (ticks <= 0) return 1.0F;
        double t = Math.max(0L, elapsedMillis) / (double) (ticks * MILLIS_PER_TICK);
        return t >= 1.0D ? 1.0F : (float) Easing.EASE_IN_OUT.clamped(t);
    }

    RigMath.Placement[] placements(RigPose pose, boolean walking, double walked, float body, float head,
                                   float pitch, float scale, boolean slim, float maxHeadYaw, float tilt) {
        if (walking) {
            float swing = (float) Math.sin(walked / settings.stride() * 2.0D * Math.PI);
            float leg = swing * settings.legAngle();
            float arm = swing * settings.armAngle();
            pose.rotate(Bone.RIGHT_LEG, leg, 0.0F, 0.0F)
                    .rotate(Bone.LEFT_LEG, -leg, 0.0F, 0.0F)
                    .rotate(Bone.RIGHT_ARM, -arm, 0.0F, 0.0F)
                    .rotate(Bone.LEFT_ARM, arm, 0.0F, 0.0F)
                    .rotate(Bone.RIGHT_SHIN, Math.max(0.0F, swing) * settings.kneeAngle(), 0.0F, 0.0F)
                    .rotate(Bone.LEFT_SHIN, Math.max(0.0F, -swing) * settings.kneeAngle(), 0.0F, 0.0F);
        }
        if (tilt != 0.0F) pose.rotate(Bone.ROOT, 0.0F, 0.0F, tilt);
        float own = pose.y(Bone.HEAD);
        float turned = LookTurn.clamp(own - LookTurn.wrap(head - body), maxHeadYaw);
        pose.rotate(Bone.HEAD, LookTurn.clamp(pitch, settings.maxPitch()), turned - own, 0.0F);
        return RigMath.placements(pose, body, slim, scale, settings);
    }

    @Override
    public void close() {
        skins.close();
        transport.close();
        heads.clear();
    }
}
