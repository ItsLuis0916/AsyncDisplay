package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.interact.Actions;
import dev.luis.asyncDisplay.interact.ClickAction;
import dev.luis.asyncDisplay.interact.ClickCommand;
import dev.luis.asyncDisplay.interact.Gaze;
import dev.luis.asyncDisplay.interact.Plane;
import dev.luis.asyncDisplay.life.Panel;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.menu.MenuFold;
import dev.luis.asyncDisplay.menu.MenuLayout;
import dev.luis.asyncDisplay.menu.MenuNavigator;
import dev.luis.asyncDisplay.menu.MenuSpec;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.sound.Sounds;
import dev.luis.asyncDisplay.util.Conditions;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;

final class MenuEngine {

    record Stats(int menus, int screens, int entities) {
    }

    private enum Phase {
        SPAWN,
        OPENING,
        OPEN,
        FOLDING,
        CLOSING
    }

    private record Part(PacketDisplay display, MenuLayout.Element element, MenuFold.Pose rest, String raw,
                        boolean placeholders) {
    }

    private static final class Screen {
        private final Player player;
        private final MenuNavigator navigator;
        private final List<Part> parts = new ArrayList<>();
        private List<MenuSpec.MenuButton> buttons = List.of();
        private MenuLayout.Result layout;
        private String signature = "";
        private Phase phase = Phase.SPAWN;
        private long phaseAt;
        private int hovered = -1;
        private long lastClick;
        private long refreshed;
        private boolean rebuild;

        private Screen(Player player, String start) {
            this.player = player;
            this.navigator = new MenuNavigator(start);
        }
    }

    private static final class Menu {
        private DisplayObject source;
        private MenuSpec spec;
        private DisplayStyle style;
        private Location origin;
        private HitBox box;
        private Attach attach;
        private int buttonBackground;
        private double halfWidth;
        private double bottom;
        private double top;
        private final Map<UUID, Screen> screens = new HashMap<>();
        private final Map<String, ItemStack> items = new HashMap<>();
        private final Map<String, Integer> blocks = new HashMap<>();
    }

    private static final long TICK_MILLIS = 50L;
    private static final double SHOW_SLACK = 1.0D;
    private static final int GLOW_ALPHA = 0x50;
    private static final double BLOCK_SIZE = 0.6D;
    private static final String ICON_TRANSFORM = "GUI";

    private final Plugin plugin;
    private final Settings settings;
    private final Actions actions;
    private final Map<Integer, String> targets;
    private final Outbox wire;
    private final Map<String, Menu> menus = new HashMap<>();
    private final Map<UUID, String> hovering = new ConcurrentHashMap<>();

    MenuEngine(Plugin plugin, Settings settings, Actions actions, Map<Integer, String> targets, Outbox wire) {
        this.plugin = plugin;
        this.settings = settings;
        this.actions = actions;
        this.targets = targets;
        this.wire = wire;
    }

    synchronized void tick(Iterable<DisplayObject> objects, Map<UUID, Viewer> snapshot, long now,
                           BiFunction<DisplayObject, Attach, Position> where) {
        Set<String> present = new HashSet<>();
        for (DisplayObject object : objects) {
            if (object.type() != ObjectType.MENU) continue;
            present.add(object.name());
            try {
                tickOne(object, snapshot, now, where);
            } catch (RuntimeException exception) {
                Menu broken = menus.remove(object.name());
                if (broken != null) drop(broken);
            }
        }
        for (Iterator<Map.Entry<String, Menu>> iterator = menus.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<String, Menu> entry = iterator.next();
            if (present.contains(entry.getKey())) continue;
            drop(entry.getValue());
            iterator.remove();
        }
    }

    synchronized void gaze(Gaze gaze) {
        for (Map.Entry<String, Menu> entry : menus.entrySet()) {
            Menu menu = entry.getValue();
            if (menu.spec == null || menu.origin == null) continue;
            double scale = menu.style.scale();
            Location at = menu.origin;
            gaze.widget(entry.getKey(), new Target(at.getWorld(), box(entry.getKey()), menu.style.viewDistance(),
                    new Panel(at.getX(), at.getY(), at.getZ(), at.getYaw(), menu.style.billboard(),
                            Math.max(0.25D, menu.halfWidth * scale), menu.bottom * scale, menu.top * scale)),
                    menu.spec.reach());
        }
    }

