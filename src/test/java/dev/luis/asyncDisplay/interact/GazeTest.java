package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.life.Panel;
import dev.luis.asyncDisplay.life.Sight;
import dev.luis.asyncDisplay.life.Target;
import org.bukkit.Location;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GazeTest {

    private static final double PADDING = 0.25D;
    private static final double CONE = Math.cos(Math.toRadians(30.0D));

    private record Thing(LookHint.Spot spot, Target target, double sight, double click, double widget) {
    }

    private static Target target(Random random) {
        double x = random.nextDouble(-40.0D, 40.0D);
        double y = random.nextDouble(-4.0D, 8.0D);
        double z = random.nextDouble(-40.0D, 40.0D);
        double half = random.nextDouble(0.25D, 6.0D);
        double tall = random.nextDouble(0.3D, 6.0D);
        BoundingBox box = new BoundingBox(x - half, y, z - half, x + half, y + tall, z + half);
        if (random.nextBoolean()) return new Target(null, box, 64.0F);
        return new Target(null, box, 64.0F, new Panel(x, y, z, random.nextFloat(-180.0F, 180.0F),
                (byte) random.nextInt(4), half, 0.0D, tall));
    }

    private static double some(Random random, double most) {
        return random.nextInt(3) == 0 ? random.nextDouble(1.0D, most) : 0.0D;
    }

    private static boolean sees(Target target, Location eye, double padding, double reach) {
        return target.panel() == null
                ? Sight.looks(eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), target.box(), padding, reach)
                : Sight.looks(eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), target.panel(), padding,
                reach);
    }

    private static boolean faces(Target target, Location eye, double reach) {
        BoundingBox box = target.box();
        if (Sight.distanceSquared(eye.getX(), eye.getY(), eye.getZ(), box) > reach * reach) return false;
        org.bukkit.util.Vector to = box.getCenter().subtract(eye.toVector());
        return to.length() < 1.0E-6D || to.dot(eye.getDirection()) >= CONE * to.length();
    }

    @Test
    void skipsNothingAFullScanWouldFind() {
        Random random = new Random(20261223L);
        int rays = 0;
        int empty = 0;
        for (int round = 0; round < 60; round++) {
            List<Thing> things = new ArrayList<>();
            Gaze gaze = new Gaze();
            for (int i = 0; i < 12; i++) {
                String name = "o" + i;
                Thing thing = new Thing(random.nextInt(3) == 0 ? new LookHint.Spot(name, "", some(random, 20.0D)) : null,
                        target(random), some(random, 24.0D), some(random, 12.0D), some(random, 10.0D));
                things.add(thing);
                gaze.sight(name, thing.target(), thing.sight());
                gaze.click(name, thing.target(), thing.click());
                gaze.widget(name, thing.target(), thing.widget());
                if (thing.spot() != null) gaze.hint(thing.spot(), thing.target());
            }
            gaze.publish(6.0D, PADDING);
            for (int step = 0; step < 200; step++) {
                Location eye = new Location(null, random.nextDouble(-50.0D, 50.0D), random.nextDouble(-2.0D, 8.0D),
                        random.nextDouble(-50.0D, 50.0D), random.nextFloat(-180.0F, 180.0F), random.nextFloat(-40.0F, 40.0F));
                double own = random.nextInt(5) == 0 ? 15.0D : 3.0D;
                double sight = random.nextBoolean() ? Double.MAX_VALUE : random.nextDouble(1.0D, 20.0D);
                Gaze.Look look = gaze.look(eye, own, 8.0D, CONE);
                LookHint.Spot best = null;
                double nearest = Double.MAX_VALUE;
                boolean facing = false;
                for (Thing thing : things) {
                    double hand = Math.min(8.0D, thing.click());
                    facing |= hand > 0.0D && faces(thing.target(), eye, hand);
                    if (thing.sight() > 0.0D && sees(thing.target(), eye, PADDING, thing.sight())) {
                        assertTrue(look.ray() >= thing.sight());
                    }
                    if (hand > 0.0D && sees(thing.target(), eye, 0.0D, hand)) {
                        assertTrue(look.click());
                        assertTrue(look.ray() >= hand);
                    }
                    if (thing.widget() > 0.0D && sees(thing.target(), eye, 0.0D, thing.widget())) {
                        assertTrue(look.widget() >= thing.widget());
                        assertTrue(look.ray() >= thing.widget());
                    }
                    if (thing.spot() == null) continue;
                    double reach = Math.max(own, thing.spot().reach());
                    if (sees(thing.target(), eye, 0.0D, reach)) assertTrue(look.ray() >= reach);
                    double distance = LookHint.distance(thing.target(), eye, Math.min(sight, reach));
                    if (Double.isNaN(distance) || distance >= nearest) continue;
                    nearest = distance;
                    best = thing.spot();
                }
                assertEquals(facing, look.facing());
                assertSame(best, gaze.hinted(eye, own, sight));
                if (look.ray() > 0.0D) rays++;
                else empty++;
            }
        }
        assertTrue(rays > 1000 && empty > 1000, rays + " / " + empty);
    }

    @Test
    void aSmallConeAroundTheLookLiftsTheReachBeforeTheRayHits() {
        Gaze gaze = new Gaze();
        Target sign = new Target(null, new BoundingBox(-0.5D, 0.0D, 4.5D, 0.5D, 2.0D, 5.5D), 48.0F);
        gaze.click("sign", sign, 8.0D);
        gaze.publish(6.0D, PADDING);
        assertTrue(gaze.look(eye(0.0F), 3.0D, 8.0D, CONE).facing());
        assertTrue(gaze.look(eye(20.0F), 3.0D, 8.0D, CONE).facing());
        assertFalse(gaze.look(eye(60.0F), 3.0D, 8.0D, CONE).facing());
        assertFalse(gaze.look(eye(180.0F), 3.0D, 8.0D, CONE).facing());
        assertFalse(gaze.look(eye(0.0F), 3.0D, 7.0D, CONE).facing());
        assertFalse(gaze.look(eye(0.0F), 3.0D, 8.0D, 2.0D).facing());
        gaze.sight("sign", sign, 8.0D);
        gaze.publish(6.0D, PADDING);
        assertFalse(gaze.look(eye(0.0F), 3.0D, 8.0D, CONE).facing());
    }

    @Test
    void aHintAsksForARayOnlyWhenHintsAreDue() {
        Gaze gaze = new Gaze();
        gaze.hint(new LookHint.Spot("sign", "", 0.0D),
                new Target(null, new BoundingBox(-0.5D, 0.0D, 4.5D, 0.5D, 2.0D, 5.5D), 48.0F));
        gaze.publish(6.0D, PADDING);
        assertTrue(gaze.hints());
        assertEquals(6.0D, gaze.look(eye(0.0F), 6.0D, 8.0D, CONE).ray());
        assertEquals(0.0D, gaze.look(eye(0.0F), -1.0D, 8.0D, CONE).ray());
    }

    @Test
    void aRemovedObjectAsksForNoRay() {
        Gaze gaze = new Gaze();
        Target sign = new Target(null, new BoundingBox(-0.5D, 0.0D, 4.5D, 0.5D, 2.0D, 5.5D), 48.0F);
        gaze.sight("sign", sign, 12.0D);
        gaze.publish(6.0D, PADDING);
        assertEquals(12.0D, gaze.look(eye(0.0F), 3.0D, 8.0D, CONE).ray());
        assertEquals(0.0D, gaze.look(eye(180.0F), 3.0D, 8.0D, CONE).ray());
        gaze.publish(6.0D, PADDING);
        assertEquals(0.0D, gaze.look(eye(0.0F), 3.0D, 8.0D, CONE).ray());
        assertNull(gaze.hinted(eye(0.0F), 3.0D, 8.0D));
    }

    private static Location eye(float yaw) {
        return new Location(null, 0.0D, 1.0D, -3.0D, yaw, 0.0F);
    }
}
