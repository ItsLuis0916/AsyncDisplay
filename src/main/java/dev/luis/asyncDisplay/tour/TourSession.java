package dev.luis.asyncDisplay.tour;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.attribute.Attributes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCamera;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChangeGameState;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityAnimation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAttributes;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.npc.LegacySkin;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.npc.Texture;
import dev.luis.asyncDisplay.render.EntityIds;
import dev.luis.asyncDisplay.render.PacketDisplay;
import dev.luis.asyncDisplay.sound.SoundCue;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

final class TourSession {

    enum Reason {
        FINISHED,
        SKIPPED,
        QUIT,
        DEATH,
        WORLD,
        INTERRUPTED,
        RELOAD,
        DISABLE
    }

    private static final int IDX_FLAGS = 0;
    private static final int IDX_NO_GRAVITY = 5;
    private static final int IDX_ARMOR_FLAGS = 15;
    private static final int IDX_SKIN_PARTS = 16;
    private static final byte FLAG_INVISIBLE = 0x20;
    private static final byte ARMOR_MARKER = 0x10;
    private static final double MAX_STEP = 7.0D;

    private final Plugin plugin;
    private final TourManager manager;
    private final Player player;
    private final TourConfig tour;
    private final Tuning tuning;
    private final Supplier<Messages> messages;
    private final Supplier<SkinService> skins;
    private final int first;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final int cameraId = EntityIds.next();
    private final int npcId = EntityIds.next();
    private final UUID npcUuid = UUID.randomUUID();
    private final String npcProfile = "tour" + Integer.toHexString(npcId & 0xFFFFF);
    private final Keys keys;
    private final SoundCue wordSound;
    private final Component hint;
    private final Component hintPaused;

    private Flow flow;
    private Narrator narrator;
    private ScheduledTask task;
    private ItemDisplay seat;
    private World world;
    private Location origin;
    private Station.Spot home;
    private PacketDisplay bubble;
    private boolean bubbleShown;
    private boolean invisibleBefore;
    private boolean invulnerableBefore;
    private boolean flagsTouched;
    private boolean cameraOn;
    private boolean npcOn;
    private long last;
    private long lastHint;
    private long lastBar;
    private boolean barShown;
    private boolean pausedShown;
    private boolean decay;
    private boolean skipped;
    private float lastNpcYaw = Float.NaN;
    private int lastShown = -1;
    private int lastPage = -1;

    private double cx;
    private double cy;
    private double cz;
    private float cyaw;
    private float cpitch;
    private Station.Spot flightFrom;
    private Station.Spot flightTo;
    private double offYaw;
    private double offPitch;
    private float lastYaw;
    private float lastPitch;
    private float sentYaw = Float.NaN;
    private float sentPitch = Float.NaN;
    private double sentX = Double.NaN;
    private double sentY;
    private double sentZ;

    private double nx;
    private double ny;
    private double nz;
    private float nyaw;
    private double npcFromX;
    private double npcFromY;
    private double npcFromZ;
    private Station.Spot npcTo;
    private double npcSentX;
    private double npcSentY;
    private double npcSentZ;

    TourSession(Plugin plugin, TourManager manager, Player player, TourConfig tour, Tuning tuning,
                Supplier<Messages> messages, Supplier<SkinService> skins, int first) {
        this.plugin = plugin;
        this.manager = manager;
        this.player = player;
        this.tour = tour;
        this.tuning = tuning;
        this.messages = messages;
        this.skins = skins;
        this.first = first;
        this.keys = new Keys(tuning.debounceMillis(), tuning.exitHoldMillis());
        this.wordSound = SoundCue.parse(tuning.wordSound());
        this.hint = messages.get().text("tour.hint");
        this.hintPaused = messages.get().text("tour.hint-paused");
    }

    Player player() {
        return player;
    }