    private void tickOne(DisplayObject object, Map<UUID, Viewer> snapshot, long now,
                         BiFunction<DisplayObject, Attach, Position> where) {
        Menu menu = menus.computeIfAbsent(object.name(), ignored -> new Menu());
        if (menu.source != object) read(menu, object);
        Position at = where.apply(object, menu.attach);
        World world = at == null ? null : Bukkit.getWorld(at.world());
        if (world == null) {
            closeAll(menu);
            return;
        }
        Location origin = at.toLocation(world);
        boolean moved = menu.origin == null || !same(menu.origin, origin);
        menu.origin = origin;

        for (Viewer viewer : snapshot.values()) {
            UUID uuid = viewer.player().getUniqueId();
            Screen screen = menu.screens.get(uuid);
            boolean wanted = wanted(menu, viewer, screen);
            if (wanted && (screen == null || screen.phase == Phase.CLOSING)) {
                if (screen != null) despawn(screen);
                screen = new Screen(viewer.player(), menu.spec.start());
                menu.screens.put(uuid, screen);
            } else if (!wanted && screen != null && screen.phase != Phase.CLOSING) {
                close(menu, screen);
            }
        }

        for (Iterator<Map.Entry<UUID, Screen>> iterator = menu.screens.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<UUID, Screen> entry = iterator.next();
            Screen screen = entry.getValue();
            Viewer viewer = snapshot.get(entry.getKey());
            if (viewer == null || viewer.player() != screen.player) {
                despawn(screen);
                unhover(entry.getKey(), object.name());
                iterator.remove();
                continue;
            }
            if (moved && !screen.parts.isEmpty()) teleport(menu, screen);
            if (step(menu, screen, viewer, now)) {
                unhover(entry.getKey(), object.name());
                iterator.remove();
            }
        }
        box(menu);
    }

    private boolean wanted(Menu menu, Viewer viewer, Screen screen) {
        if (menu.spec.empty() || !HologramEngine.real(viewer.player())
                || !ApiHooks.sees(viewer.player().getUniqueId(), menu.source.name())) return false;
        Location eye = viewer.eye();
        if (eye.getWorld() != menu.origin.getWorld()) return false;
        double range = menu.style.viewDistance();
        if (menu.spec.showWithin() > 0.0D) {
            boolean shown = screen != null && screen.phase != Phase.CLOSING;
            range = Math.min(range, menu.spec.showWithin() + (shown ? SHOW_SLACK : 0.0D));
        }
        return eye.distanceSquared(menu.origin) <= range * range;
    }

    private boolean step(Menu menu, Screen screen, Viewer viewer, long now) {
        long half = halfMillis(menu.spec);
        switch (screen.phase) {
            case SPAWN -> {
                build(menu, screen, half > 0L ? 0.0D : 1.0D);
                screen.phase = half > 0L ? Phase.OPENING : Phase.OPEN;
                screen.phaseAt = -1L;
            }
            case OPENING -> {
                if (screen.phaseAt < 0L) {
                    screen.phaseAt = now;
                    pose(menu, screen, 1.0D, ticks(half));
                    return false;
                }
                if (now - screen.phaseAt >= half) screen.phase = Phase.OPEN;
            }
            case FOLDING -> {
                if (screen.phaseAt < 0L) {
                    screen.phaseAt = now;
                    pose(menu, screen, 0.0D, ticks(half));
                    Sounds.direct(plugin, screen.player, menu.spec.pageSound(), menu.origin);
                    return false;
                }
                if (now - screen.phaseAt < half) return false;
                despawn(screen);
                screen.phase = Phase.SPAWN;
            }
            case CLOSING -> {
                if (screen.phaseAt < 0L) {
                    screen.phaseAt = now;
                    pose(menu, screen, 0.0D, ticks(half));
                    return false;
                }
                if (now - screen.phaseAt < half) return false;
                despawn(screen);
                return true;
            }
            case OPEN -> open(menu, screen, viewer, now);
        }
        return false;
    }

