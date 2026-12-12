package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.interact.Plane;
import dev.luis.asyncDisplay.menu.MenuLayout;
import dev.luis.asyncDisplay.menu.MenuSpec;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuHitGeometryTest {

    private static final byte FIXED = 0;
    private static final byte VERTICAL = 1;
    private static final byte HORIZONTAL = 2;
    private static final byte CENTER = 3;
    private static final double TEXT_CENTER = 0.125D;
    private static final float ORIGIN_YAW = 10.0F;

    private static MenuSpec spec(String layout) throws Exception {
        YamlConfiguration object = new YamlConfiguration();
        object.loadFromString("menu:\n  layout: " + layout + "\n  columns: 3\n  list-width: 2.2\n");
        return MenuSpec.read(object, null);
    }

    private static MenuSpec.MenuButton button(MenuSpec.Kind kind, String label) {
        return new MenuSpec.MenuButton(kind, "stone", "stone", label, "", MenuSpec.Action.PAGE, "a", List.of(), "");
    }

    @Test
    void everyDrawnButtonIsHitWhereTheClientShowsIt() throws Exception {
        List<MenuSpec.MenuButton> buttons = List.of(button(MenuSpec.Kind.TEXT, "one"),
                button(MenuSpec.Kind.TEXT, "two"), button(MenuSpec.Kind.ITEM, "three"),
                button(MenuSpec.Kind.TEXT, "four"), button(MenuSpec.Kind.ITEM, ""));
        Vector origin = new Vector(0.0D, 0.0D, 0.0D);
        Vector facing = new Vector(-Math.sin(Math.toRadians(ORIGIN_YAW)), 0.0D, Math.cos(Math.toRadians(ORIGIN_YAW)));
        List<Vector> eyes = new ArrayList<>();
        eyes.add(facing.clone().multiply(3.5D).setY(-2.4D));
        eyes.add(facing.clone().multiply(2.5D).add(new Vector(0.9D, -2.4D, 0.0D)));
        eyes.add(facing.clone().multiply(4.0D).setY(1.0D));
        for (String layoutName : List.of("LIST", "GRID")) {
            MenuSpec spec = spec(layoutName);
            for (String title : List.of("", "Title")) {
                for (boolean back : new boolean[]{false, true}) {
                    MenuLayout.Result layout = MenuLayout.of(spec, title, buttons, back, TEXT_CENTER);
                    for (byte billboard : new byte[]{FIXED, VERTICAL, HORIZONTAL, CENTER}) {
                        for (double scale : new double[]{1.0D, 1.3D}) {
                            for (Vector eye : eyes) {
                                check(layout, billboard, scale, eye, origin);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void check(MenuLayout.Result layout, byte billboard, double scale, Vector eye, Vector origin) {
        for (MenuLayout.Element element : layout.elements()) {
            if (element.slot() == MenuLayout.TITLE) continue;
            double centerY = element.y() + (element.part() == MenuLayout.Part.ICON ? 0.0D
                    : element.rows() * TEXT_CENTER * element.size());
            for (double side : new double[]{-0.1D, 0.0D, 0.1D}) {
                Vector look = aim(billboard, eye, origin, (element.x() + side) * scale, centerY * scale);
                Plane plane = Plane.hit(look, origin.clone().subtract(eye), billboard, ORIGIN_YAW);
                assertEquals(element.slot(), MenuLayout.hit(layout.cells(), plane.x() / scale, plane.y() / scale),
                        element + " billboard " + billboard + " scale " + scale + " eye " + eye);
            }
        }
    }

    private static Vector aim(byte billboard, Vector eye, Vector origin, double x, double y) {
        Vector look = origin.clone().subtract(eye).normalize();
        for (int i = 0; i < 60; i++) {
            boolean turns = billboard == VERTICAL || billboard == CENTER;
            boolean tilts = billboard == HORIZONTAL || billboard == CENTER;
            double yaw = turns ? Math.atan2(-look.getX(), look.getZ()) : Math.toRadians(ORIGIN_YAW + 180.0F);
            double pitch = tilts ? -Math.asin(look.getY()) : 0.0D;
            Vector right = new Vector(-Math.cos(yaw), 0.0D, -Math.sin(yaw));
            Vector up = new Vector(-Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch));
            look = origin.clone().add(right.multiply(x)).add(up.multiply(y)).subtract(eye).normalize();
        }
        return look;
    }
}