    boolean start() {
        origin = player.getLocation().clone();
        world = origin.getWorld();
        Location eye = player.getEyeLocation();
        home = new Station.Spot(eye.getX(), eye.getY(), eye.getZ(), origin.getYaw(), origin.getPitch());
        double yawRadians = Math.toRadians(origin.getYaw());
        cx = home.x() - Math.sin(yawRadians) * tuning.startForward();
        cy = home.y();
        cz = home.z() + Math.cos(yawRadians) * tuning.startForward();
        cyaw = home.yaw();
        cpitch = home.pitch();
        lastYaw = player.getYaw();
        lastPitch = player.getPitch();
        invisibleBefore = player.isInvisible();
        invulnerableBefore = player.isInvulnerable();
        manager.mark(player, invisibleBefore, invulnerableBefore);
        flagsTouched = true;
        player.setInvulnerable(true);
        player.setInvisible(true);
        seat = world.spawn(origin, ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.setVisibleByDefault(false);
        });
        player.showEntity(plugin, seat);
        if (!seat.addPassenger(player)) {
            end(Reason.INTERRUPTED);
            return false;
        }
        manager.hideFromOthers(player);
        spawnCamera();
        spawnNpc();
        cameraOn = true;
        send(new WrapperPlayServerCamera(cameraId));
        send(new WrapperPlayServerChangeGameState(WrapperPlayServerChangeGameState.Reason.CHANGE_GAME_MODE, 3.0F));
        flow = new Flow(tour.stations().size(), first, this::flyMillis, this::holdMillis, tuning.exitFlyMillis());
        last = System.nanoTime();
        player.sendActionBar(hint);
        lastHint = last;
        task = player.getScheduler().runAtFixedRate(plugin, run -> tick(), () -> end(Reason.QUIT), 1L, 1L);
        if (task == null) {
            end(Reason.INTERRUPTED);
            return false;
        }
        return true;
    }

    private int flyMillis(int index) {
        return index >= tour.stations().size() ? 1800 : tour.stations().get(index).flyMillis();
    }

    private int holdMillis(int index) {
        return index >= tour.stations().size() ? 0 : tour.stations().get(index).holdMillis();
    }

    void input(Input input) {
        if (closed.get() || flow == null) return;
        apply(keys.update(input.isForward(), input.isLeft(), input.isRight(), input.isJump(), input.isSneak(),
                System.currentTimeMillis()));
    }

    void skip() {
        if (closed.get() || flow == null) return;
        flow.exit();
        skipped = true;
    }

    private void apply(int pressed) {
        if (pressed == 0) return;
        if ((pressed & Keys.EXIT) != 0) skip();
        if ((pressed & Keys.NEXT) != 0) flow.next();
        if ((pressed & Keys.PREVIOUS) != 0) flow.previous();
        if ((pressed & Keys.PAUSE) != 0) flow.togglePause();
    }

    private void tick() {
        if (closed.get()) return;
        try {
            step();
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Tour stopped for " + player.getName() + ": " + exception);
            end(Reason.INTERRUPTED);
        }
    }

    private void step() {
        if (!player.isOnline() || !player.isInsideVehicle() || seat == null || !seat.isValid()) {
            end(player.isDead() ? Reason.DEATH : Reason.INTERRUPTED);
            return;
        }
        if (!player.getWorld().equals(world)) {
            end(Reason.WORLD);
            return;
        }
        long nanos = System.nanoTime();
        double millis = Math.min(100.0D, (nanos - last) / 1_000_000.0D);
        last = nanos;
        Input input = player.getCurrentInput();
        long now = System.currentTimeMillis();
        apply(keys.update(input.isForward(), input.isLeft(), input.isRight(), input.isJump(), input.isSneak(), now));
        if (closed.get()) return;
        double speed = keys.fast() ? tuning.fastFactor() : 1.0D;
        flow.tick(millis, speed, narrator == null || narrator.done());
        int events = flow.take();
        if ((events & Flow.FLIGHT) != 0) beginFlight();
        if ((events & Flow.HOLDING) != 0) beginHold();
        if ((events & Flow.FINISHED) != 0) {
            end(skipped ? Reason.SKIPPED : Reason.FINISHED);
            return;
        }
        if (narrator != null && !flow.paused()) narrator.tick(millis, speed);
        moveCamera(millis);
        moveNpc();
        speak();
        hints();
    }

    private void beginFlight() {
        flightFrom = new Station.Spot(cx, cy, cz, cyaw, cpitch);
        flightTo = flow.outro() ? home : tour.stations().get(flow.target()).camera();
        decay = true;
        narrator = null;
        hideBubble();
        Station.Spot spot = flow.outro() ? null : tour.stations().get(flow.target()).npc();
        npcFromX = nx;
        npcFromY = ny;
        npcFromZ = nz;
        npcTo = spot;
    }

    private void beginHold() {
        decay = false;
        Station station = tour.stations().get(flow.target());
        if (npcTo != null) place(npcTo.x(), npcTo.y(), npcTo.z(), npcTo.yaw());
        List<String> pages = new ArrayList<>();
        for (String raw : station.text()) {
            pages.add(Placeholders.apply(player, raw.replace("{player}", player.getName())));
        }
        narrator = new Narrator(pages, tuning.typeStepMillis(), tuning.pageGapMillis());
        for (String raw : station.sounds()) cue(SoundCue.parse(raw), cx, cy, cz);
        if (!pages.isEmpty()) {
            showBubble();
            send(new WrapperPlayServerEntityAnimation(npcId, WrapperPlayServerEntityAnimation.EntityAnimationType.SWING_MAIN_ARM));
        }
    }

    private void cue(SoundCue cue, double x, double y, double z) {
        if (cue == null) return;
        player.playSound(new Location(world, x, y, z), cue.key(), cue.volume(), cue.pitch());
    }

    private void moveCamera(double millis) {
        Station.Spot from = flightFrom;
        Station.Spot to = flightTo;
        float baseYaw = cyaw;
        float basePitch = cpitch;
        if (to != null) {
            double eased = flow.phase() == Flow.Phase.FLY ? Ease.inOut(flow.progress()) : 1.0D;
            cx = Ease.lerp(from.x(), to.x(), eased);
            cy = Ease.lerp(from.y(), to.y(), eased);
            cz = Ease.lerp(from.z(), to.z(), eased);
            baseYaw = Ease.lerpAngle(from.yaw(), to.yaw(), eased);
            basePitch = (float) Ease.lerp(from.pitch(), to.pitch(), eased);
            cyaw = baseYaw;
            cpitch = basePitch;
        }
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        offYaw += Ease.wrap(yaw - lastYaw);
        offPitch += pitch - lastPitch;
        lastYaw = yaw;
        lastPitch = pitch;
        if (decay) {
            double keep = 1.0D - Math.min(1.0D, millis / tuning.lookReturnMillis());
            offYaw *= keep;
            offPitch *= keep;
        }
        offYaw = Ease.wrap((float) offYaw);
        offPitch = Math.max(-89.0D - basePitch, Math.min(89.0D - basePitch, offPitch));
        float shownYaw = Ease.wrap((float) (baseYaw + offYaw));
        float shownPitch = (float) (basePitch + offPitch);
        if (cx == sentX && cy == sentY && cz == sentZ && shownYaw == sentYaw && shownPitch == sentPitch) return;
        sentX = cx;
        sentY = cy;
        sentZ = cz;
        sentYaw = shownYaw;
        sentPitch = shownPitch;
        send(new WrapperPlayServerEntityTeleport(cameraId, new Vector3d(cx, cy, cz), shownYaw, shownPitch, false));
        send(new WrapperPlayServerEntityHeadLook(cameraId, shownYaw));
    }

    private void moveNpc() {
        if (!npcOn) return;
        double wanted = nyaw;
        if (flow.phase() == Flow.Phase.FLY && npcTo != null) {
            double eased = Ease.smooth(flow.progress() * 1.15D);
            double tx = Ease.lerp(npcFromX, npcTo.x(), eased);
            double ty = Ease.lerp(npcFromY, npcTo.y(), eased);
            double tz = Ease.lerp(npcFromZ, npcTo.z(), eased);
            double dx = tx - nx;
            double dz = tz - nz;
            if (dx * dx + dz * dz > 1.0E-6D) wanted = Math.toDegrees(Math.atan2(-dx, dz));
            if (eased >= 0.9D) wanted = npcTo.yaw();
            nyaw = Ease.lerpAngle(nyaw, (float) wanted, 0.35D);
            nx = tx;
            ny = ty;
            nz = tz;
        } else if (npcTo != null) {
            nyaw = Ease.lerpAngle(nyaw, npcTo.yaw(), 0.3D);
        }
        double dx = nx - npcSentX;
        double dy = ny - npcSentY;
        double dz = nz - npcSentZ;
        if (dx == 0.0D && dy == 0.0D && dz == 0.0D && nyaw == lastNpcYaw) return;
        lastNpcYaw = nyaw;
        if (Math.abs(dx) > MAX_STEP || Math.abs(dy) > MAX_STEP || Math.abs(dz) > MAX_STEP) {
            send(new WrapperPlayServerEntityTeleport(npcId, new Vector3d(nx, ny, nz), nyaw, 0.0F, true));
        } else {
            send(new WrapperPlayServerEntityRelativeMoveAndRotation(npcId, dx, dy, dz, nyaw, 0.0F, true));
        }
        send(new WrapperPlayServerEntityHeadLook(npcId, nyaw));
        npcSentX = nx;
        npcSentY = ny;
        npcSentZ = nz;
    }

    private void place(double x, double y, double z, float yaw) {
        nx = x;
        ny = y;
        nz = z;
        nyaw = yaw;
        npcSentX = x;
        npcSentY = y;
        npcSentZ = z;
        lastNpcYaw = yaw;
        send(new WrapperPlayServerEntityTeleport(npcId, new Vector3d(x, y, z), yaw, 0.0F, true));
        send(new WrapperPlayServerEntityHeadLook(npcId, yaw));
    }

    private void speak() {
        if (narrator == null || bubble == null || !bubbleShown) return;
        int words = narrator.words();
        if (words > 0 && wordSound != null) cue(wordSound, nx, ny + 1.6D, nz);
        int shown = narrator.shown();
        int page = narrator.page();
        if (shown == lastShown && page == lastPage) return;
        lastShown = shown;
        lastPage = page;
        bubble.sendTextTo(player, TextFormat.parse(narrator.text()));
    }

    private void showBubble() {
        if (bubbleShown) return;
        if (bubble == null) {
            bubble = new PacketDisplay(new Location(world, nx, ny + tuning.bubbleHeight(), nz));
            bubble.billboard((byte) 3);
            bubble.backgroundArgb(tuning.bubbleBackground());
            bubble.lineWidth(tuning.bubbleWidth());
            bubble.viewRange(4.0F);
        }
        double away = Math.sqrt((cx - nx) * (cx - nx) + (cy - ny) * (cy - ny) + (cz - nz) * (cz - nz));
        float size = (float) Math.max(tuning.bubbleScale(), away * tuning.bubblePerBlock());
        bubble.scale(new Vector3f(size, size, size));
        bubble.location(new Location(world, nx, ny + tuning.bubbleHeight(), nz));
        lastShown = -1;
        lastPage = -1;
        bubble.text(Component.empty());
        bubble.spawn(player);
        bubbleShown = true;
    }

    private void hideBubble() {
        if (!bubbleShown) return;
        bubble.despawn(player);
        bubbleShown = false;
    }

    private void hints() {
        long nanos = System.nanoTime();
        double progress = keys.exitProgress(System.currentTimeMillis());
        if (progress > 0.0D) {
            if (nanos - lastBar < 50_000_000L) return;
            lastBar = nanos;
            barShown = true;
            int filled = (int) Math.round(progress * tuning.exitBarLength());
            player.sendActionBar(messages.get().text("tour.exit-bar", "bar",
                    "■".repeat(filled) + "□".repeat(Math.max(0, tuning.exitBarLength() - filled))));
            return;
        }
        boolean changed = barShown || pausedShown != flow.paused();
        barShown = false;
        pausedShown = flow.paused();
        if (!changed && nanos - lastHint < tuning.hintTicks() * 50_000_000L) return;
        lastHint = nanos;
        player.sendActionBar(flow.paused() ? hintPaused : hint);
    }

    private void spawnCamera() {
        send(new WrapperPlayServerSpawnEntity(cameraId, Optional.of(UUID.randomUUID()), EntityTypes.ARMOR_STAND,
                new Vector3d(cx, cy, cz), cpitch, cyaw, cyaw, 0, Optional.empty()));
        send(new WrapperPlayServerEntityMetadata(cameraId, List.of(
                new EntityData<>(IDX_FLAGS, EntityDataTypes.BYTE, FLAG_INVISIBLE),
                new EntityData<>(IDX_NO_GRAVITY, EntityDataTypes.BOOLEAN, true),
                new EntityData<>(IDX_ARMOR_FLAGS, EntityDataTypes.BYTE, ARMOR_MARKER))));
        send(new WrapperPlayServerUpdateAttributes(cameraId, List.of(new WrapperPlayServerUpdateAttributes.Property(
                Attributes.CAMERA_DISTANCE, 0.0D, new ArrayList<>()))));
        send(new WrapperPlayServerEntityHeadLook(cameraId, cyaw));
    }

    private void spawnNpc() {
        Station.Spot spot = first < tour.stations().size() ? tour.stations().get(first).npc() : null;
        double yawRadians = Math.toRadians(origin.getYaw());
        double x = origin.getX() - Math.sin(yawRadians) * 1.8D;
        double z = origin.getZ() + Math.cos(yawRadians) * 1.8D;
        float yaw = origin.getYaw() + 180.0F;
        SkinService service = skins.get();
        SkinSource source = SkinSource.parse(tuning.npcSkin());
        Texture texture = service == null || source == null || !source.loadable() ? null : service.get(source);
        List<TextureProperty> properties = texture == null ? List.of()
                : List.of(new TextureProperty("textures", texture.value(), texture.signature()));
        send(new WrapperPlayServerPlayerInfoUpdate(
                EnumSet.of(WrapperPlayServerPlayerInfoUpdate.Action.ADD_PLAYER,
                        WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LISTED),
                new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(new UserProfile(npcUuid, npcProfile, properties),
                        false, 0, GameMode.SURVIVAL, null, null)));
        send(new WrapperPlayServerTeams(npcProfile, WrapperPlayServerTeams.TeamMode.CREATE,
                new WrapperPlayServerTeams.ScoreBoardTeamInfo(Component.empty(), Component.empty(), Component.empty(),
                        WrapperPlayServerTeams.NameTagVisibility.NEVER, WrapperPlayServerTeams.CollisionRule.NEVER,
                        net.kyori.adventure.text.format.NamedTextColor.WHITE,
                        WrapperPlayServerTeams.OptionData.NONE), npcProfile));
        send(new WrapperPlayServerSpawnEntity(npcId, Optional.of(npcUuid), EntityTypes.PLAYER,
                new Vector3d(x, origin.getY(), z), 0.0F, yaw, yaw, 0, Optional.empty()));
        send(new WrapperPlayServerEntityMetadata(npcId, List.of(
                new EntityData<>(IDX_NO_GRAVITY, EntityDataTypes.BOOLEAN, true),
                new EntityData<>(IDX_SKIN_PARTS, EntityDataTypes.BYTE, LegacySkin.skinParts(false)))));
        send(new WrapperPlayServerEntityHeadLook(npcId, yaw));
        nx = x;
        ny = origin.getY();
        nz = z;
        nyaw = yaw;
        npcSentX = x;
        npcSentY = ny;
        npcSentZ = z;
        lastNpcYaw = yaw;
        npcTo = spot;
        npcOn = true;
    }

    void end(Reason reason) {
        if (!closed.compareAndSet(false, true)) return;
        manager.forget(this);
        if (task != null) task.cancel();
        boolean online = player.isOnline();
        try {
            if (online && cameraOn) {
                send(new WrapperPlayServerCamera(player.getEntityId()));
                send(new WrapperPlayServerChangeGameState(WrapperPlayServerChangeGameState.Reason.CHANGE_GAME_MODE,
                        mode()));
            }
            if (online && reason != Reason.WORLD && reason != Reason.QUIT && reason != Reason.DISABLE
                    && origin != null) {
                send(new WrapperPlayServerPlayerRotation(origin.getYaw(), origin.getPitch()));
            }
            if (online) cleanPackets();
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Tour cleanup (packets) for " + player.getName() + ": " + exception);
        }
        try {
            if (flagsTouched) {
                player.setInvisible(invisibleBefore);
                player.setInvulnerable(invulnerableBefore);
                manager.unmark(player);
            }
            manager.showToOthers(player);
            if (seat != null) {
                seat.removePassenger(player);
                seat.remove();
            }
            if (online && origin != null && reason != Reason.WORLD && reason != Reason.QUIT
                    && reason != Reason.DEATH && player.getWorld().equals(origin.getWorld())
                    && player.getLocation().distanceSquared(origin) > 0.0025D) {
                player.teleportAsync(origin);
            }
            if (online) {
                player.setAllowFlight(player.getAllowFlight());
                player.updateInventory();
                player.sendActionBar(Component.empty());
            }
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Tour cleanup for " + player.getName() + ": " + exception);
        }
        manager.ended(player, reason);
    }

    private void cleanPackets() {
        if (bubble != null && bubbleShown) bubble.despawn(player);
        bubbleShown = false;
        if (npcOn) {
            send(new WrapperPlayServerDestroyEntities(npcId));
            send(new WrapperPlayServerTeams(npcProfile, WrapperPlayServerTeams.TeamMode.REMOVE,
                    Optional.empty()));
            send(new WrapperPlayServerPlayerInfoRemove(npcUuid));
            npcOn = false;
        }
        if (cameraOn) {
            send(new WrapperPlayServerDestroyEntities(cameraId));
            cameraOn = false;
        }
    }

    private float mode() {
        return switch (player.getGameMode()) {
            case SURVIVAL -> 0.0F;
            case CREATIVE -> 1.0F;
            case ADVENTURE -> 2.0F;
            case SPECTATOR -> 3.0F;
        };
    }

    private void send(PacketWrapper<?> packet) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, packet);
    }
}
