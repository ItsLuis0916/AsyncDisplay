package dev.luis.asyncDisplay.render;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.npc.Texture;
import dev.luis.asyncDisplay.rig.Bone;
import dev.luis.asyncDisplay.rig.Clip;
import dev.luis.asyncDisplay.rig.EmoteLibrary;
import dev.luis.asyncDisplay.rig.MineSkinClient;
import dev.luis.asyncDisplay.rig.Piece;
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
import org.joml.Matrix4f;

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
    private static final float HALF_TURN = 180.0F;
    private static final float FULL_TURN = 360.0F;
    private static final Piece[] PIECES = Piece.values();

    private final RigSettings settings;
    private final EmoteLibrary clips;
    private final MineSkinClient.HttpTransport transport;
    private final RigSkins skins;
    private final Map<Texture, ItemStack> heads = new ConcurrentHashMap<>();

    RigAnimator(Plugin plugin, Settings base, SkinService warnings) {
        RigSettings read = RigSettings.read(base.file(), base.skinTextureHost());
        this.settings = read;
        this.clips = load(plugin);
        Emote.register(clips.fallbacks());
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

    int count(Location eye, World world, double x, double y, double z) {
        if (settings.lodDistance() <= 0.0D) return PIECES.length;
        if (eye.getWorld() != world) return Piece.coreCount();
        double dx = eye.getX() - x;
        double dy = eye.getY() - y;
        double dz = eye.getZ() - z;
        double limit = settings.lodDistance() * settings.lodDistance();
        return dx * dx + dy * dy + dz * dz > limit ? Piece.coreCount() : PIECES.length;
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

    RigMath.Placement[] placements(Clip clip, double tick, boolean walking, double walked, float body, float head,
                                   float pitch, float scale, boolean slim) {
        RigPose pose = new RigPose();
        if (clip != null) clip.sample(tick, pose);
        if (walking) {
            float swing = (float) Math.sin(walked / settings.stride() * 2.0D * Math.PI);
            float leg = swing * settings.legAngle();
            float arm = swing * settings.armAngle();
            pose.rotate(Bone.RIGHT_LEG, leg, 0.0F, 0.0F)
                    .rotate(Bone.LEFT_LEG, -leg, 0.0F, 0.0F)
                    .rotate(Bone.RIGHT_ARM, -arm, 0.0F, 0.0F)
                    .rotate(Bone.LEFT_ARM, arm, 0.0F, 0.0F);
        }
        float limit = settings.maxPitch();
        pose.rotate(Bone.HEAD, Math.max(-limit, Math.min(limit, pitch)), -wrap(head - body), 0.0F);
        Matrix4f[] bones = RigMath.bones(pose, body);
        RigMath.Placement[] result = new RigMath.Placement[PIECES.length];
        for (Piece piece : PIECES) {
            result[piece.ordinal()] = RigMath.place(piece, slim, bones, scale, settings.head());
        }
        return result;
    }

    static float wrap(float degrees) {
        float value = degrees % FULL_TURN;
        if (value > HALF_TURN) value -= FULL_TURN;
        if (value < -HALF_TURN) value += FULL_TURN;
        return value;
    }

    @Override
    public void close() {
        skins.close();
        transport.close();
        heads.clear();
    }
}
