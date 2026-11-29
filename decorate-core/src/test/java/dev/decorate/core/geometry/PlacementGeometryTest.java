package dev.decorate.core.geometry;

import dev.decorate.api.model.BlockCoordinate;
import dev.decorate.api.model.DisplayTransformType;
import dev.decorate.api.model.PlacementMode;
import dev.decorate.api.model.PlacementProfile;
import dev.decorate.api.model.PoseMode;
import dev.decorate.api.model.SurfaceFace;
import dev.decorate.api.model.SurfacePose;
import dev.decorate.api.model.Vec3d;
import dev.decorate.api.model.Vec3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlacementGeometryTest {

    @Test
    void continuousFreeModePreservesExactTangentHitCoords() {
        BlockCoordinate block = new BlockCoordinate("world", 10, 64, 20);
        Vec3d hit = new Vec3d(10.37, 65.0, 20.81);

        Vec3d placed = PlacementGeometry.computePlacementPosition(
                block,
                SurfaceFace.UP,
                hit,
                PlacementProfile.DEFAULT,
                PlacementMode.DEFAULT_FREE
        );

        assertEquals(10.37, placed.x(), 1e-6);
        assertEquals(65.0 + PlacementProfile.DEFAULT.normalOffset(), placed.y(), 1e-6);
        assertEquals(20.81, placed.z(), 1e-6);
    }

    @Test
    void subGridSnapModeQuantizesTangentCoordsForAllFaces() {
        BlockCoordinate block = new BlockCoordinate("world", 0, 64, 0);
        PlacementMode snap8 = new PlacementMode(PlacementMode.Mode.SNAP, 8);

        Vec3d up = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.UP, new Vec3d(0.31, 65.0, 0.74), PlacementProfile.DEFAULT, snap8
        );
        assertEquals(0.25, up.x(), 1e-6);
        assertEquals(0.75, up.z(), 1e-6);

        Vec3d north = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.NORTH, new Vec3d(0.63, 64.49, 0.0), PlacementProfile.DEFAULT, snap8
        );
        assertEquals(0.625, north.x(), 1e-6);
        assertEquals(64.5, north.y(), 1e-6);
        assertEquals(-PlacementProfile.DEFAULT.normalOffset(), north.z(), 1e-6);

        Vec3d east = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.EAST, new Vec3d(1.0, 64.13, 0.88), PlacementProfile.DEFAULT, snap8
        );
        assertEquals(1.0 + PlacementProfile.DEFAULT.normalOffset(), east.x(), 1e-6);
        assertEquals(64.125, east.y(), 1e-6);
        assertEquals(0.875, east.z(), 1e-6);
    }

    @Test
    void partialBlocksPreserveActualNormalSurfaceInFreeAndSnapModes() {
        BlockCoordinate block = new BlockCoordinate("world", 10, 64, 20);
        double offset = PlacementProfile.DEFAULT.normalOffset();
        PlacementMode snap16 = new PlacementMode(PlacementMode.Mode.SNAP, 16);

        // Bottom slab (height 0.5) in free mode
        Vec3d slab = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.UP, new Vec3d(10.33, 64.5, 20.77), PlacementProfile.DEFAULT, PlacementMode.DEFAULT_FREE
        );
        assertEquals(10.33, slab.x(), 1e-6);
        assertEquals(64.5 + offset, slab.y(), 1e-6);
        assertEquals(20.77, slab.z(), 1e-6);

        // Closed bottom trapdoor (height 3/16 = 0.1875) in snap mode: tangent snaps, normal stays exact
        Vec3d trapdoor = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.UP, new Vec3d(10.30, 64.1875, 20.68), PlacementProfile.DEFAULT, snap16
        );
        assertEquals(10.3125, trapdoor.x(), 1e-6);
        assertEquals(64.1875 + offset, trapdoor.y(), 1e-6);
        assertEquals(20.6875, trapdoor.z(), 1e-6);

        // Pressure plate / carpet (height 1/16 = 0.0625)
        Vec3d plate = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.UP, new Vec3d(10.5, 64.0625, 20.5), PlacementProfile.DEFAULT, PlacementMode.DEFAULT_FREE
        );
        assertEquals(64.0625 + offset, plate.y(), 1e-6);

        // Top slab DOWN face (y = 64.5)
        Vec3d topSlabBottom = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.DOWN, new Vec3d(10.5, 64.5, 20.5), PlacementProfile.DEFAULT, PlacementMode.DEFAULT_FREE
        );
        assertEquals(64.5 - offset, topSlabBottom.y(), 1e-6);

        // Recessed horizontal faces (e.g., chest/wall WEST at +0.0625, EAST at +0.75, NORTH at +0.25, SOUTH at +0.9375)
        Vec3d westWall = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.WEST, new Vec3d(10.0625, 64.4, 20.6), PlacementProfile.DEFAULT, PlacementMode.DEFAULT_FREE
        );
        assertEquals(10.0625 - offset, westWall.x(), 1e-6);

        Vec3d eastWall = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.EAST, new Vec3d(10.75, 64.4, 20.6), PlacementProfile.DEFAULT, PlacementMode.DEFAULT_FREE
        );
        assertEquals(10.75 + offset, eastWall.x(), 1e-6);

        Vec3d northWall = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.NORTH, new Vec3d(10.4, 64.4, 20.25), PlacementProfile.DEFAULT, PlacementMode.DEFAULT_FREE
        );
        assertEquals(20.25 - offset, northWall.z(), 1e-6);

        Vec3d southWall = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.SOUTH, new Vec3d(10.4, 64.4, 20.9375), PlacementProfile.DEFAULT, PlacementMode.DEFAULT_FREE
        );
        assertEquals(20.9375 + offset, southWall.z(), 1e-6);

        // Out-of-bounds normal overshoot is clamped to [0.0, 1.0] within support block
        Vec3d clampedHigh = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.UP, new Vec3d(10.5, 65.05, 20.5), PlacementProfile.DEFAULT, PlacementMode.DEFAULT_FREE
        );
        assertEquals(65.0 + offset, clampedHigh.y(), 1e-6);

        Vec3d clampedLow = PlacementGeometry.computePlacementPosition(
                block, SurfaceFace.DOWN, new Vec3d(10.5, 63.95, 20.5), PlacementProfile.DEFAULT, PlacementMode.DEFAULT_FREE
        );
        assertEquals(64.0 - offset, clampedLow.y(), 1e-6);
    }

    @Test
    void displayRotationAlwaysProducesUnitQuaternion() {
        for (SurfaceFace face : SurfaceFace.values()) {
            for (PoseMode mode : PoseMode.values()) {
                SurfacePose pose = new SurfacePose(
                        new Vec3d(0.5, 65.0, 0.5),
                        face,
                        45.0f,
                        mode,
                        Vec3f.ONE,
                        DisplayTransformType.FIXED,
                        0.4f,
                        0.4f
                );
                Quaternion4 q = PlacementGeometry.computeDisplayRotation(pose);
                double norm = q.x() * q.x() + q.y() * q.y() + q.z() * q.z() + q.w() * q.w();
                assertEquals(1.0, norm, 1e-4, "Quaternion must be unit length for " + face + "/" + mode);
            }
        }
    }

    @Test
    void interactionAnchorOffsetsWallsAndCeilingProperly() {
        SurfacePose ceiling = new SurfacePose(
                new Vec3d(0.5, 64.0 - 0.02, 0.5),
                SurfaceFace.DOWN,
                0.0f,
                PoseMode.FLAT,
                Vec3f.ONE,
                DisplayTransformType.FIXED,
                0.4f,
                0.4f
        );
        Vec3d ceilingAnchor = PlacementGeometry.computeInteractionAnchor(ceiling);
        assertTrue(ceilingAnchor.y() < ceiling.exactPosition().y(), "Ceiling anchor must drop below display center");

        SurfacePose wall = new SurfacePose(
                new Vec3d(1.02, 64.5, 0.5),
                SurfaceFace.EAST,
                0.0f,
                PoseMode.FLAT,
                Vec3f.ONE,
                DisplayTransformType.FIXED,
                0.4f,
                0.4f
        );
        Vec3d wallAnchor = PlacementGeometry.computeInteractionAnchor(wall);
        assertTrue(wallAnchor.x() > wall.exactPosition().x(), "East wall anchor must shift outward along +X");
        assertEquals(64.3, wallAnchor.y(), 1e-6);
    }

    @Test
    void hoverLabelPositionAdaptsToFloorWallAndCeilingFaces() {
        SurfacePose floor = new SurfacePose(
                new Vec3d(0.5, 65.02, 0.5),
                SurfaceFace.UP,
                0.0f,
                PoseMode.FLAT,
                new Vec3f(0.5f, 0.5f, 0.5f),
                DisplayTransformType.FIXED,
                0.35f,
                0.35f
        );
        Vec3d floorLabel = PlacementGeometry.computeHoverLabelPosition(floor, 0.28);
        assertTrue(floorLabel.y() > floor.exactPosition().y(), "Floor label must sit above item");
        assertEquals(floor.exactPosition().x(), floorLabel.x(), 1e-6);
        assertEquals(floor.exactPosition().z(), floorLabel.z(), 1e-6);

        SurfacePose wall = new SurfacePose(
                new Vec3d(1.02, 64.5, 0.5),
                SurfaceFace.EAST,
                0.0f,
                PoseMode.FLAT,
                new Vec3f(0.5f, 0.5f, 0.5f),
                DisplayTransformType.FIXED,
                0.35f,
                0.35f
        );
        Vec3d wallLabel = PlacementGeometry.computeHoverLabelPosition(wall, 0.28);
        assertTrue(wallLabel.y() > wall.exactPosition().y(), "Wall label must sit above item");
        assertTrue(wallLabel.x() > wall.exactPosition().x(), "East wall label must offset away from wall");

        SurfacePose ceiling = new SurfacePose(
                new Vec3d(0.5, 63.98, 0.5),
                SurfaceFace.DOWN,
                0.0f,
                PoseMode.FLAT,
                new Vec3f(0.5f, 0.5f, 0.5f),
                DisplayTransformType.FIXED,
                0.35f,
                0.35f
        );
        Vec3d ceilingLabel = PlacementGeometry.computeHoverLabelPosition(ceiling, 0.28);
        assertTrue(ceilingLabel.y() < ceiling.exactPosition().y(), "Ceiling label must sit below item");
    }
}