    private void open(Menu menu, Screen screen, Viewer viewer, long now) {
        if (screen.rebuild || !signature(menu, screen).equals(screen.signature)) {
            screen.rebuild = false;
            despawn(screen);
            build(menu, screen, 1.0D);
            return;
        }
        if (now - screen.refreshed >= settings.placeholderRefreshMillis()) {
            screen.refreshed = now;
            for (Part part : screen.parts) {
                if (part.placeholders()) resolve(screen.player, part.display(), shown(menu, screen, part));
            }
        }
        int hit = hit(menu, screen, viewer);
        if (hit == screen.hovered) return;
        int previous = screen.hovered;
        screen.hovered = hit;
        int ticks = ticks(menu.spec.hoverMillis());
        if (previous >= 0) highlight(menu, screen, previous, false, ticks);
        if (hit >= 0) {
            highlight(menu, screen, hit, true, ticks);
            hovering.put(screen.player.getUniqueId(), menu.source.name());
            Sounds.direct(plugin, screen.player, menu.spec.hoverSound(), menu.origin);
        } else {
            unhover(screen.player.getUniqueId(), menu.source.name());
        }
    }

    private void close(Menu menu, Screen screen) {
        screen.phase = Phase.CLOSING;
        screen.phaseAt = -1L;
        screen.hovered = -1;
        unhover(screen.player.getUniqueId(), menu.source.name());
    }

    private void closeAll(Menu menu) {
        for (Screen screen : menu.screens.values()) {
            despawn(screen);
            unhover(screen.player.getUniqueId(), menu.source == null ? "" : menu.source.name());
        }
        menu.screens.clear();
        if (menu.box != null) menu.box.sync(Map.of(), 0.0D, 0.0D, 0.0D, 0.0F, 0.0F, wire);
    }

    private void read(Menu menu, DisplayObject object) {
        menu.source = object;
        org.bukkit.configuration.file.YamlConfiguration config = object.config();
        menu.spec = MenuSpec.read(config, settings.file().getConfigurationSection("menus"));
        menu.style = DisplayStyle.read(config, settings.defaultViewDistance());
        menu.attach = Attach.read(config);
        menu.buttonBackground = menu.style.backdrop(menu.spec.buttonBackground(), true).backgroundArgb();
        menu.items.clear();
        menu.blocks.clear();
        double half = 0.0D;
        double bottom = 0.0D;
        double top = 0.0D;
        for (MenuSpec.MenuPage page : menu.spec.pages().values()) {
            boolean back = menu.spec.autoBack() && !page.name().equals(menu.spec.start());
            MenuLayout.Result layout = MenuLayout.of(menu.spec, page.title(), page.buttons(), back,
                    settings.textCenter());
            half = Math.max(half, layout.halfWidth());
            bottom = Math.min(bottom, layout.bottom());
            top = Math.max(top, layout.top());
            for (MenuSpec.MenuButton button : page.buttons()) {
                if (button.conditional()) Conditions.register(button.condition());
            }
        }
        menu.halfWidth = half;
        menu.bottom = bottom;
        menu.top = top;
        for (Screen screen : menu.screens.values()) {
            screen.navigator.validate(menu.spec);
            if (screen.phase == Phase.OPEN || screen.phase == Phase.OPENING) screen.rebuild = true;
        }
    }

    private String signature(Menu menu, Screen screen) {
        MenuSpec.MenuPage page = menu.spec.page(screen.navigator.page());
        if (page == null) return "";
        StringBuilder builder = new StringBuilder(page.name()).append(screen.navigator.canBack());
        for (MenuSpec.MenuButton button : page.buttons()) {
            builder.append(button.conditional() && !Conditions.cached(screen.player, button.condition()) ? '0' : '1');
        }
        return builder.toString();
    }

