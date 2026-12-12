package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.interact.Plane;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CullingTest {

    @Test
    void boxCoversTheBoardTurnedToAnySideWithRoomToMove() {
        CullBox box = CullBox.of(1.5D, 0.0D, 2.0D, 1.25D, 0.5D);
        assertTrue(box.on());
        double radius = Math.sqrt(1.5D * 1.5D + 2.0D * 2.0D) * 1.25D + 0.5D;
        assertEquals(radius * 2.0D, box.width(), 1.0E-5D);
        assertEquals(2.0D * 1.25D + 0.5D, box.height(), 1.0E-5D);
        assertTrue(box.width() / 2.0F >= 2.5F);
    }

    @Test
    void contentBelowTheEntityKeepsCullingOff() {
        assertFalse(CullBox.of(1.0D, -1.0D, 1.0D, 1.25D, 0.5D).on());
        assertFalse(CullBox.of(0.5D, -0.5D, 0.5D, 1.25D, 0.5D).on());
        assertTrue(CullBox.of(0.3D, -0.3D, 0.3D, 1.25D, 0.5D).on());
        assertFalse(CullBox.of(0.0D, 0.0D, 1.0D, 1.25D, 0.5D).on());
        assertFalse(CullBox.of(1.0D, 0.0D, 0.0D, 1.25D, 0.5D).on());
        assertFalse(CullBox.of(Double.NaN, 0.0D, 1.0D, 1.25D, 0.5D).on());
        assertEquals(CullBox.OFF, CullBox.fixed(0.0D, 2.0D, 1.25D, 0.5D));
    }

    @Test
    void rigBoxScalesWithTheNpc() {
        CullBox normal = CullBox.fixed(1.2D, 2.4D, 1.25D, 0.5D);
        assertEquals(4.0F, normal.width(), 1.0E-5F);
        assertEquals(3.5F, normal.height(), 1.0E-5F);
        Settings settings = new Settings(new YamlConfiguration());
        assertEquals(normal, settings.rigCull(1.0D));
        assertTrue(settings.rigCull(2.0D).height() > normal.height());
    }

    @Test
    void cullingIsOnByDefaultAndCanBeSwitchedOff() {
        Settings fallback = new Settings(new YamlConfiguration());
        Settings bundled = new Settings(YamlConfiguration.loadConfiguration(new InputStreamReader(
                CullingTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)));
        for (Settings settings : List.of(fallback, bundled)) {
            assertTrue(settings.cull());
            assertEquals(1.25D, settings.cullFactor());
            assertEquals(0.5D, settings.cullMargin());
            assertEquals(20, settings.conditionRefreshTicks());
        }
        YamlConfiguration off = new YamlConfiguration();
        off.set("render.cull.enabled", false);
        assertEquals(CullBox.OFF, new Settings(off).rigCull(1.0D));
    }

    @Test
    void displayReportsOnlyRealBoxChanges() {
        PacketDisplay display = new PacketDisplay(new Location(null, 0.0D, 0.0D, 0.0D));
        assertFalse(display.cull(0.0F, 0.0F));
        assertTrue(display.cull(3.0F, 2.0F));
        assertFalse(display.cull(3.0F, 2.0F));
        assertTrue(display.cull(0.0F, 2.0F));
        assertFalse(display.cull(3.0F, 0.0F));
        assertFalse(display.cull(CullBox.OFF.width(), CullBox.OFF.height()));
    }

    @Test
    void planeMathMatchesTheVectorVersion() {
        Random random = new Random(7L);
        for (int i = 0; i < 2000; i++) {
            Vector look = new Vector(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
            Vector toOrigin = new Vector(random.nextGaussian() * 5.0D, random.nextGaussian() * 3.0D,
                    random.nextGaussian() * 5.0D);
            byte billboard = (byte) random.nextInt(4);
            float yaw = (float) (random.nextDouble() * 360.0D - 180.0D);
            boolean twoSided = random.nextBoolean();
            Plane expected = reference(look, toOrigin, billboard, yaw, twoSided);
            Plane actual = Plane.hit(look, toOrigin, billboard, yaw, twoSided);
            if (expected == null) {
                assertNull(actual);
                continue;
            }
            assertEquals(expected.distance(), actual.distance(), 1.0E-9D);
            assertEquals(expected.x(), actual.x(), 1.0E-9D);
            assertEquals(expected.y(), actual.y(), 1.0E-9D);
        }
    }

    private static Plane reference(Vector look, Vector toOrigin, byte billboard, float originYaw, boolean twoSided) {
        boolean centered = billboard == 3 || billboard == 2;
        double yaw = Math.toRadians(originYaw);
        double flat = Math.hypot(look.getX(), look.getZ());
        Vector facing = switch (billboard) {
            case 0 -> new Vector(Math.sin(yaw), 0.0D, -Math.cos(yaw));
            case 1 -> new Vector(look.getX(), 0.0D, look.getZ());
            case 2 -> new Vector(Math.sin(yaw) * flat, look.getY(), -Math.cos(yaw) * flat);
            default -> look.clone();
        };
        if (facing.lengthSquared() < 1.0E-6D) return null;
        facing.normalize();
        Vector worldUp = new Vector(0.0D, 1.0D, 0.0D);
        Vector right = facing.clone().crossProduct(worldUp);
        if (right.lengthSquared() < 1.0E-6D) return null;
        right.normalize();
        Vector up = centered ? right.clone().crossProduct(facing).normalize() : worldUp;
        Vector normal = right.clone().crossProduct(up);
        double denominator = look.dot(normal);
        if (Math.abs(denominator) < 1.0E-6D) return null;
        double distance = toOrigin.dot(normal) / denominator;
        Vector hit = look.clone().multiply(distance).subtract(toOrigin);
        double across = hit.dot(right);
        return new Plane(distance, twoSided && denominator > 0.0D ? -across : across, hit.dot(up));
    }
}
