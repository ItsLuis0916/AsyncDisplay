package dev.luis.asyncDisplay.collision;

import dev.luis.asyncDisplay.model.Matrices;
import dev.luis.asyncDisplay.model.ModelPart;
import org.bukkit.util.BoundingBox;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class CollisionBoxes {

    public record Cube(double x, double y, double z, double size) {

        public BoundingBox box() {
            return new BoundingBox(x - size / 2.0D, y, z - size / 2.0D, x + size / 2.0D, y + size, z + size / 2.0D);
        }
    }

    public record Cell(int x, int y, int z) {

        public BoundingBox box() {
            return new BoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
        }
    }

    private static final double SMALLEST = 0.0625D;
    private static final double LARGEST = 3.0D;
    private static final double EPSILON = 1.0E-4D;
    private static final double GROWTH = 1.15D;
    private static final int MOST_CELLS = 4096;
    private static final int BODY_LAYERS = 2;

    private CollisionBoxes() {
    }

    public static List<BoundingBox> measure(List<ModelPart> parts, float yaw, float pitch, float scale) {
        List<BoundingBox> boxes = new ArrayList<>(parts.size());
        for (ModelPart part : parts) {
            if (part.kind() == ModelPart.Kind.TEXT) continue;
            float low = part.kind() == ModelPart.Kind.BLOCK ? 0.0F : -0.5F;
            Matrix4f matrix = Matrices.placed(yaw, pitch, scale, part.matrix());
            Vector3f min = new Vector3f(Float.MAX_VALUE);
            Vector3f max = new Vector3f(-Float.MAX_VALUE);
            for (int corner = 0; corner < 8; corner++) {
                Vector3f point = matrix.transformPosition(new Vector3f(
                        (corner & 1) == 0 ? low : low + 1.0F,
                        (corner & 2) == 0 ? low : low + 1.0F,
                        (corner & 4) == 0 ? low : low + 1.0F));
                min.min(point);
                max.max(point);
            }
            boxes.add(new BoundingBox(min.x, min.y, min.z, max.x, max.y, max.z));
        }
        return boxes;
    }

    public static List<BoundingBox> whole(List<BoundingBox> boxes) {
        if (boxes.isEmpty()) return new ArrayList<>();
        BoundingBox all = boxes.getFirst().clone();
        boxes.forEach(all::union);
        return new ArrayList<>(List.of(all));
    }

    public static List<BoundingBox> merge(List<BoundingBox> boxes, double minPart, double slack, int limit) {
        List<BoundingBox> large = new ArrayList<>();
        for (BoundingBox box : boxes) {
            if (Math.max(box.getHeight(), Math.max(box.getWidthX(), box.getWidthZ())) >= minPart - EPSILON) {
                large.add(box);
            }
        }
        if (large.isEmpty()) return whole(boxes);
        large.sort(Comparator.comparingDouble(BoundingBox::getVolume).reversed());
        int most = Math.max(1, limit);
        List<BoundingBox> merged = new ArrayList<>(most + 1);
        for (BoundingBox box : large) {
            int best = -1;
            double least = slack + EPSILON;
            for (int i = 0; i < merged.size(); i++) {
                double found = waste(merged.get(i), box);
                if (found > least) continue;
                least = found;
                best = i;
            }
            if (best >= 0) {
                merged.get(best).union(box);
                continue;
            }
            merged.add(box.clone());
            if (merged.size() > most) join(merged);
        }
        return merged;
    }

    private static void join(List<BoundingBox> boxes) {
        int first = 0;
        int second = 1;
        double least = Double.MAX_VALUE;
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                double found = waste(boxes.get(i), boxes.get(j));
                if (found >= least) continue;
                least = found;
                first = i;
                second = j;
            }
        }
        boxes.get(first).union(boxes.get(second));
        boxes.remove(second);
    }

    private static double waste(BoundingBox first, BoundingBox second) {
        return first.clone().union(second).getVolume() - first.getVolume() - second.getVolume();
    }

    public static List<Cube> cubes(List<BoundingBox> boxes, double minSize, int limit) {
        double floor = Math.max(SMALLEST, Math.min(LARGEST, minSize));
        while (floor < LARGEST && count(boxes, floor) > limit) floor = Math.min(LARGEST, floor * GROWTH);
        boolean cut = count(boxes, floor) > limit;
        List<Cube> cubes = new ArrayList<>();
        for (BoundingBox box : boxes) {
            double size = size(box, floor);
            int columns = steps(box.getWidthX(), size);
            int layers = steps(box.getHeight(), size);
            int rows = steps(box.getWidthZ(), size);
            int reached = cut ? Math.min(layers, limit) : layers;
            for (int y = 0; y < reached; y++) {
                double bottom = layers == 1 ? box.getMinY()
                        : box.getMinY() + y * (box.getHeight() - size) / (layers - 1);
                for (int x = 0; x < columns; x++) {
                    for (int z = 0; z < rows; z++) {
                        cubes.add(new Cube(center(box.getMinX(), box.getWidthX(), size, x, columns), bottom,
                                center(box.getMinZ(), box.getWidthZ(), size, z, rows), size));
                    }
                }
            }
        }
        if (cubes.size() <= limit) return cubes;
        cubes.sort(Comparator.comparingDouble(Cube::y));
        return new ArrayList<>(cubes.subList(0, Math.max(0, limit)));
    }

    private static double size(BoundingBox box, double floor) {
        double thinnest = Math.min(box.getHeight(), Math.min(box.getWidthX(), box.getWidthZ()));
        return Math.min(LARGEST, Math.max(floor, thinnest));
    }

    private static long count(List<BoundingBox> boxes, double floor) {
        long count = 0L;
        for (BoundingBox box : boxes) {
            double size = size(box, floor);
            count += (long) steps(box.getWidthX(), size) * steps(box.getHeight(), size) * steps(box.getWidthZ(), size);
        }
        return count;
    }

    private static int steps(double length, double size) {
        return Math.max(1, (int) Math.ceil(length / size - EPSILON));
    }

    private static double center(double min, double length, double size, int index, int count) {
        if (count == 1) return min + length / 2.0D;
        return min + size / 2.0D + index * (length - size) / (count - 1);
    }

    public static List<Cell> cells(List<BoundingBox> boxes, double minOverlap, int limit) {
        Set<Cell> cells = new LinkedHashSet<>();
        for (BoundingBox box : boxes) {
            List<Integer> xs = axis(box.getMinX(), box.getMaxX(), minOverlap);
            List<Integer> ys = axis(box.getMinY(), box.getMaxY(), minOverlap);
            List<Integer> zs = axis(box.getMinZ(), box.getMaxZ(), minOverlap);
            for (int y : ys) {
                for (int x : xs) {
                    for (int z : zs) {
                        if (cells.size() < MOST_CELLS) cells.add(new Cell(x, y, z));
                    }
                }
            }
        }
        if (cells.size() <= limit) return List.copyOf(cells);
        int floor = cells.stream().mapToInt(Cell::y).min().orElse(0);
        return cells.stream().sorted(Comparator.comparingInt((Cell cell) -> rank(cells, cell, floor)))
                .limit(limit).toList();
    }

    private static int rank(Set<Cell> all, Cell cell, int floor) {
        boolean wall = !all.contains(new Cell(cell.x() - 1, cell.y(), cell.z()))
                || !all.contains(new Cell(cell.x() + 1, cell.y(), cell.z()))
                || !all.contains(new Cell(cell.x(), cell.y(), cell.z() - 1))
                || !all.contains(new Cell(cell.x(), cell.y(), cell.z() + 1));
        if (wall && cell.y() - floor < BODY_LAYERS) return 0;
        if (!all.contains(new Cell(cell.x(), cell.y() + 1, cell.z()))) return 1;
        return wall ? 2 : 3;
    }

    private static List<Integer> axis(double min, double max, double minOverlap) {
        List<Integer> found = new ArrayList<>();
        for (int cell = (int) Math.floor(min); cell < max && found.size() < 64; cell++) {
            if (Math.min(max, cell + 1.0D) - Math.max(min, cell) >= minOverlap - EPSILON) found.add(cell);
        }
        if (found.isEmpty()) found.add((int) Math.floor((min + max) / 2.0D));
        return found;
    }
}