    private void build(Menu menu, Screen screen, double open) {
        if (screen.navigator.validate(menu.spec)) screen.hovered = -1;
        MenuSpec.MenuPage page = menu.spec.page(screen.navigator.page());
        if (page == null) return;
        List<MenuSpec.MenuButton> buttons = new ArrayList<>();
        for (MenuSpec.MenuButton button : page.buttons()) {
            if (!button.conditional() || Conditions.cached(screen.player, button.condition())) buttons.add(button);
        }
        boolean back = menu.spec.autoBack() && screen.navigator.canBack();
        screen.layout = MenuLayout.of(menu.spec, page.title(), buttons, back, settings.textCenter());
        if (back) buttons.add(MenuSpec.MenuButton.back(menu.spec.backText()));
        screen.buttons = buttons;
        screen.signature = signature(menu, screen);
        screen.hovered = -1;
        unhover(screen.player.getUniqueId(), menu.source.name());
        for (MenuLayout.Element element : screen.layout.elements()) {
            MenuSpec.MenuButton button = element.slot() == MenuLayout.TITLE ? null : buttons.get(element.slot());
            String raw = switch (element.part()) {
                case TITLE -> page.title();
                case TEXT, LABEL -> button.label();
                case ICON -> "";
            };
            Part part = part(menu, element, button, raw);
            MenuFold.Pose start = MenuFold.fold(part.rest(), 0.0D, open);
            PacketDisplay display = part.display();
            display.translation(start.translation());
            display.scale(start.scale());
            screen.parts.add(part);
            wire.add(screen.player, display.spawnPacket());
            wire.add(screen.player, display.metadataPacket());
            if (part.placeholders()) resolve(screen.player, display, raw);
        }
    }

    private Part part(Menu menu, MenuLayout.Element element, MenuSpec.MenuButton button, String raw) {
        float scale = menu.style.scale();
        PacketDisplay display = new PacketDisplay(menu.origin);
        display.owner(menu.source.name());
        menu.style.applyTo(display);
        if (settings.cull()) {
            CullBox box = CullBox.of(menu.halfWidth * scale, menu.bottom * scale, menu.top * scale,
                    settings.cullFactor(), settings.cullMargin());
            display.cull(box.width(), box.height());
        }
        display.twin(false);
        display.moveDuration(settings.moveTicks());
        display.interpolation(0, 0);
        display.rotation(MenuFold.IDENTITY, MenuFold.IDENTITY);
        float size = (float) (element.size() * scale);
        MenuFold.Pose rest = new MenuFold.Pose(new Vector3f((float) (element.x() * scale),
                (float) (element.y() * scale), 0.0F), new Vector3f(size, size, size));
        switch (element.part()) {
            case ICON -> {
                if (button.kind() == MenuSpec.Kind.BLOCK) {
                    display.block(menu.blocks.computeIfAbsent(button.block(), HologramEngine::blockState));
                    display.rotation(MenuFold.IDENTITY, MenuFold.ISOMETRIC);
                    rest = MenuFold.block(element.x() * scale, element.y() * scale, 0.0D,
                            element.size() * BLOCK_SIZE * scale);
                } else {
                    display.item(menu.items.computeIfAbsent(button.item(),
                            key -> SpigotConversionUtil.fromBukkitItemStack(HologramEngine.item(key))),
                            HologramEngine.itemTransform(ICON_TRANSFORM));
                }
            }
            case TEXT -> background(display, menu.buttonBackground);
            case LABEL -> background(display, 0);
            case TITLE -> {
            }
        }
        boolean placeholders = Placeholders.has(raw);
        display.text(placeholders || raw.isEmpty() ? Component.empty() : TextFormat.parse(raw));
        return new Part(display, element, rest, raw, placeholders);
    }

    private static void background(PacketDisplay display, int argb) {
        display.backgroundArgb(argb);
        display.textFlags((byte) (display.textFlags() & ~PacketDisplay.FLAG_DEFAULT_BACKGROUND));
    }

    private void pose(Menu menu, Screen screen, double open, int ticks) {
        for (Part part : screen.parts) {
            MenuFold.Pose pose = MenuFold.fold(part.rest(), 0.0D, open);
            wire.add(screen.player, part.display().placedPacket(pose.translation(), pose.scale(), MenuFold.IDENTITY,
                    0, ticks, null));
        }
    }

