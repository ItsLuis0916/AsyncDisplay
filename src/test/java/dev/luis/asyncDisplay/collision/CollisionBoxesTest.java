package dev.luis.asyncDisplay.collision;

import dev.luis.asyncDisplay.collision.CollisionBoxes.Cell;
import dev.luis.asyncDisplay.collision.CollisionBoxes.Cube;
import dev.luis.asyncDisplay.model.ModelPart;
import net.kyori.adventure.text.Component;
import org.bukkit.util.BoundingBox;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CollisionBoxesTest {

    private static ModelPart part(ModelPart.Kind kind, Matrix4f matrix) {
        return new ModelPart(kind, matrix, Set.of(), "minecraft:stone", "NONE", Component.empty(), 0, (byte) 0, 200,
                (byte) -1, "FIXED", -1, false, -1);
    }

    private static List<BoundingBox> lamp() {
        return CollisionBoxes.measure(List.of(
                part(ModelPart.Kind.BLOCK, new Matrix4f().translate(-0.15F, 0.0F, -0.15F).scale(0.3F, 3.0F, 0.3F)),
                part(ModelPart.Kind.BLOCK, new Matrix4f().translate(0.15F, 2.7F, -0.1F).scale(1.0F, 0.2F, 0.2F)),
                part(ModelPart.Kind.BLOCK, new Matrix4f().translate(0.9F, 2.4F, -0.15F).scale(0.3F)),
                part(ModelPart.Kind.TEXT, new Matrix4f().scale(20.0F))), 0.0F, 0.0F, 1.0F);
    }

    @Test
    void measureTakesBlocksFromTheCornerAndSkipsText() {
        List<BoundingBox> boxes = lamp();
        assertEquals(3, boxes.size());
        BoundingBox all = CollisionBoxes.whole(boxes).getFirst();
        assertEquals(-0.15D, all.getMinX(), 1.0E-5D);
        assertEquals(1.2D, all.getMaxX(), 1.0E-5D);
        assertEquals(0.0D, all.getMinY(), 1.0E-5D);
        assertEquals(3.0D, all.getMaxY(), 1.0E-5D);
    }

    @Test
    void measureFollowsYawAndScaleAndCentersItems() {
        BoundingBox turned = CollisionBoxes.measure(List.of(
                part(ModelPart.Kind.BLOCK, new Matrix4f().scale(2.0F, 1.0F, 1.0F))), 90.0F, 0.0F, 2.0F).getFirst();
        assertEquals(2.0D, turned.getWidthX(), 1.0E-4D);
        assertEquals(4.0D, turned.getWidthZ(), 1.0E-4D);
        BoundingBox item = CollisionBoxes.measure(List.of(part(ModelPart.Kind.ITEM, new Matrix4f())),
                0.0F, 0.0F, 1.0F).getFirst();
        assertEquals(-0.5D, item.getMinY(), 1.0E-5D);
        assertEquals(0.5D, item.getMaxY(), 1.0E-5D);
    }

    @Test
    void partsKeepTheSpaceUnderTheArmFree() {
        List<BoundingBox> merged = CollisionBoxes.merge(lamp(), 0.3D, 0.1D, 8);
        assertTrue(merged.size() >= 2);
        BoundingBox under = new BoundingBox(0.4D, 0.0D, -0.1D, 0.8D, 2.0D, 0.1D);
        assertTrue(merged.stream().noneMatch(under::overlaps));
    }

    @Test
    void mergeJoinsTouchingPartsDropsCrumbsAndKeepsTheLimit() {
        List<BoundingBox> stacked = new ArrayList<>();
        for (int y = 0; y < 5; y++) stacked.add(new BoundingBox(0, y, 0, 1, y + 1, 1));
        stacked.add(new BoundingBox(5, 5, 5, 5.05D, 5.05D, 5.05D));
        List<BoundingBox> tower = CollisionBoxes.merge(stacked, 0.3D, 0.1D, 8);
        assertEquals(1, tower.size());
        assertEquals(5.0D, tower.getFirst().getHeight(), 1.0E-9D);

        List<BoundingBox> apart = new ArrayList<>();
        for (int i = 0; i < 40; i++) apart.add(new BoundingBox(i * 3, 0, 0, i * 3 + 1, 1, 1));
        assertEquals(6, CollisionBoxes.merge(apart, 0.3D, 0.1D, 6).size());
    }

    @Test
    void thinPostBecomesAStackThatCoversItsHeight() {
        BoundingBox post = new BoundingBox(-0.2D, 0.0D, -0.2D, 0.2D, 3.0D, 0.2D);
        List<Cube> cubes = CollisionBoxes.cubes(List.of(post), 0.25D, 24);
        assertEquals(8, cubes.size());
        assertTrue(cubes.stream().allMatch(cube -> Math.abs(cube.size() - 0.4D) < 1.0E-9D));
        assertEquals(0.0D, cubes.getFirst().y(), 1.0E-9D);
        assertEquals(3.0D, cubes.getLast().y() + cubes.getLast().size(), 1.0E-9D);
    }

    @Test
    void cubesGrowInsteadOfPassingTheLimit() {
        BoundingBox wall = new BoundingBox(0.0D, 0.0D, 0.0D, 4.0D, 2.0D, 0.1D);
        List<Cube> cubes = CollisionBoxes.cubes(List.of(wall), 0.25D, 16);
        assertTrue(cubes.size() <= 16);
        BoundingBox covered = cubes.getFirst().box();
        cubes.forEach(cube -> covered.union(cube.box()));
        assertEquals(0.0D, covered.getMinX(), 1.0E-9D);
        assertEquals(4.0D, covered.getMaxX(), 1.0E-9D);
        assertEquals(2.0D, covered.getMaxY(), 1.0E-9D);
    }

    @Test
    void hugeBoxesStopAtTheLimitAndKeepTheGroundLayer() {
        BoundingBox hall = new BoundingBox(0.0D, 0.0D, 0.0D, 60.0D, 30.0D, 60.0D);
        List<Cube> cubes = CollisionBoxes.cubes(List.of(hall), 0.25D, 10);
        assertEquals(10, cubes.size());
        assertTrue(cubes.stream().allMatch(cube -> cube.size() == 3.0D && cube.y() == 0.0D));
    }

    @Test
    void bedrockCellsAlwaysGiveThinThingsOneBlockAndKeepTheLimit() {
        BoundingBox post = new BoundingBox(-1.7D, -60.0D, -55.1D, -1.5D, -57.0D, -54.9D);
        assertEquals(List.of(new Cell(-2, -60, -55), new Cell(-2, -59, -55), new Cell(-2, -58, -55)),
                CollisionBoxes.cells(List.of(post), 0.3D, 64));
        assertEquals(2, CollisionBoxes.cells(List.of(post), 0.3D, 2).size());
    }

    @Test
    void bigThingsKeepTheirOuterWallsWhenTheBlockLimitHits() {
        BoundingBox hall = new BoundingBox(0.0D, 0.0D, 0.0D, 6.0D, 6.0D, 6.0D);
        List<CollisionBoxes.Cell> cells = CollisionBoxes.cells(List.of(hall), 0.3D, 64);
        assertEquals(64, cells.size());
        long walls = cells.stream().filter(cell -> cell.y() < 2
                && (cell.x() == 0 || cell.x() == 5 || cell.z() == 0 || cell.z() == 5)).count();
        assertEquals(40L, walls);
        assertTrue(cells.stream().noneMatch(cell -> cell.y() > 0 && cell.y() < 5
                && cell.x() > 0 && cell.x() < 5 && cell.z() > 0 && cell.z() < 5));
    }

    @Test
    void modeReadsYamlOffAsFalse() {
        assertEquals(CollisionMode.OFF, CollisionMode.parse(Boolean.FALSE, CollisionMode.BOX));
        assertEquals(CollisionMode.PARTS, CollisionMode.parse("parts", CollisionMode.BOX));
        assertEquals(CollisionMode.BOX, CollisionMode.parse("nonsense", CollisionMode.BOX));
        assertEquals(CollisionMode.BOX, CollisionMode.parse(null, CollisionMode.BOX));
    }
}
