package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.hologram.HologramSpec;
import dev.luis.asyncDisplay.interact.Plane;
import dev.luis.asyncDisplay.life.LifeSettings;
import dev.luis.asyncDisplay.model.Lod;
import dev.luis.asyncDisplay.rig.RigSettings;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Fix18Test {

    private static YamlConfiguration bundled() throws Exception {
        try (Reader reader = new InputStreamReader(Fix18Test.class.getResourceAsStream("/config.yml"),
                StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    private static DisplayStyle style(String billboard, boolean doubleSided) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("style.billboard", billboard);
        yaml.set("style.double-sided", doubleSided);
        return DisplayStyle.read(yaml, 48.0F);
    }

    @Test
    void doubleSidedOnlyTwinsFacingsWithARealBack() {
        assertTrue(style("FIXED", true).twinned());
        assertTrue(style("HORIZONTAL", true).twinned());
        assertFalse(style("VERTICAL", true).twinned());
        assertFalse(style("CENTER", true).twinned());
        assertFalse(style("FIXED", false).twinned());
        assertTrue(style("FIXED", true).with((byte) 0, 2.0F).twinned());
    }

    private static final class Fake extends PacketWrapper<Fake> implements Twin {

        private final PacketWrapper<?> twin;

        private Fake(PacketWrapper<?> twin) {
            super(ClientVersion.UNKNOWN, ServerVersion.V_1_21_5, 0);
            this.twin = twin;
        }

        @Override
        public PacketWrapper<?> twin() {
            return twin;
        }
    }

    @Test
    void twinIsTheSameDisplayTurnedAround() {
        assertEquals(210.0F, Twin.yaw(30.0F), 1.0E-4F);
        assertEquals(-10.0F, Twin.pitch(10.0F), 1.0E-4F);
        assertEquals(10.0F, Twin.pitch(Twin.pitch(10.0F)), 1.0E-4F);

        PacketDisplay display = new PacketDisplay(new Location(null, 1.0D, 2.0D, 3.0D, 30.0F, 10.0F));
        style("FIXED", true).applyTo(display);
        assertTrue(display.twinned());
        style("VERTICAL", true).applyTo(display);
        assertFalse(display.twinned());
        style("HORIZONTAL", true).applyTo(display);
        assertTrue(display.twinned());
        style("FIXED", false).applyTo(display);
        assertFalse(display.twinned());
    }

    @Test
    void outboxSendsEveryTwinRightAfterItsFront() {
        List<PacketWrapper<?>> only = new ArrayList<>();
        Fake back = new Fake(null);
        PacketWrapper<?> other = new PacketWrapper<>(ClientVersion.UNKNOWN, ServerVersion.V_1_21_5, 1);
        PacketWrapper<?> another = new PacketWrapper<>(ClientVersion.UNKNOWN, ServerVersion.V_1_21_5, 2);
        only.add(other);
        only.add(another);
        assertSame(only, Outbox.expand(only));

        Fake front = new Fake(back);
        List<PacketWrapper<?>> all = Outbox.expand(List.of(other, front, another));
        assertEquals(4, all.size());
        assertSame(other, all.get(0));
        assertSame(front, all.get(1));
        assertSame(back, all.get(2));
        assertSame(another, all.get(3));
    }

    @Test
    void clicksFromBehindReadTheTwinsLayout() {
        Plane front = Plane.hit(new Vector(0, 0, -1), new Vector(-0.5D, 0, -2), (byte) 0, 0.0F, true);
        Plane behind = Plane.hit(new Vector(0, 0, 1), new Vector(-0.5D, 0, 2), (byte) 0, 0.0F, true);
        Plane oneSided = Plane.hit(new Vector(0, 0, 1), new Vector(-0.5D, 0, 2), (byte) 0, 0.0F, false);
        assertEquals(0.5D, front.x(), 1.0E-9D);
        assertEquals(-0.5D, behind.x(), 1.0E-9D);
        assertEquals(0.5D, oneSided.x(), 1.0E-9D);
        assertEquals(front.distance(), behind.distance(), 1.0E-9D);
    }

    @Test
    void everythingIsVisibleFromTheMaximumDistance() throws Exception {
        YamlConfiguration config = bundled();
        Settings settings = new Settings(config);
        assertEquals(512.0F, settings.defaultViewDistance());
        assertEquals(512.0F, new Settings(new YamlConfiguration()).defaultViewDistance());
        for (String type : List.of("text", "item", "block", "model", "npc")) {
            assertEquals(512, config.getInt("defaults." + type + ".style.view-distance"), type);
        }
        assertEquals(512, config.getIntegerList("limits.style.view-distance").get(1));

        HologramSpec spec = HologramSpec.read("far", new YamlConfiguration(), settings.defaultViewDistance());
        assertEquals(512.0F, spec.style().viewDistance());

        assertEquals(512.0D, RigSettings.read(config, "textures.minecraft.net").viewRange() * 32.0D, 1.0E-6D);
        assertEquals(512.0D, RigSettings.read(new YamlConfiguration(), "textures.minecraft.net").viewRange() * 32.0D, 1.0E-6D);

        List<Lod.Level> levels = List.of(new Lod.Level(24, 0.002), new Lod.Level(40, 0.03));
        assertEquals(1, Lod.visible(new float[]{1.0F, 0.001F}, 500.0D, spec.style().viewDistance(), levels, 0.0D, 100));
        assertEquals(0, Lod.visible(new float[]{1.0F}, 513.0D, spec.style().viewDistance(), levels, 0.0D, 100));
        assertEquals(48.0D, config.getDouble("models.animate-distance"));
        assertEquals(24, config.getInt("npc.rig.lod-distance"));
    }

    @Test
    void reactionsOnlyFireUpClose() throws Exception {
        LifeSettings life = LifeSettings.read(bundled());
        assertTrue(life.lookRange() <= 5.0D);
        assertTrue(life.nearRadius() <= life.lookRange());
        assertEquals(life.lookRange(), LifeSettings.read(new YamlConfiguration()).lookRange());
        assertEquals(life.nearRadius(), LifeSettings.read(new YamlConfiguration()).nearRadius());
    }
}