    private void highlight(Menu menu, Screen screen, int slot, boolean on, int ticks) {
        if (screen.layout == null || slot >= screen.buttons.size()) return;
        MenuLayout.Cell cell = screen.layout.cells().stream().filter(found -> found.slot() == slot).findFirst()
                .orElse(null);
        if (cell == null) return;
        float scale = menu.style.scale();
        MenuSpec.MenuButton button = screen.buttons.get(slot);
        String glow = menu.spec.hoverGlow().isBlank() ? null : menu.spec.hoverGlow();
        for (Part part : screen.parts) {
            if (part.element().slot() != slot) continue;
            MenuFold.Pose pose = on ? MenuFold.grow(part.rest(), cell.x() * scale, cell.y() * scale,
                    menu.spec.hoverScale()) : part.rest();
            PacketDisplay display = part.display();
            wire.add(screen.player, display.placedPacket(pose.translation(), pose.scale(), MenuFold.IDENTITY, 0,
                    ticks, null));
            boolean lit = on && glow != null;
            if (part.element().part() != MenuLayout.Part.LABEL) wire.add(screen.player,
                    display.glowPacket(lit ? glow : null, GLOW_ALPHA));
            if (part.element().part() == MenuLayout.Part.ICON) continue;
            String raw = on ? hovered(menu, button, part.raw()) : part.raw();
            if (Placeholders.has(raw)) resolve(screen.player, display, raw);
            else display.sendTextTo(screen.player, raw.isEmpty() ? Component.empty() : TextFormat.parse(raw));
        }
    }

    private static String hovered(Menu menu, MenuSpec.MenuButton button, String raw) {
        if (!button.hoverLabel().isBlank()) return button.hoverLabel();
        return MenuSpec.tint(raw, menu.spec.hoverColor());
    }

    private String shown(Menu menu, Screen screen, Part part) {
        int slot = part.element().slot();
        if (slot != screen.hovered || slot < 0 || slot >= screen.buttons.size()) return part.raw();
        return hovered(menu, screen.buttons.get(slot), part.raw());
    }

    private void resolve(Player player, PacketDisplay display, String raw) {
        player.getScheduler().run(plugin, task -> {
            if (!player.isOnline()) return;
            String text = Placeholders.apply(player, raw);
            display.sendTextTo(player, text.isEmpty() ? Component.empty() : TextFormat.parse(text));
        }, null);
    }

    private int hit(Menu menu, Screen screen, Viewer viewer) {
        Location eye = viewer.eye();
        if (screen.layout == null || eye.getWorld() != menu.origin.getWorld()) return -1;
        Plane plane = Plane.hit(eye.getDirection(), menu.origin.toVector().subtract(eye.toVector()),
                menu.style.billboard(), menu.origin.getYaw());
        if (plane == null || plane.distance() <= 0.0D || plane.distance() > menu.spec.reach()
                || plane.distance() > viewer.front()) return -1;
        double scale = menu.style.scale();
        return clickable(screen.buttons, MenuLayout.hit(screen.layout.cells(), plane.x() / scale, plane.y() / scale));
    }

    static int clickable(List<MenuSpec.MenuButton> buttons, int slot) {
        return slot >= 0 && slot < buttons.size() && buttons.get(slot).clickable() ? slot : -1;
    }

    private void teleport(Menu menu, Screen screen) {
        for (Part part : screen.parts) {
            part.display().location(menu.origin);
            wire.add(screen.player, part.display().teleportPacket());
        }
    }

    private void despawn(Screen screen) {
        if (screen.parts.isEmpty()) return;
        int[] ids = new int[screen.parts.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = screen.parts.get(i).display().entityId();
        wire.add(screen.player, new WrapperPlayServerDestroyEntities(ids));
        screen.parts.clear();
    }

    private void box(Menu menu) {
        Map<UUID, Player> players = new HashMap<>();
        for (Map.Entry<UUID, Screen> entry : menu.screens.entrySet()) {
            Phase phase = entry.getValue().phase;
            if (phase == Phase.OPEN || phase == Phase.OPENING || phase == Phase.FOLDING) {
                players.put(entry.getKey(), entry.getValue().player);
            }
        }
        if (players.isEmpty() && menu.box == null) return;
        if (menu.box == null) menu.box = new HitBox(targets, menu.source.name());
        double scale = menu.style.scale();
        float width = (float) Math.min(settings.maxHitboxWidth(), menu.halfWidth * 2.0D * scale);
        menu.box.sync(players, menu.origin.getX(), menu.origin.getY() + menu.bottom * scale, menu.origin.getZ(),
                width, (float) ((menu.top - menu.bottom) * scale), wire);
    }

    private void drop(Menu menu) {
        closeAll(menu);
        if (menu.box != null) menu.box.remove(wire);
        menu.box = null;
    }

    String hovered(UUID uuid) {
        return hovering.get(uuid);
    }

    synchronized boolean click(Player player, boolean leftClick) {
        String name = hovering.get(player.getUniqueId());
        return name != null && click(name, player, leftClick);
    }

    synchronized boolean click(String name, Player player, boolean leftClick) {
        Menu menu = menus.get(name);
        Screen screen = menu == null ? null : menu.screens.get(player.getUniqueId());
        if (screen == null || screen.phase != Phase.OPEN) return screen != null;
        int slot = screen.hovered;
        if (slot < 0 || slot >= screen.buttons.size()) return false;
        long now = System.currentTimeMillis();
        if (now - screen.lastClick < menu.spec.cooldownMillis()) return true;
        screen.lastClick = now;
        MenuSpec.MenuButton button = screen.buttons.get(slot);
        Sounds.direct(plugin, player, menu.spec.clickSound(), menu.origin);
        switch (button.action()) {
            case PAGE -> turn(screen, screen.navigator.open(button.value(), menu.spec));
            case BACK -> turn(screen, screen.navigator.back());
            case NONE -> {
            }
            default -> run(player, button.command());
        }
        for (String line : button.also()) run(player, line);
        return true;
    }

    private void run(Player player, String line) {
        ClickCommand command = ClickCommand.parse(line);
        if (command == null || command.action() == ClickAction.PAGE || command.action() == ClickAction.PAGE_NEXT
                || command.action() == ClickAction.PAGE_PREV) return;
        actions.run(player, command);
    }

    private void turn(Screen screen, boolean changed) {
        if (!changed) return;
        screen.phase = Phase.FOLDING;
        screen.phaseAt = -1L;
        if (screen.hovered >= 0) unhover(screen.player.getUniqueId(), null);
        screen.hovered = -1;
    }

    boolean aimed(UUID uuid) {
        return hovering.containsKey(uuid);
    }

    boolean active() {
        return !menus.isEmpty();
    }

    synchronized Target target(String name, UUID viewer) {
        Menu menu = menus.get(name);
        if (menu == null || menu.origin == null || !menu.screens.containsKey(viewer)) return null;
        return new Target(menu.origin.getWorld(), box(name), menu.style.viewDistance());
    }

    synchronized BoundingBox box(String name) {
        Menu menu = menus.get(name);
        if (menu == null || menu.origin == null) return null;
        double scale = menu.style.scale();
        double half = Math.max(0.25D, menu.halfWidth * scale);
        Location at = menu.origin;
        return new BoundingBox(at.getX() - half, at.getY() + menu.bottom * scale, at.getZ() - half,
                at.getX() + half, at.getY() + menu.top * scale, at.getZ() + half);
    }

    synchronized void reset(UUID uuid) {
        for (Menu menu : menus.values()) {
            Screen screen = menu.screens.remove(uuid);
            if (screen != null) despawn(screen);
        }
        hovering.remove(uuid);
    }

    void quit(UUID uuid) {
        hovering.remove(uuid);
    }

    synchronized Stats stats() {
        int screens = 0;
        int entities = 0;
        for (Menu menu : menus.values()) {
            screens += menu.screens.size();
            for (Screen screen : menu.screens.values()) entities += screen.parts.size();
        }
        return new Stats(menus.size(), screens, entities);
    }

    synchronized void shutdown() {
        for (Menu menu : menus.values()) drop(menu);
        menus.clear();
        hovering.clear();
    }

    private void unhover(UUID uuid, String name) {
        if (name == null || name.equals(hovering.get(uuid))) hovering.remove(uuid);
    }

    private static long halfMillis(MenuSpec spec) {
        return spec.switchMillis() / 2L;
    }

    private static int ticks(long millis) {
        return millis <= 0L ? 0 : (int) Math.max(1L, Math.round(millis / (double) TICK_MILLIS));
    }

    private static boolean same(Location a, Location b) {
        return a.getWorld() == b.getWorld() && a.getX() == b.getX() && a.getY() == b.getY() && a.getZ() == b.getZ()
                && a.getYaw() == b.getYaw();
    }
}
